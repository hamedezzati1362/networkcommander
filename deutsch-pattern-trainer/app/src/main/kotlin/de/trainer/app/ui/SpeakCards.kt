package de.trainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import de.trainer.app.container
import de.trainer.core.speak.ItemKind
import de.trainer.core.speak.SpeakItem
import de.trainer.core.srs.Rating
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The learner's own judgement after hearing the answer. */
enum class Rate(val label: String, val color: Color, val bg: Color, val rating: Rating) {
    AGAIN("✘  نشد", Bad, BadBg, Rating.AGAIN),
    HARD("〰  با مکث", Warn, WarnBg, Rating.HARD),
    GOOD("✔  روان", Ok, OkBg, Rating.GOOD),
}

/** how long the learner has to say the answer before it is spoken */
fun thinkMs(item: SpeakItem): Long = when (item.kind) {
    ItemKind.DRILL -> 5_000
    ItemKind.WORD -> 5_000
    ItemKind.QUESTION, ItemKind.TRANSLATE -> 8_000
}

/** silence after a model sentence, long enough to say it again (hands-free, shadowing) */
fun repeatPauseMs(s: String): Long = 900L + 75L * s.length

/** what a session ends with, for the summary line */
fun rateSummary(counts: Map<Rate, Int>): String =
    listOf(Rate.GOOD, Rate.HARD, Rate.AGAIN).filter { (counts[it] ?: 0) > 0 }
        .joinToString("   ·   ") { "${it.label.substringBefore(' ')} ${(counts[it] ?: 0).fa()} ${it.label.substringAfter("  ")}" }

private fun norm(s: String) = s.lowercase().replace("ß", "ss").replace(Regex("[^a-zäöü0-9 ]"), " ")
    .split(' ').filter { it.isNotBlank() }.joinToString(" ")

/**
 * cue -> think (timer) -> answer is spoken -> the learner rates himself.
 * Nothing is typed: the learner speaks aloud; the microphone is optional.
 * A card rated "✘" comes back three cards later (at most twice).
 * Hands-free: the answer is spoken twice with a pause to repeat, and the next card comes by itself.
 */
