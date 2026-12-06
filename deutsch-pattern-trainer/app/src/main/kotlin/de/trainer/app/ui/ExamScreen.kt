package de.trainer.app.ui

import de.trainer.core.practice.faNum

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.container
import de.trainer.app.speech.VoiceRole
import de.trainer.core.ai.GrammarIssue
import de.trainer.core.content.ExamPart
import de.trainer.core.content.asStringList
import de.trainer.core.practice.PracticeBuilder
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * End-of-term exam. Objective parts are scored automatically; writing and speaking are scored
 * with the rubric (self-assessment now; the AI examiner slot replaces it later).
 * Pass rules come from the content (total and per-part minimums).
 */
@Composable
fun ExamScreen(course: Course, termId: String) {
    val exam = course.index.examOf(termId) ?: return
    val builder = remember { PracticeBuilder(course.index) }
    val scores = remember { mutableStateMapOf<String, Int>() }   // part key -> points earned
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard(exam.title.ifBlank { "آزمون $termId" }) {
            exam.criteria.ruleLines().forEach { Text("• " + stripMarkup(it), style = MaterialTheme.typography.bodySmall) }
            val total = scores.values.sum()
            Text(faNum("امتیاز تا اینجا: $total / ${exam.totalPoints}  (${scores.size} از ${exam.parts.size} بخش)"), style = MaterialTheme.typography.titleMedium)
            if (scores.size == exam.parts.size) {
                val minOk = exam.parts.all { (scores[it.key] ?: 0) * 100 >= it.points * 60 }
                val passed = total * 100 >= exam.totalPoints * 75 && minOk
                Text(if (passed) "🎉 قبول" else "هنوز قبول نیست: بخش‌های ضعیف را از دفتر خطا تمرین کنید.", color = if (passed) Ok else Bad,
                    style = MaterialTheme.typography.titleLarge)
            }
        }
        exam.parts.forEach { part ->
            SectionCard(faNum("${partName(part.key)} · ${part.points} امتیاز" + (scores[part.key]?.let { "  →  $it" } ?: ""))) {
                if (open != part.key) {
                    TextButton(onClick = { open = part.key }) { Text(if (part.key in scores) "دوباره" else "شروع") }
                } else {
                    Text(stripMarkup(part.instructionFa), style = MaterialTheme.typography.bodyMedium)
                    part.texts.forEachIndexed { i, t -> GermanText(t, key = "ex-${part.key}-t$i") }
                    if (part.script.isNotEmpty()) ExamListening(part)
                    if (part.items.isNotEmpty()) {
                        val items = remember(part.key) { part.items.map { builder.build(it, "exam", "exam-$termId") } }
                        DrillSession(course, items, testMode = true) { pct -> scores[part.key] = pct * part.points / 100; open = null }
                    } else {
                        RubricPart(part) { pts -> scores[part.key] = pts; open = null }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExamListening(part: ExamPart) {
    val c = LocalContext.current.container
    var plays by remember(part.key) { mutableStateOf(0) }
    Button(onClick = {
        plays++
        c.speech.speakSequence(part.script.mapIndexed { i, l -> l.substringAfter(": ", l) to if (i % 2 == 0) VoiceRole.PRIMARY else VoiceRole.SECONDARY }, "exam-${part.key}")
    }, enabled = plays < 2) { Text(faNum("▶ پخش (حداکثر ۲ بار) — ${plays}/2")) }
}

/** Writing / speaking: answer, online grammar check, then score each rubric line honestly. */
@Composable
private fun RubricPart(part: ExamPart, onScored: (Int) -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(part.key) { mutableStateOf("") }
    var issues by remember(part.key) { mutableStateOf<List<GrammarIssue>?>(null) }
    var checked by remember(part.key) { mutableStateOf(false) }
    val rubric = remember(part.key) { part.rubric.rubricLines() }
    val given = remember(part.key) { mutableStateMapOf<Int, Float>() }
    part.tasks.forEach { Text("▪ " + stripMarkup(it)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(text, { text = it }, Modifier.weight(1f), minLines = 5,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr))
        MicButton(onHeard = { text = (text + " " + it.first().replaceFirstChar { ch -> ch.uppercase() } + ".").trim() }, onError = {})
    }
    Button(onClick = { scope.launch { issues = c.ai.grammar?.check(text); checked = true } }, enabled = text.isNotBlank()) { Text("بررسی دستوری") }
    if (checked) when (val list = issues) {
        null -> Text("بررسی آنلاین در دسترس نیست.", color = Warn)
        else -> if (list.isEmpty()) Text("✔ خطای دستوری پیدا نشد.", color = Ok) else list.forEach { i ->
            val bad = text.substring(i.offset.coerceIn(0, text.length), (i.offset + i.length).coerceIn(0, text.length))
            Text("• «$bad»: ${i.message}" + (if (i.replacements.isNotEmpty()) " → ${i.replacements.joinToString(" / ")}" else ""), color = Bad)
        }
    }
    if (part.model.isNotBlank()) {
        var show by remember(part.key) { mutableStateOf(false) }
        TextButton(onClick = { show = !show }) { Text(if (show) "پنهان‌کردن نمونه" else "پاسخ نمونه") }
        if (show) GermanText(part.model)
    }
    if (rubric.isNotEmpty()) {
        Text("نمره‌دهی با معیارها (صادقانه):", style = MaterialTheme.typography.labelLarge)
        rubric.forEachIndexed { i, (label, max) ->
            val v = given[i] ?: 0f
            Text("${stripMarkup(label)}: ${v.toInt()} / $max", style = MaterialTheme.typography.bodySmall)
            Slider(v, { given[i] = it }, valueRange = 0f..max.toFloat(), steps = (max - 1).coerceAtLeast(0))
        }
        val raw = given.values.sum().toInt()
        val maxSum = rubric.sumOf { it.second }.coerceAtLeast(1)
        Button(onClick = { onScored(raw * part.points / maxSum) }) { Text(faNum("ثبت نمره (${raw * part.points / maxSum} از ${part.points})")) }
    } else Button(onClick = { onScored(0) }) { Text("ثبت") }
}

private fun partName(key: String) = when (key) {
    "grammar" -> "دستور"; "vocab" -> "واژه"; "read" -> "خواندن"; "lis" -> "شنیدن"; "writ" -> "نوشتن"
    "spk" -> "صحبت"; "trf" -> "تبدیل"; "err" -> "شکار خطا"; else -> key
}

/** rubric is [[label, points], …] in the content */
private fun kotlinx.serialization.json.JsonElement?.rubricLines(): List<Pair<String, Int>> =
    (this as? JsonArray)?.mapNotNull { row ->
        val a = row as? JsonArray ?: return@mapNotNull null
        val label = (a.getOrNull(0) as? JsonPrimitive)?.content ?: return@mapNotNull null
        val pts = (a.getOrNull(1) as? JsonPrimitive)?.intOrNull ?: 1
        label to pts
    }.orEmpty()

private fun kotlinx.serialization.json.JsonElement?.ruleLines(): List<String> =
    (this as? kotlinx.serialization.json.JsonObject)?.get("rules").asStringList()
