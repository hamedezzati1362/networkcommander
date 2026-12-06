package de.trainer.app.ui

import de.trainer.core.practice.faNum

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.Screen
import de.trainer.app.container
import de.trainer.app.data.OsdHistory
import de.trainer.app.speech.VoiceRole
import de.trainer.core.ai.ChatMessage
import de.trainer.core.ai.GrammarIssue
import de.trainer.core.osd.OsdExam
import de.trainer.core.osd.OsdScoring
import de.trainer.core.osd.OsdSubtest
import de.trainer.core.osd.OsdTask
import de.trainer.core.patterns.PatternState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/*
 * ÖSD-format mock exams (ZA1 / ZA2): every subtest with its official time, objective tasks scored
 * with the official point tables, writing / speaking scored on a rubric by the AI examiner (when a
 * Claude key is set) or by honest self-assessment. Module results with ÖSD pass marks and grades.
 */

private fun subtestName(key: String) = when (key) {
    "lesen" -> "Lesen · خواندن"; "hoeren" -> "Hören · شنیدن"; "schreiben" -> "Schreiben · نوشتن"; "sprechen" -> "Sprechen · صحبت"; else -> key
}

/** share of the patterns up to the exam's term that are mastered — the coach's readiness signal */
private fun readiness(course: Course, exam: OsdExam, prog: Map<String, de.trainer.core.patterns.PatternProgress>): Pair<Int, Int> {
    val maxOrder = course.bank.ofTerm(exam.afterTermId).maxOfOrNull { it.order } ?: return 0 to 0
    val due = course.bank.patterns.filter { it.order <= maxOrder }
    return due.count { prog[it.id]?.state == PatternState.MASTERED } to due.size
}

@Composable
fun OsdListScreen(course: Course, go: (Screen) -> Unit) {
    val c = LocalContext.current.container
    val prog by c.patternProgress.collectAsState()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard("دربارهٔ این آزمون‌ها") {
            Text("قالب، زمان، جدول امتیاز و حد قبولی طبق مدل‌آزمون‌های رسمی ÖSD (osd.at) است؛ متن‌ها مخصوص این برنامه نوشته شده‌اند. " +
                "تصویرهای آزمون واقعی اینجا با یک جملهٔ توصیفی جایگزین شده‌اند.", style = MaterialTheme.typography.bodySmall)
            Text("مثل آزمون واقعی: هر بخش با تایمر، شنیداری‌ها فقط ۱ یا ۲ بار، بدون دیکشنری.", style = MaterialTheme.typography.bodySmall)
        }
        course.osd.exams.forEach { x ->
            val hist by remember(x.id) { c.osdResults.history(x.id) }.collectAsState(initial = OsdHistory())
            val (mastered, total) = readiness(course, x, prog)
            SectionCard(x.title) {
                Text(faNum("بعد از ترم ${x.afterTermId} · کتبی ${x.writtenMax} امتیاز (قبولی ${x.writtenPass}) · شفاهی ${x.oralMax} (قبولی ${x.oralPass})" +
                    if (x.passApproximate) " — حد قبولی تقریبی" else ""), style = MaterialTheme.typography.bodySmall)
                if (total > 0) {
                    Text(faNum("آمادگی (الگوهای تسلط‌یافته تا ${x.afterTermId}): $mastered / $total"), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { mastered.toFloat() / total }, Modifier.fillMaxWidth())
                    if (mastered * 10 < total * 7) Text("پیشنهاد مربی: پیش از آزمون، «تمرین روزانهٔ الگوها» را ادامه دهید تا دست‌کم ۷۰٪ الگوها تسلط‌یافته شوند.",
                        color = Warn, style = MaterialTheme.typography.bodySmall)
                }
                hist.finished.takeLast(3).reversed().forEach { a ->
                    val (w, o) = OsdScoring.evaluate(x, a.points)
                    Text(faNum("• ${DateFormat.getDateInstance(DateFormat.SHORT).format(Date(a.finishedMs ?: a.startedMs))}: " +
                        "کتبی ${w.points}/${w.max} ${if (w.passed) "✔" else "✘"} · شفاهی ${o.points}/${o.max} ${if (o.passed) "✔" else "✘"}"),
                        style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = { go(Screen.Osd(x.id)) }, Modifier.fillMaxWidth()) {
                    Text(if (hist.current != null) "ادامهٔ آزمون نیمه‌تمام" else "شروع آزمون")
                }
            }
        }
    }
}

