package de.trainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.trainer.app.container
import de.trainer.app.speech.VoiceRole
import de.trainer.core.speak.SpeakLesson
import kotlinx.coroutines.delay

/* ----------------------------------------------------------------------------------------------------------
 * Stage 1: new words. Hear the word and a sentence from the lesson that uses it, repeat aloud.
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun WordsStage(lesson: SpeakLesson, onDone: () -> Unit) {
    val speech = LocalContext.current.container.speech
    var i by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
    var auto by rememberSaveable(lesson.id) { mutableStateOf(false) }
    val w = lesson.words[i]
    val ex = remember(w) { lesson.exampleFor(w) }
    val last = i == lesson.words.lastIndex
    LaunchedEffect(i, auto) {
        speech.speakAndWait(w.de, key = "w-${w.id}")
        delay(500)
        ex?.let { speech.speakAndWait(it.first, key = "wx-${w.id}") }
        if (auto) { delay(2_500); if (!last) i++ }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("واژهٔ ${(i + 1).fa()} از ${lesson.words.size.fa()}", style = MaterialTheme.typography.labelLarge, color = Brand)
        LinearProgressIndicator(progress = { (i + 1f) / lesson.words.size }, Modifier.fillMaxWidth())
        FaText("بشنو و بلند تکرار کن؛ بعد جملهٔ مثال را هم تکرار کن.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionCard {
            GermanText(w.de, key = "w-${w.id}", style = MaterialTheme.typography.headlineMedium)
            FaText(w.fa, style = MaterialTheme.typography.titleMedium)
            ex?.let { (de, fa) ->
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text("در جمله:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                GermanText(de, key = "wx-${w.id}", style = MaterialTheme.typography.titleMedium)
                fa?.let { FaText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (i > 0) i-- }, enabled = i > 0) { Text("قبلی") }
            Button(onClick = { if (last) onDone() else i++ }, Modifier.weight(1f).height(50.dp)) {
                Text(if (last) "✓  واژه‌ها تمام شد" else "بعدی")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("پخش خودکار همهٔ واژه‌ها", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(checked = auto, onCheckedChange = { auto = it })
        }
    }
}

/* ----------------------------------------------------------------------------------------------------------
 * Stage 2: the story. 1) listen without text  2) listen with text  3) yes/no questions by ear.
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun StoryStage(lesson: SpeakLesson, onDone: (String) -> Unit) {
    val speech = LocalContext.current.container.speech
    val story = lesson.story
    var phase by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
    val speaking by speech.speaking.collectAsState()
    val keyBase = "${lesson.id}.story#"
    val playingLine = speaking?.key?.takeIf { it.startsWith(keyBase) }?.removePrefix(keyBase)?.toIntOrNull()
    fun role(speaker: String) = speech.roleFor(story.cast[speaker], story.speakers.indexOf(speaker))
    fun playAll() = speech.script({
        story.lines.forEachIndexed { i, l -> speech.speakAndWait(l.de, "$keyBase$i", role(l.speaker)); delay(400) }
    })

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StepDots(listOf("فقط گوش بده", "با متن", "سؤال‌ها"), phase)
        when (phase) {
            0 -> {
                SectionCard {
                    FaText(story.titleFa, style = MaterialTheme.typography.titleMedium)
                    GermanText(story.titleDe, key = "story-title-${lesson.id}", style = MaterialTheme.typography.bodyLarge)
                    FaText("متن را نبین. یک یا دو بار فقط گوش بده و سعی کن بفهمی چه کسی چه می‌گوید.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        story.speakers.forEach { s -> Speaker(s, if (role(s) == VoiceRole.PRIMARY) Brand else Ok) }
                    }
                }
                val playing = playingLine != null
                Button(onClick = { if (playing) speech.stop() else playAll() }, Modifier.fillMaxWidth().height(56.dp)) {
                    Text(if (playing) "■  توقف" else "▶  پخش داستان", style = MaterialTheme.typography.titleMedium)
                }
                if (playingLine != null) {
                    Text("جملهٔ ${(playingLine + 1).fa()} از ${story.lines.size.fa()} — ${story.lines[playingLine].speaker}",
                        style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { (playingLine + 1f) / story.lines.size }, Modifier.fillMaxWidth())
                }
                OutlinedButton(onClick = { speech.stop(); phase = 1 }, Modifier.fillMaxWidth()) { Text("مرحلهٔ بعد: با متن گوش بده") }
            }
            1 -> {
                var fa by rememberSaveable { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ترجمهٔ فارسی", modifier = Modifier.weight(1f))
                    Switch(checked = fa, onCheckedChange = { fa = it })
                }
                Button(onClick = { if (playingLine != null) speech.stop() else playAll() }, Modifier.fillMaxWidth()) {
                    Text(if (playingLine != null) "■  توقف" else "▶  پخش همه با متن")
                }
                story.lines.forEachIndexed { i, l ->
                    val primary = role(l.speaker) == VoiceRole.PRIMARY
                    Bubble(l.speaker, l.de, if (fa) l.fa else null, "$keyBase$i", role(l.speaker), right = !primary, active = playingLine == i)
                }
                Button(onClick = { speech.stop(); phase = 2 }, Modifier.fillMaxWidth().height(50.dp)) { Text("مرحلهٔ بعد: سؤال‌ها") }
            }
            else -> StoryQuestions(lesson, onDone)
        }
    }
}

@Composable
private fun StoryQuestions(lesson: SpeakLesson, onDone: (String) -> Unit) {
    val speech = LocalContext.current.container.speech
    val qs = lesson.story.questions
    var qi by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
    var right by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
    var answer by remember(qi) { mutableStateOf<Boolean?>(null) }
    var showText by remember(qi) { mutableStateOf(false) }
    val q = qs[qi]
    LaunchedEffect(qi) { speech.speakAndWait(q.de, key = "q-${q.id}") }
    Text("سؤال ${(qi + 1).fa()} از ${qs.size.fa()}", style = MaterialTheme.typography.labelLarge, color = Brand)
    LinearProgressIndicator(progress = { (qi + 1f) / qs.size }, Modifier.fillMaxWidth())
    FaText("سؤال را بشنو و جواب بده: بله یا نه؟", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SectionCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { speech.speak(q.de, "q-${q.id}") }) { Text("🔊 دوباره") }
            if (!showText && answer == null) OutlinedButton(onClick = { showText = true }) { Text("👁 متن سؤال") }
        }
        if (showText || answer != null) {
            GermanText(q.de, key = "q-${q.id}", style = MaterialTheme.typography.titleLarge)
            FaText(q.fa, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val a = answer
    if (a == null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(true to "Ja", false to "Nein").forEach { (yes, label) ->
                Button(onClick = {
                    answer = yes
                    if (yes == q.yes) right++
                    speech.speak(q.answer, "qa-${q.id}")
                }, Modifier.weight(1f).height(60.dp)) { Text(label, style = MaterialTheme.typography.titleLarge) }
            }
        }
    } else {
        val ok = a == q.yes
        Column(Modifier.fillMaxWidth().background(if (ok) OkBg else BadBg, RoundedCornerShape(12.dp)).padding(12.dp)) {
            Text(if (ok) "✓ درست" else "✗ نه — جواب درست:", color = if (ok) Ok else Bad, style = MaterialTheme.typography.titleMedium)
            GermanText(q.answer, key = "qa-${q.id}", style = MaterialTheme.typography.titleMedium)
        }
        FaText("جملهٔ جواب را بلند تکرار کن.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val last = qi == qs.lastIndex
        Button(onClick = { if (last) onDone("${right.fa()} از ${qs.size.fa()} سؤال درست") else qi++ }, Modifier.fillMaxWidth().height(50.dp)) {
            Text(if (last) "✓  داستان تمام شد" else "سؤال بعد")
        }
    }
}

/* ----------------------------------------------------------------------------------------------------------
 * Stage 3: shadowing with backward build-up. The speaker says a chunk, the learner repeats it in the pause.
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun ShadowStage(lesson: SpeakLesson, onDone: () -> Unit) {
    val speech = LocalContext.current.container.speech
    var i by rememberSaveable(lesson.id) { mutableIntStateOf(0) }
    val s = lesson.shadow[i]
    val steps = s.buildUp
    // the whole sentence is said twice at the end
    val plays = remember(s) { steps.indices.toList() + steps.lastIndex }
    var step by remember(i) { mutableIntStateOf(-1) }
    var yourTurn by remember(i) { mutableStateOf(false) }
    var running by remember(i) { mutableStateOf(false) }
    fun run() = speech.script({
        running = true
        try {
            plays.forEach { k ->
                val t = steps[k]
                step = k; yourTurn = false
                speech.speakAndWait(t, "sh-${s.id}-$k")
                yourTurn = true
                delay(repeatPauseMs(t))
            }
        } finally { running = false; yourTurn = false }
    })
    LaunchedEffect(i) { run() }
    val last = i == lesson.shadow.lastIndex
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("جملهٔ ${(i + 1).fa()} از ${lesson.shadow.size.fa()}", style = MaterialTheme.typography.labelLarge, color = Brand)
        LinearProgressIndicator(progress = { (i + 1f) / lesson.shadow.size }, Modifier.fillMaxWidth())
        FaText("گوش بده؛ وقتی «حالا تو» روشن شد، همان تکه را بلند و با همان آهنگ تکرار کن. جمله از آخر ساخته می‌شود.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionCard {
            steps.forEachIndexed { k, t ->
                val color = when { k == step -> Color.Unspecified; k < step -> MaterialTheme.colorScheme.outline; else -> MaterialTheme.colorScheme.outlineVariant }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GermanText(t, key = "sh-${s.id}-$k", showIcon = false,
                        style = (if (k == steps.lastIndex) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium).copy(color = color))
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            FaText(s.fa, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth().background(if (yourTurn) OkBg else InfoBg, RoundedCornerShape(12.dp)).padding(14.dp),
            contentAlignment = Alignment.Center) {
            Text(when { yourTurn -> "🗣  حالا تو بگو"; running -> "👂  گوش بده"; else -> "برای تکرار، «دوباره» را بزن" },
                style = MaterialTheme.typography.titleMedium, color = if (yourTurn) Ok else Brand)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { run() }) { Text("🔁 دوباره") }
            Button(onClick = { speech.stop(); if (last) onDone() else i++ }, Modifier.weight(1f).height(50.dp)) {
                Text(if (last) "✓  تکرارها تمام شد" else "جملهٔ بعد")
            }
        }
    }
}

/* ---------------------------------------------------------------------------------------------------------- */

