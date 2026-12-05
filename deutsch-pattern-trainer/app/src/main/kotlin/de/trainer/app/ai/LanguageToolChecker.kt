package de.trainer.app.ai

import de.trainer.core.ai.GrammarChecker
import de.trainer.core.ai.GrammarIssue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * LanguageTool public API: free and without a key (limits: ~20 requests and 75 KB per minute per IP).
 * Used for free writing / transcribed speaking. Returns null when offline — the app then relies on its own checks.
 */
class LanguageToolChecker(
    private val endpoint: String = "https://api.languagetool.org/v2/check",
) : GrammarChecker {
    override val name = "LanguageTool"
    private val http = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun check(text: String, language: String): List<GrammarIssue>? = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder().add("language", language).add("text", text).build()
            http.newCall(Request.Builder().url(endpoint).post(body).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val root = json.parseToJsonElement(resp.body!!.string()).jsonObject
                root["matches"]!!.jsonArray.map { m ->
                    val o = m.jsonObject
                    val rule = o["rule"]?.jsonObject
                    GrammarIssue(
                        message = o["message"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        offset = o["offset"]!!.jsonPrimitive.int,
                        length = o["length"]!!.jsonPrimitive.int,
                        replacements = o["replacements"]?.jsonArray?.take(3)?.mapNotNull { it.jsonObject["value"]?.jsonPrimitive?.contentOrNull }.orEmpty(),
                        ruleId = rule?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty(),
                        category = rule?.get("category")?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                }
            }
        }.getOrNull()
    }
}
