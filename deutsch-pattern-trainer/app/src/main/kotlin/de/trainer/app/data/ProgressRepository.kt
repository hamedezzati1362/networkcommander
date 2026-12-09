package de.trainer.app.data

import de.trainer.core.check.CheckResult
import de.trainer.core.check.Outcome
import de.trainer.core.content.CourseIndex
import de.trainer.core.content.Lesson
import de.trainer.core.practice.PracticeItem
import de.trainer.core.srs.Card
import de.trainer.core.srs.CardKind
import de.trainer.core.srs.Fsrs
import de.trainer.core.patterns.Answer
import de.trainer.core.patterns.PatternBank
import de.trainer.core.patterns.PatternMastery
import de.trainer.core.patterns.PatternProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.util.TimeZone

/**
 * The coach: records every answer, keeps the error book, schedules reviews (FSRS),
 * and decides when a lesson is passed.
 */
class ProgressRepository(private val dao: ProgressDao, private val fsrs: Fsrs = Fsrs()) {

    val openErrors: Flow<List<ErrorEntity>> = dao.openErrors()
    val openErrorCount: Flow<Int> = dao.openErrorCount()
    val allProgress: Flow<List<LessonProgressEntity>> = dao.allProgress()
    fun dueCount(now: Long = System.currentTimeMillis()) = dao.dueCount(now)

    suspend fun record(p: PracticeItem, given: String, result: CheckResult, viaSpeech: Boolean, fast: Boolean) {
        val now = System.currentTimeMillis()
        val kinds = result.issues.joinToString(",") { it.kind.name }
        dao.insertAttempt(
            AttemptEntity(
                itemId = p.id, lessonId = p.lessonId, kind = p.kind, given = given, expected = p.expected,
                correct = result.isCorrect, warning = result.outcome == Outcome.CORRECT_WITH_WARNING,
                errorKinds = kinds, topicIds = p.item.topicIds.joinToString(","), viaSpeech = viaSpeech, timestampMs = now,
            )
        )
        // error book
        val old = dao.error(p.id)
        if (!result.isCorrect) {
            dao.upsertError(
                ErrorEntity(
                    itemId = p.id, lessonId = p.lessonId, kind = p.kind, prompt = p.promptDe + (p.hint?.let { "  [$it]" } ?: ""),
                    expected = p.expected, lastGiven = given, errorKinds = kinds, topicIds = p.item.topicIds.joinToString(","),
                    wrongCount = (old?.wrongCount ?: 0) + 1, streak = 0, resolved = false, lastSeenMs = now,
                )
            )
        } else if (old != null && !old.resolved) {
            val streak = old.streak + 1
            dao.upsertError(old.copy(streak = streak, resolved = streak >= RESOLVE_STREAK, lastSeenMs = now))
        }
        // implicit vocabulary: a new word used correctly in a generated sentence enters the word reviews
        if (result.isCorrect && p.newWordIds.isNotEmpty()) {
            val due = now + Fsrs.DAY_MS
            dao.insertCardsIfAbsent(p.newWordIds.map { CardEntity("vocab:$it", CardKind.VOCAB.name, it, p.lessonId, 0.0, 0.0, 0, 0, 0, due) })
        }
        // spaced repetition: a wrong item becomes an ERROR card; known cards are rescheduled
        val cardId = "item:${p.id}"
        val existing = dao.card(cardId)?.toCard()
        if (existing != null || !result.isCorrect) {
            val base = existing ?: Card(cardId, CardKind.ERROR, p.id, p.lessonId)
            val rating = fsrs.ratingFor(result.isCorrect, result.outcome == Outcome.CORRECT_WITH_WARNING, fast)
            dao.upsertCard(fsrs.review(base, rating, now).toEntity())
        }
    }

    /** Lesson finished: its patterns and new words enter the review queue (R1 = next day). */
    suspend fun enrolLesson(lesson: Lesson) {
        val due = System.currentTimeMillis() + Fsrs.DAY_MS
        val cards = lesson.vocabulary?.newIds.orEmpty().map {
            CardEntity("vocab:$it", CardKind.VOCAB.name, it, lesson.id, 0.0, 0.0, 0, 0, 0, due)
        } + lesson.patterns.filter { it.isNew }.map {
            CardEntity("pattern:${it.id}", CardKind.PATTERN.name, it.id, lesson.id, 0.0, 0.0, 0, 0, 0, due)
        }
        dao.insertCardsIfAbsent(cards)
    }

