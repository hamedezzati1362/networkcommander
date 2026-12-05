package de.trainer.core.practice

import de.trainer.core.ai.GrammarChecker
import de.trainer.core.ai.GrammarIssue
import de.trainer.core.content.Pattern

/**
 * Evaluates free production (writing / transcribed speaking) without a language model:
 *  1. enough sentences?
 *  2. does each target pattern appear? (anchor words of the pattern)
 *  3. grammar issues from LanguageTool when online.
 * The rubric criteria from the content are shown for self-assessment next to the model answer.
 */
data class ProductionReport(
    val sentenceCount: Int,
    val minSentences: Int,
    val patternsUsed: List<String>,
    val patternsMissing: List<String>,
    val grammarIssues: List<GrammarIssue>?,   // null = grammar check unavailable
) {
    val enoughSentences get() = sentenceCount >= minSentences
}

class ProductionEvaluator(private val grammar: GrammarChecker?) {

    suspend fun evaluate(text: String, minSentences: Int, patterns: List<Pattern>): ProductionReport {
        val sentences = splitSentences(text)
        val words = text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotBlank() }.toSet()
        val used = mutableListOf<String>(); val missing = mutableListOf<String>()
        for (p in patterns) {
            val anchors = anchors(p)
            if (anchors.isEmpty() || anchors.any { it in words }) used += p.id else missing += p.id
        }
        val issues = if (text.isBlank()) emptyList() else grammar?.check(text)
        return ProductionReport(sentences.size, minSentences, used, missing, issues)
    }

    companion object {
        fun splitSentences(text: String) =
            text.split(Regex("(?<=[.!?])\\s+")).map { it.trim() }.filter { it.count { c -> c.isLetter() } >= 2 }

        /** Fixed words of a pattern = words present in at least 60% of its examples (slot fillers vary). */
        fun anchors(p: Pattern): Set<String> {
            if (p.examples.isEmpty()) return emptySet()
            val sets = p.examples.map { ex -> ex.de.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length > 1 }.toSet() }
            val fillers = p.slots.flatMap { s -> s.fillers.flatMap { it.lowercase().split(" ") } }.toSet()
            val counts = sets.flatten().groupingBy { it }.eachCount()
            return counts.filter { (w, c) -> c >= (sets.size * 0.6) && w !in fillers && w !in COMMON }.keys
        }

        private val COMMON = setOf("ich", "du", "er", "sie", "es", "wir", "ihr", "der", "die", "das", "den", "dem", "ein", "eine", "und", "ist")
    }
}