@Composable
fun CardSession(
    sessionKey: String,
    items: List<SpeakItem>,
    instructionFa: String,
    example: SpeakItem? = null,
    instructionOf: (SpeakItem) -> String? = { null },
    onRated: suspend (SpeakItem, Rate) -> Unit,
    onFinished: (Map<Rate, Int>) -> Unit,
) {
    val c = LocalContext.current.container
    val speech = c.speech
    val scope = rememberCoroutineScope()
    val byId = remember(items) { items.associateBy { it.id } }
    var started by rememberSaveable(sessionKey) { mutableStateOf(false) }
    var handsFree by rememberSaveable(sessionKey) { mutableStateOf(false) }
    var queue by rememberSaveable(sessionKey) { mutableStateOf(ArrayList(items.map { it.id })) }
    var pos by rememberSaveable(sessionKey) { mutableIntStateOf(0) }
    var rated by rememberSaveable(sessionKey) { mutableStateOf(ArrayList<String>()) }
    var counts by rememberSaveable(sessionKey) { mutableStateOf(HashMap<String, Int>()) }

    fun finish() = onFinished(counts.mapKeys { Rate.valueOf(it.key) })

    if (!started) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
            SectionCard("روش کار") {
                FaText(instructionFa)
                FaText("۱. نشانه را می‌بینی یا می‌شنوی.   ۲. پیش از تمام شدن نوار، جمله را بلند بگو.   ۳. پاسخ درست پخش می‌شود؛ صادقانه بگو چطور بود.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            example?.let { e ->
                SectionCard("نمونه") {
                    CueBlock(e, showFa = true)
                    Text("↓", style = MaterialTheme.typography.titleLarge, color = Brand, modifier = Modifier.align(Alignment.CenterHorizontally))
                    AnswerBlock(e, heard = null)
                }
            }
            HandsFreeRow(handsFree) { handsFree = it }
            Button(onClick = { started = true }, Modifier.fillMaxWidth().height(52.dp)) {
                Text("▶  شروع  (${items.size.fa()} کارت)")
            }
        }
        return
    }
    if (pos >= queue.size) { LaunchedEffect(Unit) { finish() }; return }
    val item = byId[queue[pos]] ?: run { pos++; return }

    var revealed by remember(pos) { mutableStateOf(false) }
    var paused by remember(pos) { mutableStateOf(false) }
    var progress by remember(pos) { mutableFloatStateOf(0f) }
    var heard by remember(pos) { mutableStateOf<String?>(null) }
    var micError by remember(pos) { mutableStateOf<String?>(null) }
    var showFa by remember(pos) { mutableStateOf(false) }

    val cardPos = pos
    fun next(rate: Rate?) {
        if (pos != cardPos) return  // a second quick tap must not rate the next, unseen card
        if (rate != null) {
            if (item.id !in rated) {
                rated = ArrayList(rated + item.id)
                scope.launch { onRated(item, rate) }
            }
            counts = HashMap(counts).apply { put(rate.name, (get(rate.name) ?: 0) + 1) }
            if (rate == Rate.AGAIN && queue.count { it == item.id } < 3)
                queue = ArrayList(queue).apply { add(minOf(pos + 4, size), item.id) }
        }
        speech.stop()
        pos++
    }

    LaunchedEffect(pos, handsFree) {
        if (item.cueIsGerman && !revealed) speech.speakAndWait(item.cue, key = "cue-${item.id}")
        val total = thinkMs(item)
        var elapsed = 0L
        while (!revealed && elapsed < total) {
            delay(50)
            if (!paused) { elapsed += 50; progress = elapsed.toFloat() / total }
        }
        revealed = true
        speech.stop()
        speech.speakAndWait(item.answer, key = "ans-${item.id}")
        if (handsFree) {
            delay(repeatPauseMs(item.answer))
            speech.speakAndWait(item.answer, key = "ans-${item.id}")
            delay(repeatPauseMs(item.answer))
            next(null)
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("کارت ${(pos + 1).fa()} از ${queue.size.fa()}", style = MaterialTheme.typography.labelLarge, color = Brand,
                modifier = Modifier.weight(1f))
            Text("🎧 بدون دست", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.padding(start = 6.dp))
            Switch(checked = handsFree, onCheckedChange = { handsFree = it })
        }
        LinearProgressIndicator(progress = { pos.toFloat() / queue.size }, Modifier.fillMaxWidth())
        (instructionOf(item) ?: instructionFa).let {
            FaText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard {
            if (item.personal) FaText("💬 جواب خودت را بگو؛ پاسخ پایین فقط یک نمونه است.", style = MaterialTheme.typography.labelMedium, color = Warn)
            CueBlock(item, showFa = showFa)
            if (item.cueFa != null && !showFa) TextButton(onClick = { showFa = true }) { Text("ترجمهٔ سؤال") }
        }
        if (!revealed) {
            LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth().height(8.dp), color = Ok)
            Text(if (paused) "🎙 در حال شنیدن…" else "🗣 بلند بگو…", style = MaterialTheme.typography.titleMedium, color = Ok)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { revealed = true; speech.stop() }) { Text("👁  پاسخ") }
                if (!handsFree) MicButton(
                    onStart = { paused = true },
                    onHeard = { alts -> heard = alts.first(); paused = false; revealed = true },
                    onError = { micError = it; paused = false },
                )
            }
            micError?.let { Text(it, color = Bad, style = MaterialTheme.typography.bodySmall) }
        } else {
            AnswerBlock(item, heard)
            if (handsFree) Text("کارت بعد خودکار می‌آید…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                Text("چطور گفتی؟", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Rate.entries.forEach { r ->
                        Button(onClick = { next(r) }, Modifier.weight(1f).height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = r.bg, contentColor = r.color)) {
                            Text(r.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HandsFreeRow(on: Boolean, set: (Boolean) -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🎧 حالت بدون دست", style = MaterialTheme.typography.titleSmall)
                Text("برای پیاده‌روی و رانندگی: پاسخ دو بار پخش می‌شود و کارت بعد خودکار می‌آید.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = on, onCheckedChange = set)
        }
    }
}

/** the cue: a German key word in a chip (not spoken), then the cue itself */
@Composable
fun CueBlock(item: SpeakItem, showFa: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item.hint?.let { HintChip(it) }
        if (item.cueIsGerman) GermanText(item.cue, key = "cue-${item.id}", style = MaterialTheme.typography.headlineSmall)
        else FaText(item.cue, style = MaterialTheme.typography.headlineSmall)
        if (showFa) item.cueFa?.let { FaText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
fun HintChip(text: String) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr), color = Brand,
            modifier = Modifier.background(InfoBg, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

/** the model answer (spoken), its Persian, other correct ways, and what the microphone heard */
@Composable
fun AnswerBlock(item: SpeakItem, heard: String?) {
    Column(Modifier.fillMaxWidth().background(OkBg, RoundedCornerShape(12.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GermanText(item.answer, key = "ans-${item.id}", style = MaterialTheme.typography.headlineSmall)
        item.answerFa?.takeIf { it != item.cue }?.let { FaText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (item.alternatives.isNotEmpty()) {
            Text("یا:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            item.alternatives.forEach { GermanText(it, key = "alt-${it.hashCode()}", style = MaterialTheme.typography.bodyLarge) }
        }
    }
    if (heard != null) {
        val same = item.accepted.any { norm(it) == norm(heard) }
        Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(if (same && !item.personal) "🎙 درست شنیده شد:" else "🎙 شنیده شد:", style = MaterialTheme.typography.labelLarge,
                color = if (same) Ok else Warn)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(heard, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr))
            }
        }
    }
}