@Composable
fun OsdExamScreen(course: Course, examId: String) {
    val exam = course.osd.exams.firstOrNull { it.id == examId } ?: return
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val hist by remember(examId) { c.osdResults.history(examId) }.collectAsState(initial = OsdHistory())
    val points = hist.current?.points.orEmpty()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val (written, oral) = OsdScoring.evaluate(exam, points)
    val allDone = exam.subtests.all { s -> s.tasks.all { it.id in points } }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard("نتیجه") {
            ModuleLine("بخش کتبی (Lesen + Hören + Schreiben)", written)
            ModuleLine("بخش شفاهی (Sprechen)", oral)
            if (exam.passApproximate) Text("حد قبولی کل بخش‌ها در اسناد عمومی ÖSD برای A2 نیامده؛ ۵۰٪ تقریبی است. حداقل امتیاز Lesen و Hören رسمی است.",
                color = Warn, style = MaterialTheme.typography.bodySmall)
            Text("دو بخش جدا هم قابل قبولی‌اند؛ قبولی در هر دو (ظرف یک سال) = گواهی کامل.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hist.current != null) OutlinedButton(onClick = { scope.launch { c.osdResults.finish(examId) }; open = null }) {
                    Text(if (allDone) "ثبت در تاریخچه" else "پایان (ناقص) و ثبت")
                }
                if (points.isNotEmpty()) TextButton(onClick = { scope.launch { c.osdResults.restart(examId) }; open = null }) { Text("شروع دوباره") }
            }
        }
        exam.subtests.forEach { s ->
            val got = s.tasks.sumOf { points[it.id] ?: 0 }
            val done = s.tasks.count { it.id in points }
            SectionCard(faNum("${subtestName(s.key)} · ${s.minutes} دقیقه · ${s.maxPoints} امتیاز" + if (done > 0) "  →  $got" else "")) {
                if (s.noteFa.isNotBlank()) Text(s.noteFa, style = MaterialTheme.typography.bodySmall)
                if (open != s.key) {
                    Button(onClick = { open = s.key }) {
                        Text(when { done == s.tasks.size -> "دوباره"; done > 0 -> "ادامه"; else -> faNum("شروع (تایمر ${s.minutes} دقیقه)") })
                    }
                } else {
                    SubtestRunner(exam, s, onTask = { id, p -> scope.launch { c.osdResults.recordTask(examId, id, p) } }, onClose = { open = null })
                }
            }
        }
    }
}

@Composable
private fun ModuleLine(title: String, r: OsdScoring.ModuleResult) {
    Text(faNum("$title: ${r.points} / ${r.max}  (قبولی ${r.passMark})"), style = MaterialTheme.typography.titleSmall)
    val status = when {
        r.failedMinimums.isNotEmpty() -> "زیر حداقل در: " + r.failedMinimums.joinToString("، ") { subtestName(it.substringBefore(':')) + if (':' in it) " (ایمیل)" else "" }
        r.passed -> "✔ قبول" + (r.grade?.let { " — $it" } ?: "")
        else -> "هنوز قبول نیست"
    }
    Text(status, color = when { r.passed -> Ok; r.failedMinimums.isNotEmpty() -> Bad; else -> Warn }, style = MaterialTheme.typography.bodyMedium)
}

