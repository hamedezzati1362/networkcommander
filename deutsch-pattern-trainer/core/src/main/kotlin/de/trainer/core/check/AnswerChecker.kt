package de.trainer.core.check

import de.trainer.core.content.Answer
import de.trainer.core.content.ExerciseItem
import de.trainer.core.content.MatchingPolicy

/** Why an answer is not (fully) right. The app maps each kind to a Persian explanation and to the error book. */
enum class ErrorKind {
    ARTICLE_OR_CASE,   // der/den/dem, ein/einen, mein/meinem …
    ENDING,            // same stem, wrong ending: conjugation or adjective declension
    STEM_VOWEL,        // missing/extra umlaut: fahrt vs fährt, Vater vs Väter
    WORD_ORDER,        // all words present, wrong positions (verb position, Satzklammer …)
    MISSING_WORD,
    EXTRA_WORD,
    WRONG_WORD,
    SPELLING,          // small typo, counted as correct with a warning
    CAPITALIZATION,    // noun written lower-case: correct with a warning
    WRONG_CHOICE,      // single choice
    MISSING_KEYWORD,   // comprehension
}

data class Issue(val kind: ErrorKind, val expected: String? = null, val given: String? = null)

enum class Outcome { CORRECT, CORRECT_WITH_WARNING, WRONG }

data class CheckResult(
    val outcome: Outcome,
    val issues: List<Issue> = emptyList(),
    /** the accepted answer the learner was compared with (best match) */
    val matched: String = "",
) {
    val isCorrect get() = outcome != Outcome.WRONG
}

/**
 * Deterministic, offline answer checking. Order of tests:
 * exact (after normalization) -> keywords (comprehension) -> typo -> same words other order -> word-level diagnosis.
 */
class AnswerChecker(private val policy: MatchingPolicy = MatchingPolicy()) {

    fun check(item: ExerciseItem, given: String): CheckResult = when (item.type) {
        "single-choice" -> checkChoice(item.answer, given, item.multiCorrect)
        "comprehension" -> checkComprehension(item.answer, given)
        else -> checkSentence(item.answer, given)
    }

    /** Several recognised alternatives (speech recognition) — the best one wins. */
    fun checkAny(item: ExerciseItem, candidates: List<String>): CheckResult =
        candidates.map { check(item, it) }.minByOrNull { rank(it) } ?: check(item, "")

    fun checkChoice(answer: Answer, given: String, multi: Boolean = false): CheckResult {
        val ok = answer.accepted.any { norm(it) == norm(given) }
        return if (ok) CheckResult(Outcome.CORRECT, matched = given)
        else CheckResult(Outcome.WRONG, listOf(Issue(ErrorKind.WRONG_CHOICE, answer.primary, given)), answer.primary)
    }

    fun checkComprehension(answer: Answer, given: String): CheckResult {
        if (answer.keywords.isEmpty()) return checkSentence(answer, given)
        val g = tokens(given).map { fold(it) }.toSet()
        val missing = answer.keywords.filter { kw ->
            val k = tokens(kw).map { fold(it) }
            !k.all { kt -> g.any { it == kt || (kt.length > 4 && levenshtein(it, kt) <= 1) } }
        }
        return if (missing.isEmpty()) CheckResult(Outcome.CORRECT, matched = answer.primary)
        else CheckResult(Outcome.WRONG, missing.map { Issue(ErrorKind.MISSING_KEYWORD, it, null) }, answer.primary)
    }

    fun checkSentence(answer: Answer, given: String): CheckResult {
        val results = answer.accepted.filter { it.isNotBlank() }.map { compareSentence(it, given) }
        return results.minByOrNull { rank(it) } ?: CheckResult(Outcome.WRONG)
    }

    private fun rank(r: CheckResult): Int = when (r.outcome) {
        Outcome.CORRECT -> 0
        Outcome.CORRECT_WITH_WARNING -> 1
        Outcome.WRONG -> 2 + r.issues.size
    }

