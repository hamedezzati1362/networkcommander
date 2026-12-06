package de.trainer.app

import de.trainer.app.data.AttemptEntity
import de.trainer.app.data.BackupCodec
import de.trainer.app.data.BackupFile
import de.trainer.app.data.BackupSettings
import de.trainer.app.data.CardEntity
import de.trainer.app.data.LessonProgressEntity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class BackupCodecTest {
    private val sample = BackupFile(
        createdMs = 1_765_000_000_000, appVersion = "0.2.0", contentVersion = "1.0.4",
        attempts = listOf(AttemptEntity(1, "A1.1-L01-x-1", "A1.1-L01", "transformation", "Ich bin müde", "Ich bin müde.", true, false, "", "VB01", true, 1L)),
        cards = listOf(CardEntity("PATTERN:VB01-01", "PATTERN", "VB01-01", "A1.1-L01", 2.5, 5.0, 1, 0, 1L, 2L)),
        lessons = listOf(LessonProgressEntity("A1.1-L01", 9, 92, true, 3L)),
        settings = BackupSettings(voiceDefault = "thorsten-medium", blockedFrames = setOf("v1:0")),
        osd = mapOf("exam:za1-mock-1" to "{\"finished\":[]}"),
    )

    @Test fun `round trip keeps every record`() {
        val back = BackupCodec.decode(BackupCodec.encode(sample))
        assertEquals(sample, back)
    }

    @Test fun `api key is never part of a backup`() {
        assertFalse(BackupCodec.encode(sample).contains("llmApiKey"))
    }

    @Test fun `foreign or newer files are refused`() {
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("{\"hello\":1}") }
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode("not json") }
        assertFailsWith<IllegalArgumentException> {
            BackupCodec.decode(BackupCodec.encode(sample).replace("\"formatVersion\":1", "\"formatVersion\":2"))
        }
        assertFailsWith<IllegalArgumentException> { BackupCodec.decode(BackupCodec.encode(sample.copy(attempts = sample.attempts + sample.attempts))) }
    }
}
