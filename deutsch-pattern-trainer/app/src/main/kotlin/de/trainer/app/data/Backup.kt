package de.trainer.app.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** settings that travel with a backup — never the API key */
@Serializable
data class BackupSettings(
    val voiceDefault: String = "system",
    val voiceSecond: String = "system",
    val speechRate: Float = 1.0f,
    val grammarCheckOnline: Boolean = true,
    val unlockAll: Boolean = false,
    val autoPlayAnswer: Boolean = true,
    val llmProvider: String = "none",
    val blockedFrames: Set<String> = emptySet(),
)

/** Everything the learner has done, in one JSON file (content is not included: it ships with the app). */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val formatVersion: Int = 1,
    val createdMs: Long,
    val appVersion: String = "",
    val contentVersion: String = "",
    val attempts: List<AttemptEntity> = emptyList(),
    val errors: List<ErrorEntity> = emptyList(),
    val cards: List<CardEntity> = emptyList(),
    val lessons: List<LessonProgressEntity> = emptyList(),
    val settings: BackupSettings = BackupSettings(),
    /** ÖSD mock-exam histories: DataStore key -> JSON */
    val osd: Map<String, String> = emptyMap(),
    /** finished lesson parts: "<lessonId>/<partKey>" -> best percent */
    val parts: Map<String, Int> = emptyMap(),
) {
    val summaryFa get() = "${lessons.count { it.passed }} درس قبول‌شده، ${attempts.size} پاسخ، ${cards.size} کارت مرور، ${errors.count { !it.resolved }} خطای باز، ${osd.size} آزمون ÖSD"

    companion object { const val FORMAT = "deutsch-pattern-trainer-backup" }
}

object BackupCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(b: BackupFile): String = json.encodeToString(BackupFile.serializer(), b)

    /** @throws IllegalArgumentException with a Persian message when the file is not a usable backup */
    fun decode(text: String): BackupFile {
        val b = runCatching { json.decodeFromString(BackupFile.serializer(), text) }
            .getOrElse { throw IllegalArgumentException("این فایل پشتیبان این برنامه نیست یا خراب است.") }
        require(b.format == BackupFile.FORMAT) { "این فایل پشتیبان این برنامه نیست." }
        require(b.formatVersion <= 1) { "این پشتیبان با نسخهٔ جدیدتر برنامه ساخته شده؛ اول برنامه را به‌روز کنید." }
        require(b.attempts.map { it.id }.toSet().size == b.attempts.size) { "پشتیبان خراب است (شناسهٔ تکراری)." }
        return b
    }
}

/** Export / import of all learner data. Import replaces the current data in one transaction. */
class BackupRepository(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val osd: OsdResultsRepository,
    private val parts: LessonPartsRepository? = null,
    private val appVersion: String,
    private val contentVersion: suspend () -> String,
) {
    suspend fun export(): String {
        val d = db.progress()
        val s = settings.settings.first()
        val b = BackupFile(
            createdMs = System.currentTimeMillis(), appVersion = appVersion, contentVersion = contentVersion(),
            attempts = d.allAttempts(), errors = d.allErrors(), cards = d.allCards(), lessons = d.allProgressOnce(),
            settings = BackupSettings(s.voiceDefault, s.voiceSecond, s.speechRate, s.grammarCheckOnline, s.unlockAll, s.autoPlayAnswer, s.llmProvider, s.blockedFrames),
            osd = osd.dump(),
            parts = parts?.dump().orEmpty(),
        )
        return BackupCodec.encode(b)
    }

    suspend fun import(text: String): BackupFile {
        val b = BackupCodec.decode(text)
        val d = db.progress()
        db.withTransaction {
            d.clearAttempts(); d.clearErrors(); d.clearCards(); d.clearProgress()
            b.attempts.chunked(500).forEach { d.insertAttempts(it) }
            d.upsertErrors(b.errors); d.upsertCards(b.cards); d.upsertProgressAll(b.lessons)
        }
        settings.update {
            it.copy(voiceDefault = b.settings.voiceDefault, voiceSecond = b.settings.voiceSecond, speechRate = b.settings.speechRate,
                grammarCheckOnline = b.settings.grammarCheckOnline, unlockAll = b.settings.unlockAll, autoPlayAnswer = b.settings.autoPlayAnswer,
                llmProvider = b.settings.llmProvider, blockedFrames = b.settings.blockedFrames) // the API key stays as it is on this phone
        }
        osd.restore(b.osd)
        parts?.restore(b.parts)
        return b
    }
}
