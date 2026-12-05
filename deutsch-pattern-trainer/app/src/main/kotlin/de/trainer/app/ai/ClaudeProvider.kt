package de.trainer.app.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import de.trainer.app.data.UserSettings
import de.trainer.core.ai.ChatMessage
import de.trainer.core.ai.LlmProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Claude via the official Anthropic Java SDK (works from Kotlin).
 * Used only when the learner enables it in Settings and enters their own API key.
 * Refusals: the server-side fallback ("default") retries on a suitable model automatically.
 */
class ClaudeProvider(private val apiKey: String, private val model: String = MODEL) : LlmProvider {
    override val id = "claude"
    override val displayName = "Claude"
    override val available get() = apiKey.isNotBlank()

    private val client: AnthropicClient by lazy { AnthropicOkHttpClient.builder().apiKey(apiKey).build() }

    override suspend fun complete(system: String, messages: List<ChatMessage>, maxTokens: Int): String? = withContext(Dispatchers.IO) {
        if (!available || messages.isEmpty()) return@withContext null
        runCatching {
            val b = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens.toLong().coerceAtLeast(1024))
                .system(system)
                .fallbacksDefault()
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            for (m in messages) when (m.role) {
                ChatMessage.Role.USER -> b.addUserMessage(m.text)
                ChatMessage.Role.ASSISTANT -> b.addAssistantMessage(m.text)
            }
            val r = client.beta().messages().create(b.build())
            if (r.stopReason().orElse(null) == BetaStopReason.REFUSAL) return@runCatching null
            r.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("").ifBlank { null }
        }.getOrNull()
    }

    companion object { const val MODEL = "claude-opus-5-5" }
}

/** Picks the provider from the current settings; the rest of the app only sees LlmProvider. */
class LlmRouter : LlmProvider {
    @Volatile private var current: LlmProvider? = null
    @Volatile private var key: Pair<String, String>? = null

    fun update(s: UserSettings) {
        val k = s.llmProvider to s.llmApiKey
        if (k == key) return
        key = k
        current = when (s.llmProvider) {
            "claude" -> ClaudeProvider(s.llmApiKey)
            else -> null
        }
    }

    override val id get() = current?.id ?: "none"
    override val displayName get() = current?.displayName ?: "—"
    override val available get() = current?.available == true
    override suspend fun complete(system: String, messages: List<ChatMessage>, maxTokens: Int): String? =
        current?.complete(system, messages, maxTokens)
}
