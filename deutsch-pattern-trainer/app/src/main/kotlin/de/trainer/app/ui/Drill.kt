package de.trainer.app.ui

import androidx.compose.foundation.clickable
import de.trainer.core.check.PronunciationCheck
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.container
import de.trainer.core.check.CheckResult
import de.trainer.core.check.Outcome
import de.trainer.core.practice.PracticeItem
import de.trainer.core.practice.PracticeMode
import kotlinx.coroutines.launch

/**
 * Runs a list of practice items.
 * Practice mode: a wrong item comes back 3 items later and again at the end until answered correctly
 * ("repeat until learned"); first-try accuracy is reported.
 * Test mode (mastery / exam): each item once, no hints after an error, score in percent (weighted).
 */
class DrillState(items: List<PracticeItem>, val testMode: Boolean) {
    val queue = mutableStateListOf<PracticeItem>().apply { addAll(items) }
    val total = items.size
    var position by mutableIntStateOf(0)
    val firstTry = mutableMapOf<String, Boolean>()
    var weightTotal = items.sumOf { it.item.weight.coerceAtLeast(1) }
    var weightOk = 0

    val current: PracticeItem? get() = queue.getOrNull(position)
    val finished get() = position >= queue.size
    val solvedCount get() = firstTry.size.coerceAtMost(total)
    val percent get() = if (testMode) (weightOk * 100 / weightTotal.coerceAtLeast(1)) else
        (firstTry.values.count { it } * 100 / firstTry.size.coerceAtLeast(1))

    fun answered(item: PracticeItem, correct: Boolean) {
        if (item.id !in firstTry) {
            firstTry[item.id] = correct
            if (correct) weightOk += item.item.weight.coerceAtLeast(1)
        }
        if (!correct && !testMode) {
            val at = (position + 4).coerceAtMost(queue.size)
            queue.add(at, item)
        }
    }

    fun next() { position++ }
}

