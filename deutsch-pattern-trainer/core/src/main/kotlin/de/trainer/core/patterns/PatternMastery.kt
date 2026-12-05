package de.trainer.core.patterns

/**
 * Per-pattern mastery, derived from the raw answer history (never stored, so a rule change or a
 * new content mapping re-evaluates all past answers).
 *
 * A pattern counts as MASTERED only when the learner has shown it is automatic, not just
 * recognised: correct with several different sentences (different words), on several different
 * days (spacing), at least once spoken, recently accurate, and with no open error left.
 */
enum class PatternState { NEW, PRACTISING, MASTERED, SHAKY }

data class Answer(val itemId: String, val correct: Boolean, val viaSpeech: Boolean, val timestampMs: Long)

data class Criterion(val labelFa: String, val have: Int, val need: Int) {
    val met get() = have >= need
}

data class PatternProgress(
    val patternId: String,
    val state: PatternState,
    val attempts: Int,
    val correct: Int,
    val criteria: List<Criterion>,
    val lastSeenMs: Long,
) {
    /** 0..1, for progress bars: share of criteria met, weighted by how close each one is */
    val score: Float get() = if (criteria.isEmpty()) 0f else criteria.map { (it.have.toFloat() / it.need).coerceAtMost(1f) }.average().toFloat()
}

object PatternMastery {
    const val MIN_DISTINCT_SENTENCES = 4
    const val MIN_DAYS = 3
    const val MIN_SPOKEN = 1
    const val RECENT_WINDOW = 10
    const val MIN_RECENT_PERCENT = 80
    private const val DAY_MS = 86_400_000L

    /**
     * @param answers all answers of the learner (any order)
     * @param openErrorItems item ids still open in the error book
     * @param dayOffsetMs local time-zone offset, so "a day" is the learner's calendar day
     */
    fun compute(
        bank: PatternBank,
        answers: List<Answer>,
        openErrorItems: Set<String>,
        dayOffsetMs: Long = 0,
        /** item id -> patterns; generated items ("gen:…") are resolved by the sentence generator */
        patternsOf: (String) -> List<String> = { bank.itemPatterns[it].orEmpty() },
    ): Map<String, PatternProgress> {
        val perPattern = HashMap<String, MutableList<Answer>>()
        val cache = HashMap<String, List<String>>()
        for (a in answers) for (p in cache.getOrPut(a.itemId) { patternsOf(a.itemId) }) perPattern.getOrPut(p) { mutableListOf() } += a
        val openPerPattern = HashMap<String, Int>()
        for (i in openErrorItems) for (p in cache.getOrPut(i) { patternsOf(i) }) openPerPattern.merge(p, 1, Int::plus)

        return bank.patterns.associate { p ->
            val list = perPattern[p.id].orEmpty().sortedBy { it.timestampMs }
            p.id to evaluate(p.id, list, openPerPattern[p.id] ?: 0, dayOffsetMs)
        }
    }

    fun evaluate(patternId: String, list: List<Answer>, openErrors: Int, dayOffsetMs: Long = 0): PatternProgress {
        if (list.isEmpty()) return PatternProgress(patternId, PatternState.NEW, 0, 0, criteria(0, 0, 0, 0, 0, 0), 0)
        val correct = list.filter { it.correct }
        val sentences = correct.map { it.itemId }.toSet().size
        val days = correct.map { Math.floorDiv(it.timestampMs + dayOffsetMs, DAY_MS) }.toSet().size
        val spoken = correct.count { it.viaSpeech }
        val recent = list.takeLast(RECENT_WINDOW)
        val recentPct = recent.count { it.correct } * 100 / recent.size
        val crit = criteria(sentences, days, spoken, recentPct, recent.size, openErrors)
        val allMet = crit.all { it.met }
        // once every criterion held at some point, a later slip makes it SHAKY (needs review), not "new"
        val everMastered = allMet || wasEverMastered(list, dayOffsetMs)
        val state = when {
            allMet -> PatternState.MASTERED
            everMastered -> PatternState.SHAKY
            else -> PatternState.PRACTISING
        }
        return PatternProgress(patternId, state, list.size, correct.size, crit, list.last().timestampMs)
    }

    private fun criteria(sentences: Int, days: Int, spoken: Int, recentPct: Int, recentN: Int, openErrors: Int) = listOf(
        Criterion("جملهٔ متفاوت درست", sentences, MIN_DISTINCT_SENTENCES),
        Criterion("روز جداگانه", days, MIN_DAYS),
        Criterion("پاسخ گفتاری درست", spoken, MIN_SPOKEN),
        // accuracy only counts once enough recent answers exist
        Criterion("٪ دقت در ${RECENT_WINDOW} پاسخ آخر", if (recentN >= 5) recentPct else 0, MIN_RECENT_PERCENT),
        Criterion("خطای باز (باید صفر شود)", if (openErrors == 0) 1 else 0, 1),
    )

    /** replays the history once: did all criteria (except open errors, which are only known now) hold at any point? */
    private fun wasEverMastered(list: List<Answer>, dayOffsetMs: Long): Boolean {
        val items = HashSet<String>(); val days = HashSet<Long>(); var spoken = 0
        for ((i, a) in list.withIndex()) {
            if (a.correct) {
                items += a.itemId; days += Math.floorDiv(a.timestampMs + dayOffsetMs, DAY_MS); if (a.viaSpeech) spoken++
            }
            val recent = list.subList(maxOf(0, i + 1 - RECENT_WINDOW), i + 1)
            if (recent.size >= 5 && items.size >= MIN_DISTINCT_SENTENCES && days.size >= MIN_DAYS && spoken >= MIN_SPOKEN &&
                recent.count { it.correct } * 100 / recent.size >= MIN_RECENT_PERCENT) return true
        }
        return false
    }
}