    fun compareSentence(expected: String, given: String): CheckResult {
        if (norm(expected) == norm(given)) {
            val cap = capitalizationIssues(expected, given)
            return if (cap.isEmpty()) CheckResult(Outcome.CORRECT, matched = expected)
            else CheckResult(Outcome.CORRECT_WITH_WARNING, cap, expected)
        }
        val e = tokens(expected).map { fold(it) }
        val g = tokens(given).map { fold(it) }

        // the same words in the same order: only punctuation differs ("guten Morgen Ich heiße Anna" from speech
        // recognition has no "!" or "."). Punctuation is not graded; a lower-case noun is still pointed out.
        if (e == g) {
            val cap = capitalizationIssues(expected, given)
            return if (cap.isEmpty()) CheckResult(Outcome.CORRECT, matched = expected)
            else CheckResult(Outcome.CORRECT_WITH_WARNING, cap, expected)
        }

        // whole-sentence typo tolerance: one small slip in a sentence counts as right (with a warning)
        val typos = if (e.size == g.size) e.zip(g).filter { (a, b) -> a != b } else null
        if (typos != null && typos.isNotEmpty() && typos.size <= 1 && typos.all { (a, b) -> isTypo(a, b) }) {
            return CheckResult(Outcome.CORRECT_WITH_WARNING, typos.map { Issue(ErrorKind.SPELLING, it.first, it.second) }, expected)
        }
        // same multiset of words, other order
        if (e.sorted() == g.sorted()) {
            return CheckResult(Outcome.WRONG, listOf(Issue(ErrorKind.WORD_ORDER, expected, given)), expected)
        }
        return CheckResult(Outcome.WRONG, diagnose(e, g), expected)
    }

    /** Word-level alignment (LCS) and classification of every difference. */
    fun diagnose(e: List<String>, g: List<String>): List<Issue> {
        val ops = align(e, g)
        val issues = mutableListOf<Issue>()
        var i = 0
        while (i < ops.size) {
            val op = ops[i]
            // a deletion directly followed by an insertion is a substitution
            if (op is Op.Del && i + 1 < ops.size && ops[i + 1] is Op.Ins) {
                issues += classify(op.word, (ops[i + 1] as Op.Ins).word); i += 2; continue
            }
            if (op is Op.Ins && i + 1 < ops.size && ops[i + 1] is Op.Del) {
                issues += classify((ops[i + 1] as Op.Del).word, op.word); i += 2; continue
            }
            when (op) {
                is Op.Del -> issues += Issue(ErrorKind.MISSING_WORD, op.word, null)
                is Op.Ins -> issues += Issue(ErrorKind.EXTRA_WORD, null, op.word)
                is Op.Keep -> {}
            }
            i++
        }
        // the same word missing at one place and extra at another = moved word
        val missing = issues.filter { it.kind == ErrorKind.MISSING_WORD }
        val extra = issues.filter { it.kind == ErrorKind.EXTRA_WORD }
        val moved = missing.filter { m -> extra.any { it.given == m.expected } }
        if (moved.isNotEmpty()) {
            issues.removeAll { it.kind == ErrorKind.MISSING_WORD && moved.any { m -> m.expected == it.expected } }
            issues.removeAll { it.kind == ErrorKind.EXTRA_WORD && moved.any { m -> m.expected == it.given } }
            moved.forEach { issues += Issue(ErrorKind.WORD_ORDER, it.expected, it.expected) }
        }
        return issues
    }

    /** Tokens are already umlaut-folded (ä = ae). */
    fun classify(expected: String, given: String): Issue = when {
        expected in DETERMINERS && given in DETERMINERS -> Issue(ErrorKind.ARTICLE_OR_CASE, expected, given)
        isUmlautSlip(expected, given) -> Issue(ErrorKind.STEM_VOWEL, expected, given)
        isInflection(expected, given) -> Issue(ErrorKind.ENDING, expected, given)
        isTypo(expected, given) -> Issue(ErrorKind.SPELLING, expected, given)
        else -> Issue(ErrorKind.WRONG_WORD, expected, given)
    }

    /** Same stem, only grammatical ending letters differ: helfe/helft, nette/netten, Besucher/Besuchern. */
    private fun isInflection(a: String, b: String): Boolean {
        val p = a.commonPrefixWith(b).length
        if (p < 3) return false
        val diff = a.drop(p) + b.drop(p)
        return diff.isNotEmpty() && diff.length <= 4 && diff.all { it in "enmrst" }
    }

