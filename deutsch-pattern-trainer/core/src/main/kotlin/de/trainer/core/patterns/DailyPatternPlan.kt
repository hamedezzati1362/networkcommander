package de.trainer.core.patterns

/**
 * The coach's choice of patterns for today's pattern practice, among the patterns already taught
 * (lesson order <= frontier):
 *  1. SHAKY  — once mastered, now failing: repaired first
 *  2. PRACTISING — the least advanced first (lowest mastery score), oldest contact first on ties
 *  3. NEW but taught — the lesson was reached, the pattern never practised
 *  4. MASTERED — a few for maintenance, the longest unseen first
 */
object DailyPatternPlan {
    fun pick(
        bank: PatternBank,
        progress: Map<String, PatternProgress>,
        frontier: Int,
        count: Int,
        practicable: (String) -> Boolean,
    ): List<BankPattern> {
        val taught = bank.patterns.filter { it.order <= frontier && practicable(it.id) }
        fun st(p: BankPattern) = progress[p.id]?.state ?: PatternState.NEW
        val shaky = taught.filter { st(it) == PatternState.SHAKY }.sortedBy { progress[it.id]?.lastSeenMs ?: 0 }
        val practising = taught.filter { st(it) == PatternState.PRACTISING }
            .sortedWith(compareBy({ progress[it.id]?.score ?: 0f }, { progress[it.id]?.lastSeenMs ?: 0 }))
        val fresh = taught.filter { st(it) == PatternState.NEW }.sortedBy { it.order }
        val mastered = taught.filter { st(it) == PatternState.MASTERED }.sortedBy { progress[it.id]?.lastSeenMs ?: 0 }
        val maintenance = mastered.take(maxOf(1, count / 5))
        return (shaky + practising + fresh).take(count - maintenance.size.coerceAtMost(count)) .plus(maintenance).distinct().take(count)
    }
}
