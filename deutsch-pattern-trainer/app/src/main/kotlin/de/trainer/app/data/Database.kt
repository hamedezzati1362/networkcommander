package de.trainer.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/*
 * Learner data only. Course content is NOT stored here (it is read from the bundled JSON);
 * everything references content by its stable ids, so a new content version keeps all progress.
 */

/** One answer the learner gave. The raw history behind statistics and the error book. */
@kotlinx.serialization.Serializable
@Entity(tableName = "attempt", indices = [Index("itemId"), Index("lessonId")])
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: String,
    val lessonId: String,
    val kind: String,
    val given: String,
    val expected: String,
    val correct: Boolean,
    val warning: Boolean,
    /** comma separated ErrorKind names */
    val errorKinds: String,
    /** comma separated grammar topic ids, e.g. KS02,KS03 */
    val topicIds: String,
    val viaSpeech: Boolean,
    val timestampMs: Long,
)

/** Error book: one row per item the learner got wrong, until mastered again. */
@kotlinx.serialization.Serializable
@Entity(tableName = "error_entry", indices = [Index("lessonId"), Index("resolved")])
data class ErrorEntity(
    @PrimaryKey val itemId: String,
    val lessonId: String,
    val kind: String,
    val prompt: String,
    val expected: String,
    val lastGiven: String,
    val errorKinds: String,
    val topicIds: String,
    val wrongCount: Int,
    /** correct answers in a row since the last error; 3 => resolved */
    val streak: Int,
    val resolved: Boolean,
    val lastSeenMs: Long,
)

/** Spaced-repetition card (FSRS state). */
@kotlinx.serialization.Serializable
@Entity(tableName = "srs_card", indices = [Index("dueMs")])
data class CardEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val refId: String,
    val lessonId: String,
    val stability: Double,
    val difficulty: Double,
    val reps: Int,
    val lapses: Int,
    val lastReviewMs: Long,
    val dueMs: Long,
)

@kotlinx.serialization.Serializable
@Entity(tableName = "lesson_progress")
data class LessonProgressEntity(
    @PrimaryKey val lessonId: String,
    /** index of the furthest step reached */
    val stepReached: Int,
    val masteryBest: Int,
    val passed: Boolean,
    val passedAtMs: Long?,
)

@Dao
interface ProgressDao {
    @Insert suspend fun insertAttempt(a: AttemptEntity)

    @Query("SELECT * FROM error_entry WHERE itemId = :id") suspend fun error(id: String): ErrorEntity?
    @Upsert suspend fun upsertError(e: ErrorEntity)
    @Query("SELECT * FROM error_entry WHERE resolved = 0 ORDER BY lastSeenMs DESC") fun openErrors(): Flow<List<ErrorEntity>>
    @Query("SELECT COUNT(*) FROM error_entry WHERE resolved = 0") fun openErrorCount(): Flow<Int>

    @Query("SELECT * FROM srs_card WHERE id = :id") suspend fun card(id: String): CardEntity?
    @Upsert suspend fun upsertCard(c: CardEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertCardsIfAbsent(c: List<CardEntity>)
    @Query("SELECT * FROM srs_card WHERE dueMs <= :now AND id NOT LIKE 'speak:%' ORDER BY dueMs LIMIT :limit") suspend fun dueCards(now: Long, limit: Int): List<CardEntity>
    @Query("SELECT COUNT(*) FROM srs_card WHERE dueMs <= :now AND id NOT LIKE 'speak:%'") fun dueCount(now: Long): Flow<Int>
    /** cards of the speaking course (id "speak:<item id>") */
    @Query("SELECT * FROM srs_card WHERE dueMs <= :now AND id LIKE 'speak:%' ORDER BY dueMs LIMIT :limit") suspend fun dueSpeakCards(now: Long, limit: Int): List<CardEntity>
    @Query("SELECT COUNT(*) FROM srs_card WHERE dueMs <= :now AND id LIKE 'speak:%'") fun dueSpeakCount(now: Long): Flow<Int>
    @Query("SELECT COUNT(*) FROM srs_card WHERE id LIKE 'speak:%'") fun speakCardCount(): Flow<Int>

    @Query("SELECT * FROM lesson_progress") fun allProgress(): Flow<List<LessonProgressEntity>>
    @Query("SELECT * FROM lesson_progress WHERE lessonId = :id") suspend fun progress(id: String): LessonProgressEntity?
    @Upsert suspend fun upsertProgress(p: LessonProgressEntity)

    @Query("SELECT errorKinds AS kinds, COUNT(*) AS n FROM attempt WHERE correct = 0 GROUP BY errorKinds ORDER BY n DESC LIMIT 20")
    suspend fun errorStats(): List<KindCount>
    @Query("SELECT topicIds AS kinds, COUNT(*) AS n FROM attempt WHERE correct = 0 AND topicIds != '' GROUP BY topicIds ORDER BY n DESC LIMIT 20")
    suspend fun topicErrorStats(): List<KindCount>

    // ---- backup / restore
    @Query("SELECT * FROM attempt ORDER BY id") suspend fun allAttempts(): List<AttemptEntity>
    @Query("SELECT * FROM error_entry") suspend fun allErrors(): List<ErrorEntity>
    @Query("SELECT * FROM srs_card") suspend fun allCards(): List<CardEntity>
    @Query("SELECT * FROM lesson_progress") suspend fun allProgressOnce(): List<LessonProgressEntity>
    @Query("DELETE FROM attempt") suspend fun clearAttempts()
    @Query("DELETE FROM error_entry") suspend fun clearErrors()
    @Query("DELETE FROM srs_card") suspend fun clearCards()
    @Query("DELETE FROM lesson_progress") suspend fun clearProgress()
    @Insert suspend fun insertAttempts(a: List<AttemptEntity>)
    @Upsert suspend fun upsertErrors(e: List<ErrorEntity>)
    @Upsert suspend fun upsertCards(c: List<CardEntity>)
    @Upsert suspend fun upsertProgressAll(p: List<LessonProgressEntity>)

    @Query("SELECT itemId, correct, viaSpeech, timestampMs FROM attempt") fun answers(): Flow<List<AnswerRow>>
    @Query("SELECT itemId FROM error_entry WHERE resolved = 0") fun openErrorItemIds(): Flow<List<String>>
}

data class KindCount(val kinds: String, val n: Int)

/** the columns per-pattern mastery needs from the answer history */
data class AnswerRow(val itemId: String, val correct: Boolean, val viaSpeech: Boolean, val timestampMs: Long)

@Database(
    entities = [AttemptEntity::class, ErrorEntity::class, CardEntity::class, LessonProgressEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun progress(): ProgressDao

    companion object {
        fun build(context: Context) =
            Room.databaseBuilder(context, AppDatabase::class.java, "trainer.db").build()
    }
}
