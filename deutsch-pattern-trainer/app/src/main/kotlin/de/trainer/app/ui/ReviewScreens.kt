package de.trainer.app.ui

import de.trainer.core.practice.faNum

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.container
import de.trainer.app.data.KindCount
import de.trainer.core.check.CheckResult
import de.trainer.core.check.ErrorKind
import de.trainer.core.srs.Card
import de.trainer.core.srs.CardKind
import kotlinx.coroutines.launch

/**
 * Daily review (FSRS). ERROR/ITEM cards replay the original exercise (the drill updates the card itself),
 * VOCAB cards ask for the German word from the Persian meaning, PATTERN cards ask for one example sentence aloud.
 */
@Composable
fun ReviewScreen(course: Course) {
    val c = LocalContext.current.container
    var reload by remember { mutableIntStateOf(0) }
    val cards by produceState<List<Card>?>(null, reload) { value = c.progress.dueCards() }
    val list = cards
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        when {
            list == null -> Text("…")
            list.isEmpty() -> SectionCard("امروز مروری نمانده 🎉") {
                Text("مرورها بعد از قبولی در آزمون هر درس ساخته می‌شوند (اولین مرور: فردا) و هر خطا هم به مرور اضافه می‌شود.")
            }
            else -> {
                var pos by remember(list) { mutableIntStateOf(0) }
                if (pos >= list.size) {
                    SectionCard("مرور تمام شد ✔") { Button(onClick = { reload++ }) { Text("بررسی دوباره") } }
                } else {
                    Text("${pos + 1} / ${list.size}", style = MaterialTheme.typography.labelLarge)
                    val card = list[pos]
                    ReviewCard(course, card) { pos++ }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(course: Course, card: Card, onNext: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    when (card.kind) {
        CardKind.ERROR, CardKind.ITEM -> {
            val p = course.item(card.refId)
            if (p == null) { LaunchedEffect(card.id) { onNext() }; return }
            PracticeCard(course, p, testMode = false, key = "rev-${card.id}") { onNext() }
        }
        CardKind.VOCAB -> {
            val v = course.index.vocabById[card.refId]
            if (v == null) { LaunchedEffect(card.id) { onNext() }; return }
            RecallCard(course, card.id, questionFa = de.trainer.core.practice.VocabPractice(course.index).question(v),
                expected = v.headword, extra = v.example.de) { r, fast ->
                scope.launch { c.progress.reviewCard(card, r.isCorrect, r.outcome == de.trainer.core.check.Outcome.CORRECT_WITH_WARNING, fast) }
                onNext()
            }
        }
        CardKind.PATTERN -> {
            // a fresh sentence with the same structure (new words each review) when the generator covers it
            val settings by c.settings.settings.collectAsState(initial = de.trainer.app.data.UserSettings())
            val fresh = remember(card.id) {
                val frontier = course.index.lessonsById[card.lessonId]?.globalIndex ?: 0
                course.bank.forLessonPattern(card.refId).firstNotNullOfOrNull { bp ->
                    course.generator.generate(bp.id, frontier, 1, blocked = settings.blockedFrames).firstOrNull()
                        ?.let { course.generator.toPracticeItem(it, card.lessonId) }
                }
            }
            if (fresh != null) {
                PracticeCard(course, fresh, testMode = false, key = "rev-${card.id}") { ok ->
                    scope.launch { c.progress.reviewCard(card, ok, false, false) }
                    onNext()
                }
                return
            }
            val pat = course.index.lessonsById[card.lessonId]?.patterns?.firstOrNull { it.id == card.refId }
            val ex = pat?.examples?.randomOrNull()
            if (pat == null || ex == null) { LaunchedEffect(card.id) { onNext() }; return }
            RecallCard(course, card.id, questionFa = "الگو: ${pat.formula}\nاین جمله را به آلمانی بگویید: «${ex.fa}»", expected = ex.de, extra = null) { r, fast ->
                scope.launch { c.progress.reviewCard(card, r.isCorrect, r.outcome == de.trainer.core.check.Outcome.CORRECT_WITH_WARNING, fast) }
                onNext()
            }
        }
    }
}

@Composable
private fun RecallCard(course: Course, key: String, questionFa: String, expected: String, extra: String?, onDone: (CheckResult, Boolean) -> Unit) {
    val c = LocalContext.current.container
    var answer by remember(key) { mutableStateOf("") }
    var result by remember(key) { mutableStateOf<CheckResult?>(null) }
    val shownAt = remember(key) { System.currentTimeMillis() }
    fun submit(cands: List<String>) {
        if (result != null) return
        val r = cands.map { course.checker.compareSentence(expected, it) }.minBy { it.issues.size }
        answer = cands.first(); result = r
        c.speech.speak(expected, "rc-$key")
    }
    SectionCard {
        Text(questionFa, style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(answer, { if (result == null) answer = it }, Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr), readOnly = result != null)
            MicButton(enabled = result == null, onHeard = { answer = spokenText(it.first()) }, onError = {})
        }
        val r = result
        if (r == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { submit(listOf(answer)) }, enabled = answer.isNotBlank()) { Text("بررسی") }
            OutlinedButton(onClick = { submit(listOf("")) }) { Text("یادم نیست") }
        } else {
            Text(if (r.isCorrect) "✔ درست" else "✘ نادرست", color = if (r.isCorrect) Ok else Bad, style = MaterialTheme.typography.titleMedium)
            r.issues.forEach { Text("• " + it.explainFa()) }
            GermanText(expected, key = "rc-$key", style = MaterialTheme.typography.titleMedium)
            extra?.takeIf { it.isNotBlank() }?.let { GermanText(it, key = "rcx-$key") }
            Button(onClick = { onDone(r, System.currentTimeMillis() - shownAt < 8_000) }, Modifier.fillMaxWidth()) { Text("ادامه") }
        }
    }
}

/** Error book: statistics by error type and grammar topic, and a drill over all open errors. */
@Composable
fun ErrorBookScreen(course: Course) {
    val c = LocalContext.current.container
    val open by c.progress.openErrors.collectAsState(initial = emptyList())
    val kinds by produceState(emptyList<KindCount>(), open.size) { value = c.progress.errorStats() }
    val topics by produceState(emptyList<KindCount>(), open.size) { value = c.progress.topicErrorStats() }
    var drilling by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        if (drilling) {
            val items = remember { open.mapNotNull { course.item(it.itemId) } }
            DrillSession(course, items) { }
            OutlinedButton(onClick = { drilling = false }) { Text("بازگشت به فهرست") }
            return@Column
        }
        SectionCard(faNum("${open.size} خطای باز")) {
            Text("هر خطا بعد از ۳ پاسخ درست پشت‌سرهم «حل‌شده» می‌شود.", style = MaterialTheme.typography.bodySmall)
            if (open.isNotEmpty()) Button(onClick = { drilling = true }) { Text("تمرین همهٔ خطاها") }
        }
        if (kinds.isNotEmpty()) SectionCard("بیشترین نوع خطا") {
            val agg = kinds.flatMap { k -> k.kinds.split(",").filter { it.isNotBlank() }.map { it to k.n } }
                .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.entries.sortedByDescending { it.value }
            agg.forEach { (k, n) -> Text("${runCatching { ErrorKind.valueOf(k).labelFa() }.getOrDefault(k)}: $n") }
        }
        if (topics.isNotEmpty()) SectionCard("مبحث‌های دستوری پرخطا") {
            val agg = topics.flatMap { k -> k.kinds.split(",").filter { it.isNotBlank() }.map { it to k.n } }
                .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.entries.sortedByDescending { it.value }.take(10)
            agg.forEach { (t, n) -> Text("${course.index.topicName(t)}: $n") }
        }
        open.forEach { e ->
            SectionCard {
                Text(faNum("${e.lessonId} · ${e.wrongCount}× اشتباه · ${e.streak}/3"), style = MaterialTheme.typography.labelSmall)
                GermanText(e.prompt, key = "eb-p-${e.itemId}", showIcon = false)
                if (e.lastGiven.isNotBlank()) Text("پاسخ شما: ${e.lastGiven}", color = Bad, style = MaterialTheme.typography.bodySmall)
                GermanText(e.expected, key = "eb-${e.itemId}")
            }
        }
    }
}
