package de.trainer.app.ui

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import de.trainer.core.content.Lesson
import de.trainer.core.content.Pattern
import de.trainer.core.practice.LessonStep
import de.trainer.core.practice.ProductionEvaluator
import de.trainer.core.practice.ProductionReport
import kotlinx.coroutines.launch

@Composable
fun LessonScreen(course: Course, lessonId: String, go: (de.trainer.app.Screen) -> Unit, onOpenLesson: (String) -> Unit) {
    val lesson = course.index.lessonsById[lessonId] ?: return
    val c = LocalContext.current.container
    val steps = remember(lessonId) { course.planner.plan(lesson) }
    var stepIndex by rememberSaveable(lessonId) { mutableIntStateOf(0) }
    val step = steps[stepIndex]
    val scroll = rememberScrollState()
    LaunchedEffect(stepIndex) { scroll.scrollTo(0); c.progress.stepReached(lessonId, stepIndex) }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, s ->
                FilterChip(selected = i == stepIndex, onClick = { stepIndex = i }, label = { Text("${i + 1}. ${s.titleFa}") })
            }
        }
        Column(Modifier.verticalScroll(scroll).padding(12.dp)) {
            Text("${lesson.termId} · درس ${lesson.number}", style = MaterialTheme.typography.labelLarge)
            GermanText(lesson.title.de, style = MaterialTheme.typography.headlineSmall)
            Text(lesson.title.fa, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(step.titleFa, style = MaterialTheme.typography.titleLarge, color = Brand)
            when (step) {
                is LessonStep.Intro -> { IntroStep(step.lesson); LessonBankPatterns(course, step.lesson, go) }
                is LessonStep.Vocabulary -> VocabularyStep(step.words)
                is LessonStep.Patterns -> PatternsStep(step.lesson)
                is LessonStep.Drill -> DrillSession(course, step.items) { }
                is LessonStep.Dialogues -> { DialoguesStep(course, step.lesson); PartnerChat(course, step.lesson) }
                is LessonStep.ReadingListening -> ReadingStep(course, step)
                is LessonStep.Production -> ProductionStep(step.lesson)
                is LessonStep.Summary -> SummaryStep(step.lesson)
                is LessonStep.MasteryTest -> MasteryStep(course, step, onOpenLesson)
            }
            Spacer(Modifier.height(12.dp))
            Row {
                if (stepIndex > 0) OutlinedButton(onClick = { stepIndex-- }) { Text("مرحلهٔ قبل") }
                Spacer(Modifier.width(8.dp))
                if (stepIndex < steps.lastIndex) Button(onClick = { stepIndex++ }) { Text("مرحلهٔ بعد: ${steps[stepIndex + 1].titleFa}") }
            }
        }
    }
}

/** the structures (bank patterns) this lesson introduces, with the learner's mastery */
@Composable
private fun LessonBankPatterns(course: Course, lesson: Lesson, go: (de.trainer.app.Screen) -> Unit) {
    val list = course.bank.ofLesson(lesson.id)
    if (list.isEmpty()) return
    val prog by LocalContext.current.container.patternProgress.collectAsState()
    SectionCard("ساختارهای جدید این درس (${list.size})") {
        Text("هر کدام را لمس کنید تا جزئیات و وضعیت تسلط‌تان را ببینید.", style = MaterialTheme.typography.bodySmall)
        list.forEach { p -> PatternRow(course, p, prog[p.id]) { go(de.trainer.app.Screen.PatternDetail(p.id)) } }
    }
}