    /** a/o/u vs ae/oe/ue (folded umlaut) — a grammar error (stem change, plural), not a typo. */
    private fun isUmlautSlip(a: String, b: String): Boolean {
        val (long, short) = if (a.length > b.length) a to b else b to a
        if (long.length != short.length + 1) return false
        for (i in 1 until long.length) {
            if (long[i] == 'e' && long[i - 1] in "aou" && long.removeRange(i, i + 1) == short) return true
        }
        return false
    }

    private fun isTypo(a: String, b: String): Boolean {
        if (a in DETERMINERS || b in DETERMINERS) return false
        if (isInflection(a, b) || isUmlautSlip(a, b)) return false
        val d = levenshtein(a, b)
        return d == 1 && a.length >= 4 || d == 2 && a.length >= 8
    }

    private fun capitalizationIssues(expected: String, given: String): List<Issue> {
        if (policy.caseSensitive) return emptyList()
        val e = rawTokens(expected)
        val g = rawTokens(given)
        if (e.size != g.size) return emptyList()
        // a capital at the start of a sentence is not a noun: speech recognition and quick typing drop it
        val sentenceStarts = Regex("""[\p{L}\p{N}]+""").findAll(expected).withIndex().filter { (i, m) ->
            i == 0 || expected.substring(0, m.range.first).trimEnd().let { it.endsWith('.') || it.endsWith('!') || it.endsWith('?') || it.endsWith(':') }
        }.map { it.index }.toSet()
        return e.zip(g).withIndex().filter { (idx, p) ->
            val (a, b) = p
            idx !in sentenceStarts && a.first().isUpperCase() && b.first().isLowerCase() && a.lowercase() == b.lowercase()
        }.map { Issue(ErrorKind.CAPITALIZATION, it.value.first, it.value.second) }
    }

    // ---------------- normalization ----------------

    fun norm(s: String): String {
        var t = s.trim()
            .replace('’', '\'').replace('‘', '\'')
            .replace(Regex("[„“”«»\"]"), "")
            .replace('–', '-').replace('—', '-')
        if (policy.collapseWhitespace) t = t.replace(Regex("\\s+"), " ")
        if (policy.ignoreFinalPunctuation) t = t.replace(Regex("[.!?…]+$"), "").trim()
        t = t.replace(Regex("\\s+([,.!?;:])"), "$1")
        if (!policy.caseSensitive) t = t.lowercase()
        if (policy.umlautFallbacks) t = fold(t)
        return t
    }

    /** ä->ae, ö->oe, ü->ue, ß->ss so a keyboard without umlauts is never punished. */
    fun fold(s: String): String = s.lowercase()
        .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")

    private fun rawTokens(s: String) = s.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
    fun tokens(s: String) = rawTokens(s).map { it.lowercase() }

    // ---------------- alignment ----------------

    private sealed interface Op {
        val word: String
        data class Keep(override val word: String) : Op
        data class Del(override val word: String) : Op   // expected but not given
        data class Ins(override val word: String) : Op   // given but not expected
    }

    private fun align(e: List<String>, g: List<String>): List<Op> {
        val n = e.size; val m = g.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0)
            dp[i][j] = if (e[i] == g[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        val out = mutableListOf<Op>()
        var i = 0; var j = 0
        while (i < n && j < m) {
            when {
                e[i] == g[j] -> { out += Op.Keep(e[i]); i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> { out += Op.Del(e[i]); i++ }
                else -> { out += Op.Ins(g[j]); j++ }
            }
        }
        while (i < n) out += Op.Del(e[i++])
        while (j < m) out += Op.Ins(g[j++])
        return out
    }

    companion object {
        val DETERMINERS: Set<String> = buildSet {
            addAll(listOf("der", "die", "das", "den", "dem", "des"))
            val stems = listOf("ein", "kein", "mein", "dein", "sein", "ihr", "unser", "euer", "eur", "dies", "jed", "welch")
            for (s in stems) for (end in listOf("", "e", "en", "em", "er", "es")) add(s + end)
        }

        fun levenshtein(a: String, b: String): Int {
            val prev = IntArray(b.length + 1) { it }
            val cur = IntArray(b.length + 1)
            for (i in 1..a.length) {
                cur[0] = i
                for (j in 1..b.length) {
                    cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                }
                System.arraycopy(cur, 0, prev, 0, cur.size)
            }
            return prev[b.length]
        }
    }
}
