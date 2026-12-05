package de.trainer.app.speech

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

sealed interface InstallState {
    data object NotInstalled : InstallState
    data class Downloading(val progress: Float, val mb: Int, val totalMb: Int) : InstallState
    data object Installed : InstallState
    data class Failed(val messageFa: String) : InstallState
}

/**
 * Downloads, installs and removes voice packs inside the app (no system settings involved).
 * Layout: filesDir/voices/<id>/{model.onnx,tokens.txt,.ok} and filesDir/voices/espeak-ng-data (copied from assets once).
 * Downloads resume: an interrupted file continues from its .part with an HTTP Range request.
 */
class VoiceInstaller(private val context: Context, private val scope: CoroutineScope) {
    private val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).followRedirects(true).build()
    private val root = File(context.filesDir, "voices")
    private val jobs = mutableMapOf<String, Job>()

    private val _states = MutableStateFlow(VoiceCatalog.voices.associate { it.id to stateOnDisk(it) })
    val states: StateFlow<Map<String, InstallState>> = _states

    fun dir(v: VoiceInfo) = File(root, v.id)
    fun isInstalled(id: String) = _states.value[id] == InstallState.Installed
    val installedVoices get() = VoiceCatalog.voices.filter { isInstalled(it.id) }

    private fun stateOnDisk(v: VoiceInfo) = if (File(dir(v), ".ok").exists()) InstallState.Installed else InstallState.NotInstalled

    /** espeak-ng-data is bundled in the APK; sherpa-onnx needs it as real files. */
    suspend fun espeakDataDir(): File = withContext(Dispatchers.IO) {
        val target = File(root, "espeak-ng-data")
        val marker = File(target, ".ok")
        if (!marker.exists()) {
            copyAssetDir("espeak-ng-data", target)
            marker.writeText("1")
        }
        target
    }

    private fun copyAssetDir(assetPath: String, dest: File) {
        val children = context.assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            dest.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input -> dest.outputStream().use { input.copyTo(it) } }
        } else {
            dest.mkdirs()
            children.forEach { copyAssetDir("$assetPath/$it", File(dest, it)) }
        }
    }

    fun install(v: VoiceInfo) {
        if (jobs[v.id]?.isActive == true) return
        jobs[v.id] = scope.launch(Dispatchers.IO) {
            val d = dir(v).apply { mkdirs() }
            try {
                espeakDataDir()
                download(v, v.tokensFile, File(d, "tokens.txt"), report = false)
                download(v, v.modelFile, File(d, "model.onnx"), report = true)
                File(d, ".ok").writeText(v.modelFile)
                set(v.id, InstallState.Installed)
            } catch (e: Exception) {
                if (isActive) set(v.id, InstallState.Failed("دانلود ناموفق بود (${e.javaClass.simpleName}). اینترنت را بررسی و دوباره تلاش کنید؛ دانلود از همان‌جا ادامه می‌یابد."))
                else set(v.id, stateOnDisk(v))
            }
        }
    }

    fun cancel(v: VoiceInfo) { jobs[v.id]?.cancel(); set(v.id, stateOnDisk(v)) }

    fun remove(v: VoiceInfo) {
        cancel(v)
        dir(v).deleteRecursively()
        set(v.id, InstallState.NotInstalled)
    }

    private fun download(v: VoiceInfo, remote: String, target: File, report: Boolean) {
        if (target.exists()) return
        val part = File(target.path + ".part")
        val already = if (part.exists()) part.length() else 0L
        val req = Request.Builder().url(VoiceCatalog.fileUrl(v, remote)).apply {
            if (already > 0) header("Range", "bytes=$already-")
        }.build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            val append = resp.code == 206
            val body = resp.body ?: error("empty body")
            val total = (if (append) already else 0L) + body.contentLength().coerceAtLeast(0)
            var done = if (append) already else 0L
            java.io.FileOutputStream(part, append).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        if (!scope.isActive) throw java.util.concurrent.CancellationException()
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (report && done - lastReport > 512 * 1024) {
                            lastReport = done
                            set(v.id, InstallState.Downloading(if (total > 0) done.toFloat() / total else 0f, (done shr 20).toInt(), (total shr 20).toInt()))
                        }
                    }
                }
            }
        }
        if (!part.renameTo(target)) throw java.io.IOException("rename failed")
    }

    private fun set(id: String, s: InstallState) = _states.update { it + (id to s) }
}
