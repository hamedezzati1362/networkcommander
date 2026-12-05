package de.trainer.app.speech

import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Offline neural TTS (Piper voices through sherpa-onnx). Synthesised audio is cached as WAV:
 * every sentence is generated once per voice and speed, later taps play instantly.
 */
class PiperEngine(private val installer: VoiceInstaller, private val cacheDir: File) {
    private val loaded = LinkedHashMap<String, OfflineTts>()   // voice id -> engine (max 2 kept)
    private val lock = Mutex()

    suspend fun synthesize(voice: VoiceInfo, text: String, speed: Float): File = withContext(Dispatchers.Default) {
        val file = File(cacheDir, "tts/${voice.id}/${hash("$text|$speed")}.wav")
        if (file.exists()) return@withContext file
        val audio = lock.withLock { engine(voice).generate(text, 0, speed) }
        file.parentFile?.mkdirs()
        writeWav16(file, audio.samples, audio.sampleRate)
        file
    }

    private suspend fun engine(voice: VoiceInfo): OfflineTts {
        loaded[voice.id]?.let { return it }
        val dir = installer.dir(voice)
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = File(dir, "model.onnx").absolutePath,
                    tokens = File(dir, "tokens.txt").absolutePath,
                    dataDir = installer.espeakDataDir().absolutePath,
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu",
            ),
        )
        val tts = OfflineTts(assetManager = null, config = config)
        if (loaded.size >= 2) loaded.remove(loaded.keys.first())?.release()
        loaded[voice.id] = tts
        return tts
    }

    fun release() { loaded.values.forEach { it.release() }; loaded.clear() }

    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun writeWav16(file: File, samples: FloatArray, rate: Int) {
        DataOutputStream(FileOutputStream(file).buffered()).use { out ->
            val dataLen = samples.size * 2
            fun le32(v: Int) { out.write(v and 0xff); out.write(v shr 8 and 0xff); out.write(v shr 16 and 0xff); out.write(v shr 24 and 0xff) }
            fun le16(v: Int) { out.write(v and 0xff); out.write(v shr 8 and 0xff) }
            out.writeBytes("RIFF"); le32(36 + dataLen); out.writeBytes("WAVE")
            out.writeBytes("fmt "); le32(16); le16(1); le16(1); le32(rate); le32(rate * 2); le16(2); le16(16)
            out.writeBytes("data"); le32(dataLen)
            for (s in samples) le16((s.coerceIn(-1f, 1f) * 32767).toInt())
        }
    }
}
