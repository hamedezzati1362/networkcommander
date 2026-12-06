package de.trainer.core.practice

import de.trainer.core.content.Answer
import de.trainer.core.content.CourseIndex
import de.trainer.core.content.ExerciseItem
import de.trainer.core.content.Lesson
import de.trainer.core.content.VocabEntry

/**
 * The lesson's new words as a practice step: recall from Persian (with article for nouns),
 * then article choice for nouns. Ids "voc:<vocabId>:r|a" are stable, so mistakes land in the
 * error book like any other item. Austrian words (variety AT) are asked as such.
 */
class VocabPractice(private val index: CourseIndex) {
    /** headwords per Persian gloss: a gloss shared by several words accepts each of them */
    private val byGloss: Map<String, List<VocabEntry>> = index.course.vocabulary.groupBy { it.glossFa.trim() }

    fun entries(lesson: Lesson): List<VocabEntry> = lesson.vocabulary?.newIds.orEmpty().mapNotNull { index.vocabById[it] }

    fun items(lesson: Lesson): List<PracticeItem> {
        val words = entries(lesson)
        val recall = words.filter { it.lemma.none { ch -> ch == '…' } && !it.lemma.contains("...") }.map { recallItem(it, lesson) }
        val articles = words.filter { it.isNoun && it.article in ARTICLES }.map { articleItem(it, lesson) }
        // all recalls first, the article round afterwards (seeing the answer of one is not a hint for the other)
        return recall + articles
    }

    fun question(v: VocabEntry): String = when {
        v.variety == "AT" -> "واژهٔ اتریشی برای «${v.glossFa}»" + (v.standardDe?.let { " (در آلمان: $it)" } ?: "")
        else -> "به آلمانی: «${v.glossFa}»"
    } + if (v.isNoun && v.article in ARTICLES) "  — با آرتیکل" else ""

    fun recallItem(v: VocabEntry, lesson: Lesson): PracticeItem {
        val alts = if (v.variety == "AT") emptyList()
            else byGloss[v.glossFa.trim()].orEmpty().filter { it.id != v.id && it.variety == null }.map { it.headword }.distinct()
        val item = ExerciseItem(
            id = "voc:${v.id}:r", type = "transformation", prompt = question(v),
            answer = Answer(primary = v.headword, alternatives = alts),
            feedbackFa = listOfNotNull(v.plural?.takeIf { v.isNoun }?.let { "جمع: die $it" }, v.example.de.takeIf { it.isNotBlank() }?.let { "مثال: $it" })
                .joinToString(" · ").ifBlank { null },
        )
        return PracticeItem(item, "vocab", lesson.id, PracticeMode.TYPE_OR_SAY, item.prompt, hint = v.definitionDe.ifBlank { null })
    }

    fun articleItem(v: VocabEntry, lesson: Lesson): PracticeItem {
        val item = ExerciseItem(
            id = "voc:${v.id}:a", type = "single-choice", prompt = "___ ${v.lemma}",
            options = ARTICLES, answer = Answer(primary = v.article!!),
        )
        return PracticeItem(item, "vocab", lesson.id, PracticeMode.CHOICE, item.prompt, glosses = listOf("${v.lemma} = ${v.glossFa}"))
    }

    companion object {
        val ARTICLES = listOf("der", "die", "das")
        fun isVocabId(id: String) = id.startsWith("voc:")
    }
}
