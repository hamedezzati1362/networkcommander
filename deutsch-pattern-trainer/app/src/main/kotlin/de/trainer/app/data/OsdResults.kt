package de.trainer.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.osdStore by preferencesDataStore("osd_results")

/** one sitting of a mock exam: points per task (only tasks done so far) */
@Serializable
data class OsdAttempt(val startedMs: Long, val points: Map<String, Int> = emptyMap(), val finishedMs: Long? = null)

@Serializable
data class OsdHistory(val current: OsdAttempt? = null, val finished: List<OsdAttempt> = emptyList())

/** Mock-exam results, kept apart from the course progress (separate DataStore file). */
class OsdResultsRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private fun key(examId: String) = stringPreferencesKey("exam:$examId")

    fun history(examId: String): Flow<OsdHistory> = context.osdStore.data.map { p ->
        p[key(examId)]?.let { runCatching { json.decodeFromString(OsdHistory.serializer(), it) }.getOrNull() } ?: OsdHistory()
    }

    private suspend fun update(examId: String, f: (OsdHistory) -> OsdHistory) {
        context.osdStore.edit { p ->
            val old = p[key(examId)]?.let { runCatching { json.decodeFromString(OsdHistory.serializer(), it) }.getOrNull() } ?: OsdHistory()
            p[key(examId)] = json.encodeToString(OsdHistory.serializer(), f(old))
        }
    }

    suspend fun recordTask(examId: String, taskId: String, points: Int) = update(examId) { h ->
        val cur = h.current ?: OsdAttempt(System.currentTimeMillis())
        h.copy(current = cur.copy(points = cur.points + (taskId to points)))
    }

    suspend fun finish(examId: String) = update(examId) { h ->
        val cur = h.current ?: return@update h
        OsdHistory(null, (h.finished + cur.copy(finishedMs = System.currentTimeMillis())).takeLast(20))
    }

    /** every exam's history as raw JSON strings (backup) */
    suspend fun dump(): Map<String, String> = context.osdStore.data.first().asMap()
        .mapNotNull { (k, v) -> if (k.name.startsWith("exam:") && v is String) k.name to v else null }.toMap()

    suspend fun restore(entries: Map<String, String>) {
        context.osdStore.edit { p ->
            p.clear()
            entries.filterKeys { it.startsWith("exam:") }.forEach { (k, v) -> p[stringPreferencesKey(k)] = v }
        }
    }

    suspend fun restart(examId: String) = update(examId) { it.copy(current = null) }
}
