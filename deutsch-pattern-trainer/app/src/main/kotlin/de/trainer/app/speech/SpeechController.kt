package de.trainer.app.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import de.trainer.app.data.UserSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/** Which of the two chosen voices speaks (dialogues alternate speakers). */
enum class VoiceRole { PRIMARY, SECONDARY }

data class Speaking(val key: String, val range: IntRange? = null)

/**
 * Single entry point for every German text in the app: speak(text).
 * Chooses the learner's voice (installed Piper voice or the phone's TTS), falls back automatically,
 * and publishes what is being spoken so the UI can highlight it.
 */
class SpeechController(
    context: Context,
    private val scope: CoroutineScope,
    private val installer: VoiceInstaller,
    private val piper: PiperEngine,
) {
    private val appContext = context.applicationContext
    private val _speaking = MutableStateFlow<Speaking?>(null)
    val speaking: StateFlow<Speaking?> = _speaking

    private var settings = UserSettings()
    private var current: Job? = null
    private var player: MediaPlayer? = null

    // ---------- system TTS ----------
    private val systemReady = CompletableDeferred<Boolean>()
    private val tts: TextToSpeech = TextToSpeech(appContext) { status ->
        systemReady.complete(status == TextToSpeech.SUCCESS)
    }
    private val _systemVoices = MutableStateFlow<List<Voice>>(emptyList())
    /** German voices of the phone's TTS engine (names are engine-specific, gender is not exposed by Android). */
    val systemVoices: StateFlow<List<Voice>> = _systemVoices

    init {
        scope.launch {
            if (systemReady.await()) {
                tts.language = Locale.GERMANY
                _systemVoices.value = runCatching {
                    tts.voices.orEmpty().filter { it.locale.language == "de" && !it.isNetworkConnectionRequired }
                        .sortedBy { it.name }
                }.getOrDefault(emptyList())
            }
        }
    }

    fun systemGermanAvailable(): Boolean =
        tts.isLanguageAvailable(Locale.GERMANY) >= TextToSpeech.LANG_AVAILABLE

    fun updateSettings(s: UserSettings) { settings = s }

    /** Tap on any German text. Tapping the text that is playing stops it. */
    fun toggle(text: String, key: String = text, role: VoiceRole = VoiceRole.PRIMARY, slow: Boolean = false) {
        if (_speaking.value?.key == key) { stop(); return }
        speak(text, key, role, slow)
    }

    fun speak(text: String, key: String = text, role: VoiceRole = VoiceRole.PRIMARY, slow: Boolean = false): Job {
        stop()
        val job = scope.launch { speakAndWait(text, key, role, slow) }
        current = job
        return job
    }

    /**
     * Speaks several lines one after another (dialogues), alternating voices by speaker.
     * rate: fixed speed (exam listening at natural speed), else the user's setting;
     * pauses: silence in ms before line i (exam: pause between texts, as on the real recording)
     */
    fun speakSequence(
        lines: List<Pair<String, VoiceRole>>, key: String, rate: Float? = null, pauses: Map<Int, Long> = emptyMap(),
        onDone: () -> Unit = {},
    ) {
        stop()
        current = scope.launch {
            for ((i, l) in lines.withIndex()) {
                pauses[i]?.let { delay(it) }
                speakAndWait(l.first, "$key#$i", l.second, false, rate = rate)
            }
            onDone()
        }
    }

    /**
     * A spoken sequence with pauses (shadowing, hands-free drills): runs as the current speech,
     * so stop(), navigation or tapping another German text cancels it. onDone runs only if it finished.
     */
    fun script(block: suspend () -> Unit, onDone: () -> Unit = {}): Job {
        stop()
        val job = scope.launch { block(); onDone() }
        current = job
        return job
    }

    /** The voice for a speaker: the installed voice of that gender if the two chosen voices differ, else alternate. */
    fun roleFor(gender: Char?, index: Int): VoiceRole {
        fun g(id: String) = VoiceCatalog.byId(id)?.takeIf { installer.isInstalled(it.id) }?.gender?.let { if (it == Gender.MALE) 'm' else 'f' }
        val g1 = g(settings.voiceDefault); val g2 = g(settings.voiceSecond)
        if (gender != null && g1 != g2) {
            if (g1 == gender) return VoiceRole.PRIMARY
            if (g2 == gender) return VoiceRole.SECONDARY
        }
        return if (index % 2 == 0) VoiceRole.PRIMARY else VoiceRole.SECONDARY
    }

    /** Sample of one specific voice (voices screen), independent of the chosen voices. */
    fun speakWithVoice(text: String, voiceId: String) {
        stop()
        current = scope.launch { speakAndWait(text, "sample-$voiceId", VoiceRole.PRIMARY, false, voiceId) }
    }

    suspend fun speakAndWait(
        text: String, key: String = text, role: VoiceRole = VoiceRole.PRIMARY, slow: Boolean = false,
        forceVoice: String? = null, rate: Float? = null,
    ) {
        val clean = cleanForSpeech(text)
        if (clean.isBlank()) return
        val rate = rate ?: (settings.speechRate * if (slow) 0.7f else 1f)
        val voiceId = forceVoice ?: if (role == VoiceRole.PRIMARY) settings.voiceDefault else settings.voiceSecond
        _speaking.value = Speaking(key)
        try {
            val piperVoice = VoiceCatalog.byId(voiceId)?.takeIf { installer.isInstalled(it.id) }
            if (piperVoice != null) {
                val ok = runCatching { playFile(piper.synthesize(piperVoice, clean, rate)) }.isSuccess
                if (ok) return
            }
            speakSystem(clean, key, rate, voiceId.removePrefix("system:").takeIf { voiceId.startsWith("system:") })
        } finally {
            if (_speaking.value?.key == key) _speaking.value = null
        }
    }

    fun stop() {
        current?.cancel(); current = null
        player?.runCatching { stop(); release() }; player = null
        tts.stop()
        _speaking.value = null
    }

    private suspend fun playFile(file: File) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val mp = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                setDataSource(file.absolutePath)
                setOnCompletionListener { if (cont.isActive) cont.resume(Unit); it.release(); if (player === it) player = null }
                setOnErrorListener { mp, _, _ -> if (cont.isActive) cont.resume(Unit); mp.release(); true }
                prepare()
                start()
            }
            player = mp
            cont.invokeOnCancellation { runCatching { mp.stop(); mp.release() } }
        }
    }

    private suspend fun speakSystem(text: String, key: String, rate: Float, voiceName: String?) {
        if (!systemReady.await()) return
        withContext(Dispatchers.Main) {
            voiceName?.let { n -> _systemVoices.value.firstOrNull { it.name == n }?.let { tts.voice = it } }
                ?: run { tts.language = Locale.GERMANY }
            tts.setSpeechRate(rate)
            suspendCancellableCoroutine { cont ->
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { if (id == key && cont.isActive) cont.resume(Unit) }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) { if (cont.isActive) cont.resume(Unit) }
                    override fun onStop(id: String?, interrupted: Boolean) { if (cont.isActive) cont.resume(Unit) }
                    override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) {
                        if (id == key) _speaking.value = Speaking(key, start until end)
                    }
                })
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, key)
                cont.invokeOnCancellation { tts.stop() }
            }
        }
    }

    fun shutdown() { stop(); tts.shutdown(); piper.release() }

    companion object {
        /** Removes markup and IPA that the content uses for display: "ich [ɪç]" -> "ich", „Zeit“ -> Zeit. */
        fun cleanForSpeech(s: String): String = s
            .replace(Regex("\\[[^\\]]*]"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("`", "")
            .replace("___", " … ")
            .replace(Regex("[„“”«»]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
