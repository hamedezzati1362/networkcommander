package de.trainer.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import de.trainer.app.Course
import de.trainer.app.container
import de.trainer.app.speech.VoiceRole
import de.trainer.core.ai.ChatMessage
import de.trainer.core.ai.RolePrompts
import de.trainer.core.content.Lesson
import kotlinx.coroutines.launch

/**
 * Free conversation with the AI partner, limited to the patterns and words learned so far.
 * Shown only when an LLM provider is configured (Settings → AI). Replies are spoken with voice 2.
 */
@Composable
fun PartnerChat(course: Course, lesson: Lesson) {
    val c = LocalContext.current.container
    if (!c.ai.canConverse) return
    val scope = rememberCoroutineScope()
    val system = remember(lesson.id) { RolePrompts(course.index).partner(lesson, lesson.dialogues.firstOrNull()?.sceneFa ?: lesson.title.fa) }
    val history = remember(lesson.id) { mutableStateListOf<ChatMessage>() }
    var input by remember(lesson.id) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun send(text: String) {
        if (text.isBlank() || busy) return
        history += ChatMessage(ChatMessage.Role.USER, text.trim()); input = ""; busy = true
        scope.launch {
            val reply = c.ai.llm?.complete(system, history.toList()) ?: "(پاسخی نیامد — اینترنت یا کلید API را بررسی کنید)"
            history += ChatMessage(ChatMessage.Role.ASSISTANT, reply); busy = false
            c.speech.speak(reply.substringBefore("[FEHLER]").replace("[KORREKTUR]", ""), "chat-${history.size}", VoiceRole.SECONDARY)
        }
    }
    SectionCard("🤖 گفت‌وگوی آزاد با پارتنر (هوش مصنوعی)") {
        if (history.isEmpty()) Button(onClick = { send("Hallo!") }) { Text("شروع گفت‌وگو") }
        history.forEachIndexed { i, m ->
            if (m.role == ChatMessage.Role.USER) Text("شما: ${m.text}", style = MaterialTheme.typography.bodyMedium)
            else {
                val main = m.text.substringBefore("[FEHLER]")
                val korr = main.substringAfter("[KORREKTUR]", "").lineSequence().firstOrNull()?.trim().orEmpty()
                if (korr.isNotBlank()) Row { Text("✎ ", color = Warn); GermanText(korr, key = "chat-k-$i", showIcon = false) }
                GermanText(main.replace("[KORREKTUR]", "").replace(korr, "").trim(), key = "chat-$i", role = VoiceRole.SECONDARY)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr))
            MicButton(enabled = !busy, onHeard = { input = spokenText(it.first()) }, onError = {})
        }
        if (busy) CircularProgressIndicator() else Button(onClick = { send(input) }, enabled = input.isNotBlank()) { Text("ارسال") }
    }
}
