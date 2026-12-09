package de.trainer.app.ui

import de.trainer.core.practice.faNum

import de.trainer.core.practice.ExerciseGuide

import androidx.compose.foundation.clickable
import de.trainer.core.check.PronunciationCheck
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
    /** correct answers in a row (shown as 🔥, resets on a mistake) */
    var streak by mutableIntStateOf(0)

    val current: PracticeItem? get() = queue.getOrNull(position)
    val finished get() = position >= queue.size
    val solvedCount get() = firstTry.size.coerceAtMost(total)
    val percent get() = if (testMode) (weightOk * 100 / weightTotal.coerceAtLeast(1)) else
        (firstTry.values.count { it } * 100 / firstTry.size.coerceAtLeast(1))

    fun answered(item: PracticeItem, correct: Boolean) {
        streak = if (correct) streak + 1 else 0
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
        Row(Modifier.fillMaxWidth()) {
            Text(faNum("سؤال ${(state.position + 1).coerceAtMost(state.queue.size).fa()} از ${state.queue.size.fa()}"),
                style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (!testMode && state.streak >= 2) Text(faNum("🔥 ${state.streak.fa()} پشت سر هم   "), style = MaterialTheme.typography.labelLarge, color = Warn)
            if (!testMode) Text(faNum("✔ ${state.firstTry.values.count { it }.fa()} درست"), style = MaterialTheme.typography.labelLarge, color = Ok)
        }
        if (!testMode && state.queue.size > state.total) Text("سؤال‌هایی که اشتباه شد، چند سؤال بعد دوباره می‌آیند.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val cur = state.current
        if (cur == null) {
            LaunchedEffect(Unit) { onFinished(state.percent) }
            SectionCard {
                Text(faNum(if (testMode) "نتیجه: ${state.percent}٪" else "تمام شد! درست در بار اول: ${state.percent}٪"),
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
    /** what the microphone put into the field; the learner checks / corrects it before pressing «بررسی» */
    var spoken by remember(key) { mutableStateOf<List<String>>(emptyList()) }
    val shownAt = remember(key) { System.currentTimeMillis() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    fun submit(candidates: List<String>, speech: Boolean) {
        if (result != null || candidates.all { it.isBlank() }) return
        val r = course.checker.checkAny(p.item, candidates)
        haptic.performHapticFeedback(if (r.isCorrect) androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
            else androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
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

    SectionCard {
        // 1) what to do, in one plain sentence (+ the block's own task, e.g. "حال ← Perfekt")
        Box(Modifier.fillMaxWidth().background(InfoBg, RoundedCornerShape(8.dp)).padding(8.dp)) {
            FaText("📝 " + ExerciseGuide.instruction(p), style = MaterialTheme.typography.bodyMedium)
        }
        p.taskFa?.takeIf { it.isNotBlank() && p.mode != PracticeMode.CHOICE }?.let {
            FaText("دستور: " + stripMarkup(it), style = MaterialTheme.typography.titleSmall, color = Brand)
        }
        Spacer(Modifier.height(4.dp))
        // 2) the question, labelled
        ExerciseGuide.promptLabel(p)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        val prompt = ExerciseGuide.promptWithoutCue(p)
        when {
            p.mode == PracticeMode.LISTEN_AND_REPRODUCE -> {
                GermanText(prompt, key = "prompt-$key", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { c.speech.speak(p.expected, "target-$key") }) { Text("🔊 شنیدن جملهٔ هدف") }
            }
            prompt.any { it in 'ا'..'ی' } && p.kind == "vocab" && p.mode != PracticeMode.CHOICE ->
                Text(prompt, style = MaterialTheme.typography.titleLarge)   // Persian prompt: nothing to play
            else -> DeText(prompt, key = "prompt-$key", style = MaterialTheme.typography.titleLarge)
        }
        // 3) the cue, labelled by what to do with it
        p.hint?.takeIf { it.isNotBlank() && p.mode != PracticeMode.CHOICE }?.let { h ->
            val value: @Composable () -> Unit = {
                if (h.any { it in 'ا'..'ی' }) FaText(h, style = MaterialTheme.typography.titleMedium)
                else GermanText(h, key = "hint-$key", showIcon = false, style = MaterialTheme.typography.titleMedium)
            }
            // a short cue fits next to its label; a long one (a German definition) gets its own line
            if (h.length <= 24) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ExerciseGuide.cueLabel(p) + "  ", style = MaterialTheme.typography.labelLarge, color = Brand); value()
            } else Column {
                Text(ExerciseGuide.cueLabel(p), style = MaterialTheme.typography.labelLarge, color = Brand); value()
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
                    placeholder = { Text(if (p.kind == "vocab") "واژهٔ آلمانی…" else "جملهٔ کامل آلمانی…") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onDone = {
                        if (spoken.isNotEmpty() && answer == spoken.first()) submit(spoken, true) else submit(listOf(answer), false)
                    }),
                    readOnly = result != null,
                )
                Spacer(Modifier.width(8.dp))
                MicButton(enabled = result == null, onHeard = { alts ->
                    spoken = alts.map(::spokenText); answer = spoken.first(); micError = null
                }, onError = { micError = it })
            }
            micError?.let { Text(it, color = Warn, style = MaterialTheme.typography.bodySmall) }
            if (result == null && spoken.isNotEmpty()) Text("🎙 جملهٔ شنیده‌شده در کادر است. اگر اشتباه شنیده شده، اصلاحش کنید و بعد «بررسی» را بزنید.",
                style = MaterialTheme.typography.labelMedium, color = Brand)
            if (result == null) Row {
                Button(onClick = {
                    // unchanged speech: all recognised alternatives count (the best one wins); edited: what is in the field
                    if (spoken.isNotEmpty() && answer == spoken.first()) submit(spoken, true) else submit(listOf(answer), false)
                }, enabled = answer.isNotBlank()) { Text("بررسی") }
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
    Text(faNum("تلفظ (تشخیص گفتار): $score٪ واژه‌ها واضح شنیده شد"), style = MaterialTheme.typography.labelLarge)
    // German words left to right, in the order they were said
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
    }
    if (words.any { it.mark != PronunciationCheck.Mark.CLEAR })
        Text("واژه‌های نارنجی/قرمز را دستگاه واضح نشنید: روی هر کدام بزنید، آهسته بشنوید و دوباره بگویید.",
            style = MaterialTheme.typography.bodySmall)
}

/** speech recognition gives "guten morgen ich heiße anna": first letter capital, nothing else invented */
fun spokenText(s: String): String = s.trim().replaceFirstChar { it.uppercase() }