    suspend fun dueCards(limit: Int = 40): List<Card> = dao.dueCards(System.currentTimeMillis(), limit).map { it.toCard() }

    suspend fun reviewCard(card: Card, correct: Boolean, warning: Boolean, fast: Boolean) {
        val rating = fsrs.ratingFor(correct, warning, fast)
        dao.upsertCard(fsrs.review(card, rating, System.currentTimeMillis()).toEntity())
    }

    // ---------- speaking course ----------
    fun dueSpeakCount(now: Long = System.currentTimeMillis()) = dao.dueSpeakCount(now)
    val speakCardCount: Flow<Int> = dao.speakCardCount()

    suspend fun dueSpeak(limit: Int = SPEAK_REVIEW_MAX): List<Card> =
        dao.dueSpeakCards(System.currentTimeMillis(), limit).map { it.toCard() }

    /** a self-rated speaking card: scheduled by FSRS from now on */
    suspend fun rateSpeak(itemId: String, lessonId: String, rating: de.trainer.core.srs.Rating) {
        val id = "speak:$itemId"
        val base = dao.card(id)?.toCard() ?: Card(id, CardKind.ITEM, itemId, lessonId)
        dao.upsertCard(fsrs.review(base, rating, System.currentTimeMillis()).toEntity())
    }

    /** new words of a finished words stage: first review tomorrow */
    suspend fun enrolSpeak(itemIds: List<String>, lessonId: String) {
        val due = System.currentTimeMillis() + Fsrs.DAY_MS
        dao.insertCardsIfAbsent(itemIds.map { CardEntity("speak:$it", CardKind.ITEM.name, it, lessonId, 0.0, 0.0, 0, 0, 0, due) })
    }

    suspend fun stepReached(lessonId: String, step: Int) {
        val p = dao.progress(lessonId)
        if (p == null || step > p.stepReached) dao.upsertProgress((p ?: LessonProgressEntity(lessonId, 0, 0, false, null)).copy(stepReached = step))
    }

    suspend fun masteryResult(lesson: Lesson, percent: Int, minPercent: Int): Boolean {
        val p = dao.progress(lesson.id) ?: LessonProgressEntity(lesson.id, 0, 0, false, null)
        val passed = percent >= minPercent
        dao.upsertProgress(
            p.copy(masteryBest = maxOf(p.masteryBest, percent), passed = p.passed || passed,
                passedAtMs = if (passed && !p.passed) System.currentTimeMillis() else p.passedAtMs)
        )
        if (passed) enrolLesson(lesson)
        return passed
    }

    /** Every written lesson is open: the learner chooses the order (passing the test only marks the lesson ✅). */
    @Suppress("UNUSED_PARAMETER")
    fun isUnlocked(index: CourseIndex, lesson: Lesson, progress: Map<String, LessonProgressEntity>, unlockAll: Boolean): Boolean =
        lesson.isWritten

    /** Mastery of every bank pattern, re-derived from the whole answer history whenever it changes. */
    fun patternProgress(bank: PatternBank, patternsOf: (String) -> List<String>): Flow<Map<String, PatternProgress>> =
        combine(dao.answers(), dao.openErrorItemIds()) { rows, open ->
            PatternMastery.compute(
                bank, rows.map { Answer(it.itemId, it.correct, it.viaSpeech, it.timestampMs) }, open.toSet(),
                TimeZone.getDefault().getOffset(System.currentTimeMillis()).toLong(), patternsOf,
            )
        }.flowOn(Dispatchers.Default)

    suspend fun errorStats() = dao.errorStats()
    suspend fun topicErrorStats() = dao.topicErrorStats()

    private fun CardEntity.toCard() = Card(id, CardKind.valueOf(kind), refId, lessonId, stability, difficulty, reps, lapses, lastReviewMs, dueMs)
    private fun Card.toEntity() = CardEntity(id, kind.name, refId, lessonId, stability, difficulty, reps, lapses, lastReviewMs, dueMs)

    companion object {
        const val RESOLVE_STREAK = 3
        /** at most this many speaking cards a day (about 6 minutes) */
        const val SPEAK_REVIEW_MAX = 20
    }
}
