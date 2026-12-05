package de.trainer.core.ai

import de.trainer.core.content.CourseIndex
import de.trainer.core.content.Lesson
import de.trainer.core.content.Pattern

/*
 * AI architecture. The app works fully without any of these (offline checker + rubric).
 * Plug-in points, from cheapest to strongest:
 *   GrammarChecker   – LanguageTool public endpoint (free, no key)     [implemented in :app]
 *   LlmProvider      – any chat model; NONE today. Later: Claude, a local model, …
 * Every feature asks AiServices for a capability and degrades gracefully when it is missing.
 */

data class GrammarIssue(
    val message: String,
    val offset: Int,
    val length: Int,
    val replacements: List<String> = emptyList(),
    val ruleId: String = "",
    val category: String = "",
)

interface GrammarChecker {
    val name: String
    /** @return null when the service is unreachable (offline, rate-limited) — never throws. */
    suspend fun check(text: String, language: String = "de-DE"): List<GrammarIssue>?
}

data class ChatMessage(val role: Role, val text: String) {
    enum class Role { USER, ASSISTANT }
}

interface LlmProvider {
    val id: String
    val displayName: String
    /** false while not configured (e.g. no API key yet): features hide themselves. */
    val available: Boolean get() = true
    /** @return the model's reply, or null when unavailable. */
    suspend fun complete(system: String, messages: List<ChatMessage>, maxTokens: Int = 600): String?
}

/** Registry the UI talks to. Swapping in an API-backed provider later changes nothing else. */
class AiServices(
    val grammar: GrammarChecker?,
    val llm: LlmProvider?,
) {
    val canCheckGrammar get() = grammar != null
    val canConverse get() = llm?.available == true
}

/**
 * Builds the system prompts for the roles that need a language model (partner, examiner, tutor).
 * Kept here — independent of any vendor — so the pedagogy is versioned with the course,
 * not with the provider. Prompts restrict the model to what the learner has already met.
 */
class RolePrompts(private val index: CourseIndex) {

    fun partner(lesson: Lesson, scenarioFa: String): String {
        val vocab = index.vocabularyUpTo(lesson).joinToString(", ") { it.headword }
        val patterns = patternsUpTo(lesson).joinToString("\n") { "- ${it.formula}  e.g. ${it.examples.firstOrNull()?.de ?: ""}" }
        return """
            You are a friendly German conversation partner for a Persian-speaking learner at level ${lesson.cefr} (${lesson.termId}, lesson ${lesson.number}).
            Scenario (Persian): $scenarioFa
            Rules:
            - Speak only German, 1–2 short sentences per turn, then ask a question that makes the learner use one of the sentence patterns below.
            - Use ONLY these patterns and vocabulary (plus basic function words). Never introduce grammar beyond them.
            - After the learner's turn, if it contains an error, first give the corrected sentence after the tag [KORREKTUR], then continue the conversation.
            - At the very end of each reply add a line [FEHLER] with a JSON list of error categories you corrected (e.g. ["ARTICLE_OR_CASE","WORD_ORDER"]), or [] if none.
            Patterns:
            $patterns
            Vocabulary:
            $vocab
        """.trimIndent()
    }

    fun examiner(taskFa: String, criteria: List<String>, level: String): String = """
        You are a strict but fair German examiner (Goethe/telc style) for level $level.
        Task given to the learner (Persian): $taskFa
        Score the learner's answer against these criteria: ${criteria.joinToString(" | ")}.
        Reply as JSON: {"score":0-100,"criteria":[{"name":"…","ok":true|false,"commentFa":"…"}],"corrected":"…","errors":[{"wrong":"…","right":"…","category":"…","explanationFa":"…"}]}
    """.trimIndent()

    fun tutor(lesson: Lesson): String = """
        You explain German to a Persian speaker at level ${lesson.cefr}. Answer in Persian, quote German in backticks,
        use only examples built from these patterns: ${lesson.patterns.joinToString("; ") { it.formula }}.
        Prefer showing 3 contrasting example sentences over stating rules.
    """.trimIndent()

    private fun patternsUpTo(lesson: Lesson): List<Pattern> =
        index.course.lessons.filter { it.isWritten && it.globalIndex <= lesson.globalIndex }
            .flatMap { it.patterns }.filter { it.isNew }
            .takeLast(40)
}