/** one subtest with its timer: objective tasks are handed in together, writing/speaking tasks one by one */
@Composable
private fun SubtestRunner(exam: OsdExam, s: OsdSubtest, onTask: (String, Int) -> Unit, onClose: () -> Unit) {
    val answers = remember(s.key) { mutableStateMapOf<String, List<String>>() }
    var submitted by remember(s.key) { mutableStateOf(false) }
    var remaining by remember(s.key) { mutableIntStateOf(s.minutes * 60) }
    val objective = s.tasks.filter { it.type !in setOf("email", "speak") }
    fun submit() {
        if (submitted) return
        objective.forEach { onTask(it.id, OsdScoring.score(it, answers)) }
        submitted = true
    }
    LaunchedEffect(s.key, submitted) {
        while (!submitted && remaining > 0) { delay(1000); remaining-- }
        if (remaining <= 0 && objective.isNotEmpty()) submit()
    }
    Text(faNum("⏱ ${remaining / 60}:${(remaining % 60).toString().padStart(2, '0')}" + if (remaining == 0) "  — وقت تمام شد" else ""),
        color = if (remaining < 120) Bad else Brand, style = MaterialTheme.typography.titleMedium)
    if (s.prepMinutes > 0) Text(faNum("در آزمون واقعی ${s.prepMinutes} دقیقه وقت آمادگی دارید: اول نکته‌ها را یادداشت کنید، بعد صحبت کنید."), style = MaterialTheme.typography.bodySmall)
    s.tasks.forEach { t ->
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Text(faNum("Aufgabe ${s.tasks.indexOf(t) + 1} · ${t.points} امتیاز"), style = MaterialTheme.typography.labelLarge, color = Brand)
        GermanText(t.instructionDe, key = "osd-${t.id}-instr", style = MaterialTheme.typography.bodyMedium)
        if (t.instructionFa.isNotBlank()) Text(t.instructionFa, style = MaterialTheme.typography.bodySmall)
        when (t.type) {
            "email", "speak" -> RubricTask(exam, t) { onTask(t.id, it) }
            else -> ObjectiveTask(t, answers, submitted)
        }
    }
    if (objective.isNotEmpty()) {
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        if (!submitted) Button(onClick = { submit() }, Modifier.fillMaxWidth()) { Text("تحویل این بخش") }
        else Text("امتیاز: " + objective.joinToString(" + ") { "${OsdScoring.score(it, answers)}" } +
            " = ${objective.sumOf { OsdScoring.score(it, answers) }} از ${objective.sumOf { it.points }}", color = Brand)
    }
    TextButton(onClick = onClose) { Text("بستن") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObjectiveTask(t: OsdTask, answers: MutableMap<String, List<String>>, submitted: Boolean) {
    val listening = t.plays > 0
    if (listening) ListeningPlayer(t)
    // reading texts are visible; listening scripts only after handing in
    if (!listening || submitted) t.texts.forEachIndexed { i, tx ->
        Column(Modifier.padding(vertical = 4.dp)) {
            if (tx.label.isNotBlank() || tx.title.isNotBlank()) Text(listOf(tx.label, tx.title).filter { it.isNotBlank() }.joinToString(" — "),
                style = MaterialTheme.typography.labelLarge)
            tx.body.split("\n").forEachIndexed { j, line -> GermanText(line, key = "osd-${t.id}-t$i-$j") }
        }
    }
    if (t.type == "match") t.options.forEach { GermanText(it, key = "osd-${t.id}-o-$it", style = MaterialTheme.typography.bodyMedium) }
    t.items.forEach { item ->
        val given = answers[item.id].orEmpty()
        Column(Modifier.padding(vertical = 4.dp)) {
            if (item.prompt.isNotBlank()) GermanText(item.prompt, key = "osd-${item.id}", style = MaterialTheme.typography.bodyMedium)
            when (t.type) {
                "match" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    t.options.map { it.substringBefore(":") }.forEach { l ->
                        FilterChip(selected = given.firstOrNull() == l, enabled = !submitted, onClick = { answers[item.id] = listOf(l) }, label = { Text(l) })
                    }
                }
                "mc", "truefalse" -> (item.options.ifEmpty { t.options }).forEach { o ->
                    Row(Modifier.fillMaxWidth().selectable(given.firstOrNull() == o, enabled = !submitted, role = Role.RadioButton) { answers[item.id] = listOf(o) },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = given.firstOrNull() == o, onClick = null, enabled = !submitted)
                        Text(o, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                    }
                }
                "fill", "form" -> if (item.options.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.options.forEach { o ->
                        FilterChip(selected = given.firstOrNull() == o, enabled = !submitted, onClick = { answers[item.id] = listOf(o) }, label = { Text(o) })
                    }
                } else OutlinedTextField(given.firstOrNull().orEmpty(), { answers[item.id] = listOf(it) }, Modifier.fillMaxWidth(), enabled = !submitted,
                    singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr))
                "multiselect", "grid" -> {
                    if (t.type == "multiselect") Text(faNum("انتخاب‌شده: ${given.size}"), style = MaterialTheme.typography.labelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        t.options.forEach { o ->
                            val on = o in given
                            Row(Modifier.toggleable(on, enabled = !submitted, role = Role.Checkbox) { answers[item.id] = if (on) given - o else given + o },
                                verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = on, onCheckedChange = null, enabled = !submitted)
                                Text(o, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                            }
                        }
                    }
                }
            }
            if (submitted) {
                val ok = if (t.type in setOf("multiselect", "grid")) given.toSet() == item.answer.toSet()
                    else OsdScoring.score(t.copy(items = listOf(item), scoreTable = emptyList(), points = 1), mapOf(item.id to given)) == 1
                val right = if (t.type in setOf("multiselect", "grid")) item.answer.joinToString(" · ") else item.answer.first()
                Text(if (ok) "✔" else "✘ پاسخ درست: $right", color = if (ok) Ok else Bad,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** plays the whole recording (all texts, two voices for A/B) — at most `plays` times, as in the exam */
@Composable
private fun ListeningPlayer(t: OsdTask) {
    val c = LocalContext.current.container
    var plays by rememberSaveable(t.id) { mutableIntStateOf(0) }
    var examSpeed by rememberSaveable { mutableStateOf(true) }
    val speaking by c.speech.speaking.collectAsState()
    val playing = speaking?.key?.startsWith("osd-${t.id}-audio") == true
    Button(onClick = {
        plays++
        val lines = mutableListOf<Pair<String, VoiceRole>>()
        val pauses = mutableMapOf<Int, Long>()
        t.texts.forEachIndexed { i, tx ->
            // real recordings leave a few seconds between the texts to look at the next item
            if (i > 0) pauses[lines.size] = 4000L
            tx.label.takeIf { it.isNotBlank() }?.substringBefore(" (")?.let { lines += "$it." to VoiceRole.PRIMARY }
            tx.body.split("\n").filter { it.isNotBlank() }.forEach { l ->
                lines += when {
                    l.startsWith("A: ") -> l.removePrefix("A: ") to VoiceRole.PRIMARY
                    l.startsWith("B: ") -> l.removePrefix("B: ") to VoiceRole.SECONDARY
                    else -> l to if (i % 2 == 0) VoiceRole.SECONDARY else VoiceRole.PRIMARY
                }
            }
        }
        c.speech.speakSequence(lines, "osd-${t.id}-audio", rate = if (examSpeed) 1.0f else null, pauses = pauses)
    }, enabled = plays < t.plays && !playing) { Text(faNum("▶ پخش (${plays}/${t.plays})" + if (t.plays == 1) " — فقط یک بار!" else "")) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Switch(examSpeed, { examSpeed = it }, enabled = !playing)
        Text(if (examSpeed) "  سرعت واقعی آزمون (۱×، با مکث بین متن‌ها)" else "  سرعت تنظیمات من (برای تمرین)",
            style = MaterialTheme.typography.labelSmall)
    }
    if (playing) Text("در حال پخش … مثل جلسهٔ آزمون، هم‌زمان پاسخ‌ها را علامت بزنید.", style = MaterialTheme.typography.labelSmall)
}

/** writing / speaking: answer (typed or spoken), grammar check, then AI examiner or self-assessment on the rubric */
@Composable
private fun RubricTask(exam: OsdExam, t: OsdTask, onScored: (Int) -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(t.id) { mutableStateOf("") }
    var issues by remember(t.id) { mutableStateOf<List<GrammarIssue>?>(null) }
    var checked by remember(t.id) { mutableStateOf(false) }
    var verdict by remember(t.id) { mutableStateOf<OsdScoring.ExaminerVerdict?>(null) }
    var busy by remember(t.id) { mutableStateOf(false) }
    var aiError by remember(t.id) { mutableStateOf<String?>(null) }
    var scored by remember(t.id) { mutableStateOf<Int?>(null) }
    val given = remember(t.id) { mutableStateMapOf<Int, Float>() }

    t.prompts.forEach { GermanText("▪ $it", key = "osd-${t.id}-p-$it", style = MaterialTheme.typography.bodyMedium) }
    if (t.type == "speak") Text("با 🎤 صحبت کنید؛ متن گفته‌شده اینجا جمع می‌شود. (برای نقش‌آفرینی زنده از «همراه گفت‌وگو» در درس‌ها هم استفاده کنید.)",
        style = MaterialTheme.typography.bodySmall)
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(text, { text = it }, Modifier.weight(1f), minLines = if (t.type == "email") 6 else 4,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr))
        MicButton(onHeard = { text = (text + " " + it.first().replaceFirstChar { ch -> ch.uppercase() } + ".").trim() }, onError = { aiError = it })
    }
    val words = OsdScoring.wordCount(text)
    if (t.minWords > 0) Text(faNum("$words کلمه (هدف: حدود ${t.minWords})"), color = if (words >= t.minWords * 8 / 10) Ok else Warn, style = MaterialTheme.typography.labelSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { scope.launch { issues = c.ai.grammar?.check(text); checked = true } }, enabled = text.isNotBlank()) { Text("بررسی دستوری") }
        if (c.ai.canConverse) Button(enabled = text.isNotBlank() && !busy, onClick = {
            busy = true; aiError = null
            scope.launch {
                val reply = c.ai.llm?.complete(OsdScoring.examinerPrompt(t, exam.level), listOf(ChatMessage(ChatMessage.Role.USER, text)), 900)
                verdict = reply?.let { OsdScoring.parseExaminer(t, it) }
                if (verdict == null) aiError = "پاسخ ممتحن قابل استفاده نبود (اتصال یا کلید را بررسی کنید). خودارزیابی کنید."
                else verdict!!.points.forEachIndexed { i, p -> given[i] = p.toFloat() }
                busy = false
            }
        }) { Text(if (busy) "ممتحن در حال ارزیابی…" else "ارزیابی ممتحن (AI)") }
    }
    aiError?.let { Text(it, color = Warn, style = MaterialTheme.typography.bodySmall) }
    if (checked) when (val list = issues) {
        null -> Text("بررسی آنلاین در دسترس نیست.", color = Warn)
        else -> if (list.isEmpty()) Text("✔ خطای دستوری پیدا نشد.", color = Ok) else list.forEach { i ->
            val bad = text.substring(i.offset.coerceIn(0, text.length), (i.offset + i.length).coerceIn(0, text.length))
            Text("• «$bad»: ${i.message}" + (if (i.replacements.isNotEmpty()) " → ${i.replacements.take(3).joinToString(" / ")}" else ""), color = Bad,
                style = MaterialTheme.typography.bodySmall)
        }
    }
    verdict?.let { v ->
        if (v.commentFa.isNotBlank()) Text(faNum("ممتحن: ${v.commentFa}"), style = MaterialTheme.typography.bodyMedium)
        if (v.corrected.isNotBlank()) { Text("متن اصلاح‌شده:", style = MaterialTheme.typography.labelLarge); GermanText(v.corrected, key = "osd-${t.id}-corr") }
    }
    Text(if (verdict != null) "امتیاز معیارها (پیشنهاد ممتحن؛ قابل اصلاح):" else "نمره‌دهی با معیارها (صادقانه، مثل ممتحن سخت‌گیر):",
        style = MaterialTheme.typography.labelLarge)
    t.rubric.forEachIndexed { i, r ->
        val v = given[i] ?: 0f
        Text("${r.nameFa} (${r.name}): ${v.toInt()} / ${r.max}", style = MaterialTheme.typography.bodySmall)
        if (r.descriptionFa.isNotBlank()) Text(r.descriptionFa, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(v, { given[i] = it }, valueRange = 0f..r.max.toFloat(), steps = (r.max - 1).coerceAtLeast(0))
    }
    if (t.approximate) Text("معیارها و تقسیم امتیاز این تکلیف تقریبی‌اند (جزئیات ارزیابی ÖSD عمومی نیست).", style = MaterialTheme.typography.labelSmall, color = Warn)
    val pts = OsdScoring.scaleRubric(t, t.rubric.indices.map { (given[it] ?: 0f).toInt() })
    Button(onClick = { scored = pts; onScored(pts) }, enabled = text.isNotBlank() || t.type == "speak") {
        Text(faNum("ثبت نمره ($pts از ${t.points})" + if (t.minPoints > 0) " — حداقل ${t.minPoints}" else ""))
    }
    if (scored != null && t.model.isNotBlank()) {
        Text("نمونهٔ پاسخ خوب:", style = MaterialTheme.typography.labelLarge)
        t.model.split("\n").forEachIndexed { j, l -> GermanText(l, key = "osd-${t.id}-m$j") }
    }
}
