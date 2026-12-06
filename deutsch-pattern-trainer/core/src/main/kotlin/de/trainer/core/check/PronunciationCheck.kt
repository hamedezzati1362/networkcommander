package de.trainer.core.check

/**
 * Word-level pronunciation feedback from speech recognition.
 *
 * The recogniser returns text, not sounds, so this is a proxy: a word of the target sentence that the
 * recogniser did not produce in its best hypothesis was probably not pronounced clearly enough
 * (or was left out). Words found only in a lower-ranked hypothesis are marked "unclear".
 * The answer check itself (AnswerChecker.checkAny) still accepts any hypothesis.
 * Comparison is exact on letters (schon ≠ schön, Stadt ≠ statt …), ignoring case and punctuation.
 */
object PronunciationCheck {
    enum class Mark { CLEAR, UNCLEAR, MISSED }
    data class Word(val text: String, val mark: Mark)

    private val WORD = Regex("[\\p{L}\\p{N}ß]+(?:['’-][\\p{L}\\p{N}]+)*")

    fun tokens(s: String): List<String> = WORD.findAll(s).map { it.value }.toList()
    private fun norm(w: String) = w.lowercase()

    /** expected words in order, each marked against the recogniser's hypotheses (best first) */
    fun check(expected: String, hypotheses: List<String>): List<Word> {
        val exp = tokens(expected)
        if (exp.isEmpty()) return emptyList()
        val hyps = hypotheses.map { h -> tokens(h).map(::norm) }.filter { it.isNotEmpty() }
        if (hyps.isEmpty()) return exp.map { Word(it, Mark.MISSED) }
        val expN = exp.map(::norm)
        // the recogniser's first (most confident) hypothesis is "what was heard";
        // a word that appears only in a lower-ranked one was not clear enough
        val best = hyps.first()
        val inBest = lcs(expN, best)
        val elsewhere = hyps.flatten().toSet()
        return exp.mapIndexed { i, w ->
            Word(w, when {
                inBest[i] -> Mark.CLEAR
                expN[i] in elsewhere -> Mark.UNCLEAR
                else -> Mark.MISSED
            })
        }
    }

    /** share of clearly recognised words, 0..100 */
    fun score(words: List<Word>): Int = if (words.isEmpty()) 0 else words.count { it.mark == Mark.CLEAR } * 100 / words.size

    /** for each word of a: is it part of a longest common subsequence with b */
    private fun lcs(a: List<String>, b: List<String>): BooleanArray {
        val t = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices.reversed()) for (j in b.indices.reversed())
            t[i][j] = if (a[i] == b[j]) t[i + 1][j + 1] + 1 else maxOf(t[i + 1][j], t[i][j + 1])
        val used = BooleanArray(a.size)
        var i = 0; var j = 0
        while (i < a.size && j < b.size) {
            when {
                a[i] == b[j] -> { used[i] = true; i++; j++ }
                t[i + 1][j] >= t[i][j + 1] -> i++
                else -> j++
            }
        }
        return used
    }
}