@Composable
fun StepDots(labels: List<String>, current: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { k, l ->
            val done = k < current
            val now = k == current
            Text("${(k + 1).fa()}. $l", style = MaterialTheme.typography.labelMedium,
                color = if (now) Color.White else if (done) Ok else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).background(if (now) Brand else if (done) OkBg else InfoBg, RoundedCornerShape(20.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp))
        }
    }
}

@Composable
private fun Speaker(name: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
            Text(name.substringAfterLast(' ').take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        Text(" $name", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Bubble(speaker: String, de: String, fa: String?, key: String, role: VoiceRole, right: Boolean, active: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = if (right) Arrangement.End else Arrangement.Start) {
        Column(Modifier.widthIn(max = 300.dp)
            .background(if (active) Playing else if (right) OkBg else InfoBg, RoundedCornerShape(14.dp)).padding(10.dp)) {
            Text(speaker, style = MaterialTheme.typography.labelMedium, color = if (right) Ok else Brand)
            GermanText(de, key = key, role = role, showIcon = false)
            fa?.let { FaText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** the optional "why?" explanations: a Persian sentence, then each German example on its own line */
@Composable
fun WhyCard(lesson: SpeakLesson, startOpen: Boolean = false) {
    var open by rememberSaveable(lesson.id) { mutableStateOf(startOpen) }
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("💡 چرا این‌طور است؟", style = MaterialTheme.typography.titleMedium, color = Brand, modifier = Modifier.weight(1f))
            TextButton(onClick = { open = !open }) { Text(if (open) "بستن" else "باز کن") }
        }
        if (!open) FaText("اختیاری؛ بهتر است بعد از تمرین الگوها بخوانی، نه قبل از آن.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        else lesson.why.forEachIndexed { k, w ->
            if (k > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
            FaText(w.fa, style = MaterialTheme.typography.bodyMedium)
            w.examples.forEach { GermanText(it, key = "why-${it.hashCode()}", style = MaterialTheme.typography.bodyLarge) }
        }
    }
}