@Composable
fun DrillSession(
    course: Course,
    items: List<PracticeItem>,
    testMode: Boolean = false,
    onFinished: (percent: Int) -> Unit,
) {
    val state = remember(items) { DrillState(items, testMode) }
    if (items.isEmpty()) { Text("تمرینی در این بخش نیست."); return }
    Column(Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { state.position.toFloat() / state.queue.size.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Text(
            if (testMode) "سؤال ${state.position + 1} از ${state.queue.size}"
            else "${state.position + 1} / ${state.queue.size}   ·   درست در بار اول: ${state.firstTry.values.count { it }}",
            style = MaterialTheme.typography.labelMedium,
        )
        val cur = state.current
        if (cur == null) {
            LaunchedEffect(Unit) { onFinished(state.percent) }
            SectionCard {
                Text(if (testMode) "نتیجه: ${state.percent}٪" else "تمام شد! درست در بار اول: ${state.percent}٪",
                    style = MaterialTheme.typography.titleLarge)
            }
        } else {
            PracticeCard(course, cur, testMode, key = "${state.position}-${cur.id}") { correct ->
                state.answered(cur, correct)
                state.next()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeCard(course: Course, p: PracticeItem, testMode: Boolean, key: String, onDone: (Boolean) -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val settings by c.settings.settings.collectAsState(initial = de.trainer.app.data.UserSettings())
    var answer by remember(key) { mutableStateOf("") }
    var result by remember(key) { mutableStateOf<CheckResult?>(null) }
    var micError by remember(key) { mutableStateOf<String?>(null) }
    var viaSpeech by remember(key) { mutableStateOf(false) }
    var heard by remember(key) { mutableStateOf<List<String>>(emptyList()) }
    val shownAt = remember(key) { System.currentTimeMillis() }

    fun submit(candidates: List<String>, speech: Boolean) {
        if (result != null || candidates.all { it.isBlank() }) return
        val r = course.checker.checkAny(p.item, candidates)
        val given = candidates.first()
        answer = given; viaSpeech = speech; result = r; heard = if (speech) candidates else emptyList()
        val fast = System.currentTimeMillis() - shownAt < 8_000
        scope.launch { c.progress.record(p, given, r, speech, fast) }
        if (settings.autoPlayAnswer && (!testMode || r.isCorrect)) c.speech.speak(p.expected, "ans-$key")
    }

    // listen-and-reproduce: play the target once automatically
    LaunchedEffect(key) {
        if (p.mode == PracticeMode.LISTEN_AND_REPRODUCE) c.speech.speak(p.expected, "target-$key")
    }

    SectionCard(title = kindTitle(p)) {
        when (p.mode) {
            PracticeMode.LISTEN_AND_REPRODUCE -> {
                Text("جمله را بشنوید، بعد بدون نگاه آن را بگویید یا بنویسید.", style = MaterialTheme.typography.bodyMedium)
                GermanText(p.promptDe, key = "prompt-$key", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { c.speech.speak(p.expected, "target-$key") }) { Text("🔊 شنیدن جملهٔ هدف") }
            }
            else -> if (p.promptDe.any { it in 'ا'..'ی' } && p.kind == "vocab" && p.mode != PracticeMode.CHOICE)
                Text(p.promptDe, style = MaterialTheme.typography.titleLarge)   // Persian prompt: nothing to play
            else GermanText(p.promptDe, key = "prompt-$key", style = MaterialTheme.typography.titleLarge)
        }
        p.hint?.takeIf { it.isNotBlank() && p.mode != PracticeMode.CHOICE }?.let { h ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("نشانه: ", style = MaterialTheme.typography.labelLarge)
                if (h.any { it in 'ا'..'ی' }) Text(h) else GermanText(h, key = "hint-$key", showIcon = false)
            }
        }
        if (p.glosses.isNotEmpty()) Column {
            p.glosses.forEach { g -> Text(g, style = MaterialTheme.typography.bodySmall, color = if (g.startsWith("🆕")) Brand else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (p.preferSpeech && result == null) Text("🎙 این تمرین شفاهی است: کل جمله را بلند بگویید.", style = MaterialTheme.typography.labelMedium, color = Brand)
        Spacer(Modifier.height(6.dp))

        if (p.mode == PracticeMode.CHOICE) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                p.item.options.forEach { opt ->
                    val chosen = result != null && answer == opt
                    val isRight = result != null && course.checker.checkChoice(p.item.answer, opt, p.item.multiCorrect).isCorrect
                    OutlinedButton(
                        onClick = { submit(listOf(opt), false) },
                        modifier = Modifier.background(
                            when { result == null -> MaterialTheme.colorScheme.surface; isRight && (!testMode || chosen) -> OkBg; chosen -> BadBg; else -> MaterialTheme.colorScheme.surface },
                            RoundedCornerShape(20.dp)),
                    ) { Text(opt, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr)) }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = answer, onValueChange = { if (result == null) answer = it },
                    modifier = Modifier.weight(1f),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                    placeholder = { Text("جواب آلمانی…") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onDone = { submit(listOf(answer), false) }),
                    readOnly = result != null,
                )
                Spacer(Modifier.width(8.dp))
                MicButton(enabled = result == null, onHeard = { submit(it, true) }, onError = { micError = it })
            }
            micError?.let { Text(it, color = Warn, style = MaterialTheme.typography.bodySmall) }
            if (result == null) Row {
                Button(onClick = { submit(listOf(answer), false) }, enabled = answer.isNotBlank()) { Text("بررسی") }
                Spacer(Modifier.width(8.dp))
                if (!testMode) TextButton(onClick = {
                    // counts as an error: the item returns later and lands in the error book
                    val r = course.checker.check(p.item, "")
                    result = r
                    scope.launch { c.progress.record(p, "", r, false, false) }
                    c.speech.speak(p.expected, "ans-$key")
                }) { Text("نمی‌دانم") }
            }
        }

        result?.let { r ->
            FeedbackPanel(p, r, testMode, viaSpeech, answer, key, heard)
            course.generator.frameKey(p.id)?.let { frame ->
                TextButton(onClick = {
                    scope.launch { c.settings.update { s -> s.copy(blockedFrames = s.blockedFrames + frame) } }
                    onDone(true)
                }) { Text("🚩 این جمله عجیب است؛ دیگر نشان نده") }
            }
            Button(onClick = { onDone(r.isCorrect) }, modifier = Modifier.fillMaxWidth()) { Text("ادامه") }
        }
    }
}

@Composable
private fun FeedbackPanel(
    p: PracticeItem, r: CheckResult, testMode: Boolean, viaSpeech: Boolean, given: String, key: String,
    heard: List<String> = emptyList(),
) {
    val (bg, fg, title) = when (r.outcome) {
        Outcome.CORRECT -> Triple(OkBg, Ok, "✔ درست")
        Outcome.CORRECT_WITH_WARNING -> Triple(WarnBg, Warn, "✔ درست، با یک نکته")
        Outcome.WRONG -> Triple(BadBg, Bad, "✘ نادرست")
    }
    Column(Modifier.fillMaxWidth().background(bg, RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = fg, style = MaterialTheme.typography.titleMedium)
        if (viaSpeech && given.isNotBlank()) Row { Text("شنیده شد: "); GermanText(given, key = "heard-$key", showIcon = false) }
        if (viaSpeech && heard.isNotEmpty() && (r.isCorrect || !testMode)) PronunciationLine(p.expected, heard, key)
        if (!testMode || r.isCorrect) {
            r.issues.forEach { Text("• " + it.explainFa(), style = MaterialTheme.typography.bodyMedium) }
            if (r.outcome != Outcome.CORRECT || p.item.answer.alternatives.isNotEmpty()) {
                Text("پاسخ درست:", style = MaterialTheme.typography.labelLarge)
                GermanText(p.expected, key = "ans-$key", style = MaterialTheme.typography.titleMedium)
            }
            p.item.feedbackFa?.takeIf { it.isNotBlank() }?.let { Text("💡 $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

private fun kindTitle(p: PracticeItem) = when (p.kind) {
    "substitution" -> "جایگزینی"
    "expansion" -> "گسترش جمله"
    "transformation" -> "تبدیل"
    "controlled" -> "انتخاب"
    "errors" -> "شکار خطا"
    "reading" -> "پرسش متن"
    "mastery" -> "آزمون تسلط"
    "generated" -> "جملهٔ تازه با الگو"
    "vocab" -> "واژه"
    else -> p.kind
}

/**
 * Word-by-word pronunciation feedback after a spoken answer: green = recognised, orange = only in an
 * alternative hypothesis (unclear), red = not recognised. Tap a word to hear it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PronunciationLine(expected: String, heard: List<String>, key: String) {
    val c = LocalContext.current.container
    val words = remember(expected, heard) { PronunciationCheck.check(expected, heard) }
    if (words.isEmpty()) return
    val score = PronunciationCheck.score(words)
    Text("تلفظ (تشخیص گفتار): $score٪ واژه‌ها واضح شنیده شد", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        words.forEachIndexed { i, w ->
            val color = when (w.mark) {
                PronunciationCheck.Mark.CLEAR -> Ok
                PronunciationCheck.Mark.UNCLEAR -> Warn
                PronunciationCheck.Mark.MISSED -> Bad
            }
            Text(w.text, color = color, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                modifier = Modifier.clickable { c.speech.speak(w.text, "pw-$key-$i", slow = true) })
        }
    }
    if (words.any { it.mark != PronunciationCheck.Mark.CLEAR })
        Text("واژه‌های نارنجی/قرمز را دستگاه واضح نشنید: روی هر کدام بزنید، آهسته بشنوید و دوباره بگویید.",
            style = MaterialTheme.typography.bodySmall)
}
