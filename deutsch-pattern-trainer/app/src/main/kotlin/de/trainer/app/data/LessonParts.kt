package de.trainer.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.partStore by preferencesDataStore("lesson_parts")

/**
 * Which parts of a lesson the learner has finished: key "<lessonId>/<partKey>" -> best percent
 * (100 for reading parts that were marked as done).
 */
class LessonPartsRepository(private val context: Context) {
    fun of(lessonId: String): Flow<Map<String, Int>> = context.partStore.data.map { p ->
        p.asMap().mapNotNull { (k, v) ->
            if (k.name.startsWith("$lessonId/") && v is Int) k.name.removePrefix("$lessonId/") to v else null
        }.toMap()
    }

    /** every finished part of every lesson: "<lessonId>/<partKey>" -> percent */
    val all: Flow<Map<String, Int>> = context.partStore.data.map { p ->
        p.asMap().mapNotNull { (k, v) -> if (v is Int) k.name to v else null }.toMap()
    }

    suspend fun done(lessonId: String, partKey: String, percent: Int) {
        val k = intPreferencesKey("$lessonId/$partKey")
        context.partStore.edit { p -> p[k] = maxOf(p[k] ?: -1, percent.coerceIn(0, 100)) }
    }

    suspend fun dump(): Map<String, Int> = context.partStore.data.first().asMap()
        .mapNotNull { (k, v) -> if (v is Int) k.name to v else null }.toMap()

    suspend fun restore(entries: Map<String, Int>) {
        context.partStore.edit { p -> p.clear(); entries.forEach { (k, v) -> p[intPreferencesKey(k)] = v } }
    }
}