/** the lesson's new words: headword (tap = hear), plural, Persian, German definition, example; Austrian words marked */
@Composable
private fun VocabularyStep(words: List<de.trainer.core.content.VocabEntry>) {
    Text("${words.size} واژهٔ تازه. هر واژه و مثالش را لمس کنید و بلند تکرار کنید؛ اسم‌ها را همیشه با آرتیکل یاد بگیرید. " +
        "تمرین واژه‌ها بعد از الگوها می‌آید و هر واژه پس از قبولی درس وارد مرور فاصله‌دار می‌شود.", style = MaterialTheme.typography.bodySmall)
    words.forEach { v ->
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GermanText(v.headword, key = "voc-${v.id}", style = MaterialTheme.typography.titleMedium)
                if (v.variety == "AT") Text("  🇦🇹 اتریشی", color = Brand, style = MaterialTheme.typography.labelMedium)
            }
            val forms = listOfNotNull(
                v.plural?.takeIf { v.isNoun && it.isNotBlank() && it != "—" }?.let { "جمع: die $it" },
                v.participleII?.let { "${v.present3sg ?: ""} · ${v.preterite ?: ""} · ${if (v.auxiliary == "sein") "ist" else "hat"} $it" },
                v.comparative?.let { "$it · ${v.superlative ?: ""}" },
                v.standardDe?.let { "در آلمان: $it" },
            )
            Text(v.glossFa + if (forms.isNotEmpty()) "   (" + forms.joinToString(" · ") + ")" else "", style = MaterialTheme.typography.bodyMedium)
            if (v.definitionDe.isNotBlank()) GermanText(v.definitionDe, key = "voc-${v.id}-d", style = MaterialTheme.typography.bodySmall, showIcon = false)
            if (v.example.de.isNotBlank()) BilingualLine(v.example.de, v.example.fa, key = "voc-${v.id}-e")
            v.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

internal fun skillIcon(skill: String) = when (skill) {
    "Hören" -> "🎧"; "Lesen" -> "📖"; "Schreiben" -> "✍️"; "Sprechen" -> "🗣️"; else -> "💬"
}

@Composable
private fun IntroStep(lesson: Lesson) {
    SectionCard("هدف‌های این درس") { lesson.goalsFa.forEach { Text("• " + stripMarkup(it)) } }
    if (lesson.canDo.isNotEmpty()) SectionCard("بعد از این درس می‌توانم … (چارچوب اروپایی ${lesson.cefr})") {
        lesson.canDo.forEach { c ->
            Text("${skillIcon(c.skill)} ${c.fa}", style = MaterialTheme.typography.bodyMedium)
            GermanText(c.de, key = "cando-${lesson.id}-${c.de.hashCode()}", style = MaterialTheme.typography.bodySmall, showIcon = false)
        }
    }
    lesson.preknowledge?.let { pk ->
        SectionCard("پیش‌نیاز") { Text(stripMarkup(pk.grammarFa)); Text(stripMarkup(pk.vocabFa)) }
    }
    lesson.discovery?.let { d ->
        SectionCard("کشف: اول گوش کنید") {
            Text(stripMarkup(d.introFa))
            d.examples.forEach { BilingualLine(it.de, it.fa) }
            d.questionsFa.forEach { Text("❓ " + stripMarkup(it), style = MaterialTheme.typography.bodyMedium) }
        }
    }
    lesson.vocabulary?.chunks?.takeIf { it.isNotEmpty() }?.let { chunks ->
        SectionCard("عبارت‌های آماده (Chunks)") { chunks.forEach { BilingualLine(it.de, it.fa) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PatternsStep(lesson: Lesson) {
    val c = LocalContext.current.container
    lesson.patterns.forEach { p ->
        SectionCard(p.title.ifBlank { p.id }) {
            AssistChip(onClick = {}, label = { Text(p.modeLabelFa.ifBlank { if (p.isNew) "جدید" else "مرور" }) })
            Text(p.formula, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr), color = Brand)
            Text(stripMarkup(p.usageFa), style = MaterialTheme.typography.bodyMedium)
            HorizontalDivider()
            p.examples.forEachIndexed { i, e -> BilingualLine(e.de, e.fa, key = "${p.id}-ex$i") }
            OutlinedButton(onClick = {
                c.speech.speakSequence(p.examples.map { it.de to VoiceRole.PRIMARY }, "${p.id}-all")
            }) { Text("▶ پخش همهٔ مثال‌ها (برای تکرار همراه صدا)") }
            if (p.slots.isNotEmpty()) {
                Text("جای خالی‌ها و کلمه‌های قابل جایگزینی:", style = MaterialTheme.typography.labelLarge)
                p.slots.forEach { s ->
                    Text(s.name, style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        s.fillers.forEach { f -> GermanText(f, key = "${p.id}-${s.name}-$f", showIcon = false) }
                    }
                }
            }
            if (p.constraintsFa.isNotBlank()) Text("⚠ " + stripMarkup(p.constraintsFa), style = MaterialTheme.typography.bodySmall, color = Warn)
            ShadowingRow(p)
        }
    }
}

/** Shadowing: hear an example, say it, the recognizer checks it. */
@Composable
private fun ShadowingRow(p: Pattern) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var idx by remember(p.id) { mutableIntStateOf(0) }
    var feedback by remember(p.id) { mutableStateOf<String?>(null) }
    val ex = p.examples.getOrNull(idx) ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("تکرار با صدا (${idx + 1}/${p.examples.size}): ", style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = { c.speech.speak(ex.de, "shadow-${p.id}-$idx") }) { Text("🔊") }
        MicButton(onHeard = { heard ->
            scope.launch {
                val course = c.course.await()
                val r = heard.map { course.checker.compareSentence(ex.de, it) }.minBy { it.issues.size }
                feedback = if (r.isCorrect) "✔ عالی! «${heard.first()}»" else "✘ شنیده شد: «${heard.first()}» — " + r.issues.joinToString("، ") { it.explainFa() }
                if (r.isCorrect && idx < p.examples.lastIndex) idx++
            }
        }, onError = { feedback = it })
    }
    feedback?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun DialoguesStep(course: Course, lesson: Lesson) {
    val c = LocalContext.current.container
    lesson.dialogues.forEach { d ->
        SectionCard(stripMarkup(d.sceneFa)) {
            if (d.goalFa.isNotBlank()) Text("هدف: " + stripMarkup(d.goalFa), style = MaterialTheme.typography.bodySmall)
            val speakers = d.lines.map { it.speaker }.distinct()
            fun role(s: String) = if (speakers.indexOf(s) % 2 == 0) VoiceRole.PRIMARY else VoiceRole.SECONDARY
            OutlinedButton(onClick = { c.speech.speakSequence(d.lines.map { it.de to role(it.speaker) }, d.id) }) { Text("▶ پخش کامل گفت‌وگو") }
            d.lines.forEachIndexed { i, l -> BilingualLine(l.de, l.fa, key = "${d.id}#$i", role = role(l.speaker), prefix = l.speaker) }
            RolePlay(course, d.id, d.lines.map { it.speaker to it.de }, speakers)
        }
    }
}

/** Role play: the app speaks the other role, the learner speaks theirs; each line is checked. */
@Composable
private fun RolePlay(course: Course, id: String, lines: List<Pair<String, String>>, speakers: List<String>) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var myRole by remember(id) { mutableStateOf<String?>(null) }
    var pos by remember(id) { mutableIntStateOf(0) }
    var note by remember(id) { mutableStateOf<String?>(null) }
    if (myRole == null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("نقش‌آفرینی: نقش من ", style = MaterialTheme.typography.labelLarge)
            speakers.forEach { s -> TextButton(onClick = { myRole = s; pos = 0; note = null }) { Text(s) } }
        }
        return
    }
    fun advance() {
        scope.launch {
            while (pos < lines.size && lines[pos].first != myRole) {
                c.speech.speakAndWait(lines[pos].second, "$id-rp-$pos", VoiceRole.SECONDARY); pos++
            }
        }
    }
    LaunchedEffect(myRole) { advance() }
    if (pos >= lines.size) {
        Text("✔ نقش‌آفرینی تمام شد.", color = Ok)
        TextButton(onClick = { myRole = null }) { Text("دوباره") }
        return
    }
    val (speaker, target) = lines[pos]
    if (speaker == myRole) {
        Text("نوبت شما (${speaker}) — بگویید:", style = MaterialTheme.typography.labelLarge)
        GermanText(target, key = "$id-rp-target-$pos")
        Row(verticalAlignment = Alignment.CenterVertically) {
            MicButton(onHeard = { heard ->
                val r = heard.map { course.checker.compareSentence(target, it) }.minBy { it.issues.size }
                note = if (r.isCorrect) "✔ «${heard.first()}»" else "✘ «${heard.first()}» — " + r.issues.joinToString("، ") { it.explainFa() }
                if (r.isCorrect) { pos++; advance() }
            }, onError = { note = it })
            TextButton(onClick = { pos++; advance() }) { Text("رد شدن") }
        }
    }
    note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun ReadingStep(course: Course, step: LessonStep.ReadingListening) {
    val c = LocalContext.current.container
    val lesson = step.lesson
    lesson.reading?.let { r ->
        SectionCard("خواندن: ${r.title}") { r.paragraphs.forEachIndexed { i, p -> GermanText(p, key = "${r.id}-p$i", style = MaterialTheme.typography.bodyLarge) } }
    }
    lesson.listening?.let { l ->
        var showText by remember(l.id) { mutableStateOf(false) }
        SectionCard("شنیدن: ${l.title}") {
            val speakers = l.script.map { it.speaker }.distinct()
            Button(onClick = { c.speech.speakSequence(l.script.map { it.de to if (speakers.indexOf(it.speaker) % 2 == 0) VoiceRole.PRIMARY else VoiceRole.SECONDARY }, l.id) }) {
                Text("▶ پخش (اول بدون متن گوش کنید)")
            }
            TextButton(onClick = { showText = !showText }) { Text(if (showText) "پنهان‌کردن متن" else "نمایش متن") }
            if (showText) l.script.forEachIndexed { i, s -> BilingualLine(s.de, null, key = "${l.id}#$i", prefix = s.speaker) }
        }
    }
    SectionCard("پرسش‌ها") { DrillSession(course, step.items) { } }
}

@Composable
private fun ProductionStep(lesson: Lesson) {
    val tasks = lesson.exercises.production.map { ProdTask(it.id, it.title, it.promptFa, it.cue, it.minSentences, it.checkCriteriaFa, it.modelAnswers) } +
        lesson.writing.map { ProdTask(it.id, it.title, it.promptFa, "", 3, it.criteria, listOf(it.modelAnswer)) } +
        lesson.speaking.map { ProdTask(it.id, it.title, it.promptFa, "", 2, emptyList(), listOf(it.modelAnswer), speaking = true) }
    tasks.forEach { ProductionCard(lesson, it) }
}

private data class ProdTask(val id: String, val title: String, val promptFa: String, val cue: String, val minSentences: Int,
                            val criteria: List<String>, val models: List<String>, val speaking: Boolean = false)

@Composable
private fun ProductionCard(lesson: Lesson, t: ProdTask) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var text by rememberSaveable(t.id) { mutableStateOf("") }
    var report by remember(t.id) { mutableStateOf<ProductionReport?>(null) }
    var showModel by remember(t.id) { mutableStateOf(false) }
    SectionCard(t.title) {
        Text(stripMarkup(t.promptFa))
        if (t.cue.isNotBlank()) Row { Text("کلمه‌ها: "); GermanText(t.cue, showIcon = false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), minLines = 3,
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                placeholder = { Text(if (t.speaking) "بگویید (میکروفون) یا بنویسید…" else "بنویسید…") })
            MicButton(onHeard = { text = (text + " " + it.first().replaceFirstChar { ch -> ch.uppercase() } + ".").trim() }, onError = {})
        }
        Button(onClick = {
            scope.launch {
                report = ProductionEvaluator(c.ai.grammar).evaluate(text, t.minSentences, lesson.patterns.filter { it.isNew })
            }
        }, enabled = text.isNotBlank()) { Text("بررسی") }
        report?.let { r ->
            Text(if (r.enoughSentences) "✔ تعداد جمله: ${r.sentenceCount}" else "✘ تعداد جمله: ${r.sentenceCount} (حداقل ${r.minSentences})",
                color = if (r.enoughSentences) Ok else Bad)
            if (r.patternsMissing.isNotEmpty()) Text("الگوهایی که هنوز به کار نبرده‌اید: " +
                lesson.patterns.filter { it.id in r.patternsMissing }.joinToString(" · ") { it.formula }, color = Warn)
            when (val issues = r.grammarIssues) {
                null -> Text("بررسی دستوری آنلاین در دسترس نیست (اینترنت). با معیارها و نمونه مقایسه کنید.", color = Warn)
                else -> if (issues.isEmpty()) Text("✔ LanguageTool خطای دستوری پیدا نکرد.", color = Ok) else issues.forEach { i ->
                    val bad = text.substring(i.offset.coerceAtMost(text.length), (i.offset + i.length).coerceAtMost(text.length))
                    Text("• «$bad»: ${i.message}" + (if (i.replacements.isNotEmpty()) " → ${i.replacements.joinToString(" / ")}" else ""), color = Bad)
                }
            }
        }
        if (t.criteria.isNotEmpty()) {
            Text("خودارزیابی:", style = MaterialTheme.typography.labelLarge)
            t.criteria.forEach { Text("☐ " + stripMarkup(it), style = MaterialTheme.typography.bodySmall) }
        }
        TextButton(onClick = { showModel = !showModel }) { Text(if (showModel) "پنهان‌کردن نمونه" else "دیدن پاسخ نمونه") }
        if (showModel) t.models.filter { it.isNotBlank() }.forEach { GermanText(it) }
    }
}

