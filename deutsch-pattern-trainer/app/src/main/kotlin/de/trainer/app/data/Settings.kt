package de.trainer.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class UserSettings(
    /** voice id from VoiceCatalog, or "system" for the phone's TTS */
    val voiceDefault: String = "system",
    /** second voice for dialogue partner B / other speakers */
    val voiceSecond: String = "system",
    val speechRate: Float = 1.0f,
    val grammarCheckOnline: Boolean = true,
    val unlockAll: Boolean = false,
    val autoPlayAnswer: Boolean = true,
    /** future: "none" | "claude" | "local" — the AI provider for partner/examiner roles */
    val llmProvider: String = "none",
    /** API key for the chosen provider; stays in the app's private storage, never in the repository */
    val llmApiKey: String = "",
    /** generated-sentence frames the learner marked as odd ("verbId:collocationIndex") */
    val blockedFrames: Set<String> = emptySet(),
)

class SettingsRepository(private val context: Context) {
    private object K {
        val voiceDefault = stringPreferencesKey("voiceDefault")
        val voiceSecond = stringPreferencesKey("voiceSecond")
        val rate = floatPreferencesKey("rate")
        val grammar = booleanPreferencesKey("grammarOnline")
        val unlockAll = booleanPreferencesKey("unlockAll")
        val autoPlay = booleanPreferencesKey("autoPlay")
        val llm = stringPreferencesKey("llm")
        val llmKey = stringPreferencesKey("llmKey")
        val blocked = stringSetPreferencesKey("blockedFrames")
        val lastBackup = androidx.datastore.preferences.core.longPreferencesKey("lastBackupMs")
    }

    /** when the learner last saved a backup file (0 = never) */
    val lastBackupMs: Flow<Long> = context.dataStore.data.map { it[K.lastBackup] ?: 0L }
    suspend fun markBackup(ms: Long) { context.dataStore.edit { it[K.lastBackup] = ms } }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            voiceDefault = p[K.voiceDefault] ?: "system",
            voiceSecond = p[K.voiceSecond] ?: "system",
            speechRate = p[K.rate] ?: 1.0f,
            grammarCheckOnline = p[K.grammar] ?: true,
            unlockAll = p[K.unlockAll] ?: false,
            autoPlayAnswer = p[K.autoPlay] ?: true,
            llmProvider = p[K.llm] ?: "none",
            llmApiKey = p[K.llmKey] ?: "",
            blockedFrames = p[K.blocked] ?: emptySet(),
        )
    }

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { p ->
            val cur = UserSettings(
                voiceDefault = p[K.voiceDefault] ?: "system", voiceSecond = p[K.voiceSecond] ?: "system",
                speechRate = p[K.rate] ?: 1.0f, grammarCheckOnline = p[K.grammar] ?: true,
                unlockAll = p[K.unlockAll] ?: false, autoPlayAnswer = p[K.autoPlay] ?: true, llmProvider = p[K.llm] ?: "none", llmApiKey = p[K.llmKey] ?: "",
                blockedFrames = p[K.blocked] ?: emptySet(),
            )
            val n = transform(cur)
            p[K.voiceDefault] = n.voiceDefault; p[K.voiceSecond] = n.voiceSecond; p[K.rate] = n.speechRate
            p[K.grammar] = n.grammarCheckOnline; p[K.unlockAll] = n.unlockAll; p[K.autoPlay] = n.autoPlayAnswer; p[K.llm] = n.llmProvider; p[K.llmKey] = n.llmApiKey
            p[K.blocked] = n.blockedFrames
        }
    }
}
