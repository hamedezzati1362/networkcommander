package de.trainer.app.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

sealed interface Heard {
    /** best first; the checker accepts the answer if any alternative matches */
    data class Text(val alternatives: List<String>) : Heard
    data class Error(val messageFa: String) : Heard
}

/** German speech recognition with the phone's recognizer (Google; offline if the German pack is installed). */
class SpeechInput(private val context: Context) {

    fun isAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    suspend fun listenOnce(): Heard = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            fun finish(h: Heard) { if (cont.isActive) cont.resume(h); sr.destroy() }
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle) {
                    val list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    finish(if (list.isEmpty()) Heard.Error("چیزی شنیده نشد") else Heard.Text(list))
                }
                override fun onError(error: Int) = finish(Heard.Error(errorFa(error)))
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "de-DE")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "de-DE")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
            sr.startListening(intent)
            cont.invokeOnCancellation { runCatching { sr.cancel(); sr.destroy() } }
        }
    }

    private fun errorFa(code: Int) = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "متوجه نشدم؛ دوباره و واضح‌تر بگویید"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "اینترنت لازم است (یا بستهٔ آفلاین آلمانی تشخیص گفتار را نصب کنید)"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "اجازهٔ میکروفون داده نشده"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "زبان آلمانی برای تشخیص گفتار نصب نیست"
        else -> "خطای تشخیص گفتار ($code)"
    }
}
