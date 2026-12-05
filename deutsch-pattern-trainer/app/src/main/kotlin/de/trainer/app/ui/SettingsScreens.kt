package de.trainer.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.container
import de.trainer.app.data.UserSettings
import de.trainer.app.speech.Gender
import de.trainer.app.speech.InstallState
import de.trainer.app.speech.VoiceCatalog
import de.trainer.app.speech.VoiceInfo
import de.trainer.app.speech.VoiceRole
import kotlinx.coroutines.launch

private const val SAMPLE = "Guten Tag! Ich heiße Anna und ich lerne jeden Tag Deutsch."

/** Install / remove the offline German voices (male and female) and choose voice 1 and voice 2. */
@Composable
fun VoicesScreen() {
    val c = LocalContext.current.container
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val states by c.installer.states.collectAsState()
    val s by c.settings.settings.collectAsState(initial = UserSettings())
    val systemVoices by c.speech.systemVoices.collectAsState()
    fun setVoice(first: Boolean, id: String) = scope.launch { c.settings.update { if (first) it.copy(voiceDefault = id) else it.copy(voiceSecond = id) } }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard {
            Text("صدای ۱ = راوی و نفر اول گفت‌وگو؛ صدای ۲ = نفر دوم گفت‌وگو. پیشنهاد: یک مرد و یک زن.", style = MaterialTheme.typography.bodyMedium)
            Text("صداها از Hugging Face دانلود و کاملاً آفلاین روی گوشی اجرا می‌شوند (Piper / sherpa-onnx).", style = MaterialTheme.typography.bodySmall)
        }
        for (g in Gender.entries) {
            Text("${g.emoji} صداهای ${g.fa}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            VoiceCatalog.voices.filter { it.gender == g }.forEach { v -> VoiceRow(v, states[v.id], s, ::setVoice) }
        }
        SectionCard("صدای آلمانی خود گوشی (Android TTS)") {
            VoiceChoice("system", "پیش‌فرض گوشی", s, ::setVoice)
            systemVoices.forEach { v -> VoiceChoice("system:${v.name}", v.name, s, ::setVoice) }
            if (!c.speech.systemGermanAvailable()) Text("موتور گوشی آلمانی ندارد؛ از تنظیمات زبان آلمانی را دانلود کنید.", color = Warn)
            OutlinedButton(onClick = {
                runCatching { context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("تنظیمات تبدیل متن به گفتار گوشی") }
        }
    }
}

@Composable
private fun VoiceRow(v: VoiceInfo, state: InstallState?, s: UserSettings, setVoice: (Boolean, String) -> Unit) {
    val c = LocalContext.current.container
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${v.name}  ·  ${v.quality}  ·  ${v.sizeMb} MB", style = MaterialTheme.typography.titleSmall)
        }
        if (v.noteFa.isNotBlank()) Text(v.noteFa, style = MaterialTheme.typography.bodySmall)
        when (state) {
            is InstallState.Downloading -> {
                LinearProgressIndicator(progress = { state.progress }, Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${state.mb} / ${state.totalMb} MB")
                    TextButton(onClick = { c.installer.cancel(v) }) { Text("لغو") }
                }
            }
            InstallState.Installed -> {
                VoiceChoice(v.id, "استفاده", s, setVoice)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { c.speech.speakWithVoice(SAMPLE, v.id) }) { Text("▶ نمونه") }
                    TextButton(onClick = { c.installer.remove(v) }) { Text("حذف") }
                }
            }
            is InstallState.Failed -> {
                Text(state.messageFa, color = Bad)
                Button(onClick = { c.installer.install(v) }) { Text("تلاش دوباره") }
            }
            else -> Button(onClick = { c.installer.install(v) }) { Text("نصب (${v.sizeMb} MB)") }
        }
    }
}

@Composable
private fun VoiceChoice(id: String, label: String, s: UserSettings, setVoice: (Boolean, String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Text("صدای ۱"); RadioButton(selected = s.voiceDefault == id, onClick = { setVoice(true, id) })
        Text("صدای ۲"); RadioButton(selected = s.voiceSecond == id, onClick = { setVoice(false, id) })
    }
}

@Composable
fun SettingsScreen(course: Course) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val s by c.settings.settings.collectAsState(initial = UserSettings())
    fun upd(f: (UserSettings) -> UserSettings) = scope.launch { c.settings.update(f) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard("صدا") {
            Text("سرعت گفتار: ${"%.2f".format(s.speechRate)}×")
            Slider(s.speechRate, { v -> upd { it.copy(speechRate = v) } }, valueRange = 0.6f..1.3f, steps = 6)
            OutlinedButton(onClick = { c.speech.speak(SAMPLE, "rate", VoiceRole.PRIMARY) }) { Text("▶ آزمایش") }
            Toggle("پخش خودکار پاسخ درست بعد از هر تمرین", s.autoPlayAnswer) { v -> upd { it.copy(autoPlayAnswer = v) } }
        }
        SectionCard("تمرین") {
            Toggle("بررسی دستوری آنلاین نوشته‌ها (LanguageTool، رایگان، بدون کلید)", s.grammarCheckOnline) { v -> upd { it.copy(grammarCheckOnline = v) } }
            Toggle("باز کردن همهٔ درس‌ها (بدون قفل)", s.unlockAll) { v -> upd { it.copy(unlockAll = v) } }
        }
        SectionCard("هوش مصنوعی (پارتنر گفت‌وگو / ممتحن — برای ترم‌های بالاتر)") {
            Text("بدون آن همه‌چیز کار می‌کند. با فعال‌کردن Claude، در مرحلهٔ گفت‌وگوی هر درس یک پارتنر آزاد اضافه می‌شود که فقط با الگوها و واژه‌های خوانده‌شده حرف می‌زند و غلط‌ها را تصحیح می‌کند.",
                style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("هیچ"); RadioButton(s.llmProvider == "none", { upd { it.copy(llmProvider = "none") } })
                Text("Claude"); RadioButton(s.llmProvider == "claude", { upd { it.copy(llmProvider = "claude") } })
            }
            if (s.llmProvider == "claude") {
                var key by remember { mutableStateOf(s.llmApiKey) }
                OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("کلید API (فقط روی همین گوشی ذخیره می‌شود)") },
                    visualTransformation = PasswordVisualTransformation())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { upd { it.copy(llmApiKey = key.trim()) } }) { Text("ذخیره") }
                    var test by remember { mutableStateOf<String?>(null) }
                    OutlinedButton(onClick = {
                        scope.launch {
                            test = "…"
                            test = c.ai.llm?.complete("Answer in one short German sentence.", listOf(de.trainer.core.ai.ChatMessage(de.trainer.core.ai.ChatMessage.Role.USER, "Hallo!")))
                                ?: "✘ پاسخی نیامد (کلید یا اینترنت)"
                        }
                    }) { Text("آزمایش") }
                    test?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                Text("مدل: ${de.trainer.app.ai.ClaudeProvider.MODEL} · هزینه بر اساس مصرف از حساب API شما کسر می‌شود.", style = MaterialTheme.typography.labelSmall)
            }
        }
        SectionCard("محتوا") {
            val info = course.index.course.content
            Text("نسخهٔ محتوا: ${info.contentVersion.ifBlank { info.version }}  ·  بازبینی معلم بومی: ${if (info.humanReviewStatus.startsWith("NOT")) "هنوز نه" else "انجام شده"}")
            Text("${course.index.course.lessons.count { it.isWritten }} درس نوشته‌شده · ${course.index.course.vocabulary.size} واژه")
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f)); Switch(value, onChange)
    }
}