@Composable
private fun SummaryStep(lesson: Lesson) {
    Text("این بخش اختیاری است: الگوها را با تمرین یاد گرفته‌اید؛ اینجا فقط «چرا» را می‌بینید.", style = MaterialTheme.typography.bodySmall)
    lesson.explanations.forEach { e ->
        SectionCard(stripMarkup(e.title)) {
            e.blocks.forEach { b ->
                when (b.type) {
                    "table" -> {
                        if (b.header.isNotEmpty()) Text(b.header.joinToString("  |  "), style = MaterialTheme.typography.labelLarge)
                        b.rows.forEach { row ->
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { cell -> if (cell.any { it in 'ا'..'ی' }) Text(stripMarkup(cell)) else GermanText(stripMarkup(cell), showIcon = false) }
                            }
                        }
                    }
                    "note" -> Text("📝 " + stripMarkup(b.text), style = MaterialTheme.typography.bodyMedium, color = Brand)
                    else -> Text(stripMarkup(b.text))
                }
            }
        }
    }
}

@Composable
private fun MasteryStep(course: Course, step: LessonStep.MasteryTest, onOpenLesson: (String) -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var started by remember(step.lesson.id) { mutableStateOf(false) }
    var result by remember(step.lesson.id) { mutableStateOf<Pair<Int, Boolean>?>(null) }
    step.lesson.mastery?.passCriterionFa?.let { Text("معیار قبولی: " + stripMarkup(it), style = MaterialTheme.typography.bodyMedium) }
    when {
        result != null -> {
            val (pct, passed) = result!!
            SectionCard {
                Text(if (passed) "🎉 قبول شدید: $pct٪" else "هنوز نه: $pct٪ (حداقل ${step.minPercent}٪)", style = MaterialTheme.typography.titleLarge, color = if (passed) Ok else Bad)
                if (passed) {
                    Text("واژه‌ها و الگوهای این درس به برنامهٔ مرور اضافه شدند (فردا اولین مرور).")
                    course.index.nextLesson(step.lesson)?.takeIf { it.isWritten }?.let { n ->
                        Button(onClick = { onOpenLesson(n.id) }) { Text("درس بعد: ${n.title.fa}") }
                    }
                } else {
                    Text("اشتباه‌ها در «دفتر خطا» ثبت شدند. آن‌ها را تمرین کنید و دوباره آزمون دهید.")
                    Button(onClick = { result = null; started = false }) { Text("دوباره") }
                }
            }
        }
        !started -> Button(onClick = { started = true }) { Text("شروع آزمون (${step.items.size} سؤال)") }
        else -> DrillSession(course, step.items, testMode = true) { pct ->
            scope.launch { result = pct to c.progress.masteryResult(step.lesson, pct, step.minPercent) }
        }
    }
}

/** Content uses light markup (`code`, <b>, **bold**); the UI shows plain text. */
fun stripMarkup(s: String): String = s.replace(Regex("<[^>]+>"), "").replace("`", "").replace("**", "")
