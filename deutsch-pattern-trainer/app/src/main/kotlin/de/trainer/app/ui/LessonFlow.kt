package de.trainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.Screen
import de.trainer.app.container
import de.trainer.core.practice.ExerciseGuide
import de.trainer.core.practice.LessonPart
import de.trainer.core.practice.LessonSection
import de.trainer.core.practice.LessonStep
import de.trainer.core.practice.PracticeItem
import kotlinx.coroutines.launch

/*
 * A lesson in three levels, each saying what to do next:
 *   overview (6 sections + "continue")  ->  section (what / how + its parts)  ->  part (guide -> exercise -> result -> next)
 */

val InfoBg = Color(0xFFE8EEF8)

fun sectionsOf(course: Course, lessonId: String): List<LessonSection> = course.sections(lessonId)

/** Persian digits for numbers shown to the learner */
fun Int.fa(): String = toString().map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

@Composable
private fun doneParts(lessonId: String): Map<String, Int> {
    val c = LocalContext.current.container
    val done by remember(lessonId) { c.lessonParts.of(lessonId) }.collectAsState(initial = emptyMap())
    return done
}

// ---------------------------------------------------------------- overview

@Composable
fun LessonOverviewScreen(course: Course, lessonId: String, go: (Screen) -> Unit) {
    val lesson = course.index.lessonsById[lessonId] ?: return
    val secs = remember(lessonId) { course.sections(lessonId) }
    val done = doneParts(lessonId)
    val parts = secs.flatMap { it.parts }
    val sectionsDone = secs.count { s -> s.parts.all { it.key in done } }
    val next = parts.firstOrNull { it.key !in done }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Brand)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ترم ${lesson.termId} · درس ${lesson.number.fa()} · سطح ${lesson.cefr}", color = Color.White.copy(alpha = .85f),
                    style = MaterialTheme.typography.labelLarge)
                Text(lesson.title.fa, color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Text(lesson.title.de, color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { parts.count { it.key in done } / parts.size.coerceAtLeast(1).toFloat() },
                    modifier = Modifier.fillMaxWidth().height(6.dp), color = Color.White, trackColor = Color.White.copy(alpha = .3f))
                Text("${sectionsDone.fa()} از ${secs.size.fa()} بخش کامل شده · کل درس حدود ${parts.sumOf { it.minutes }.fa()} دقیقه",
                    color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (next != null) {
            Button(onClick = { go(Screen.LessonPart(lessonId, next.key)) }, Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (done.isEmpty()) "▶  شروع درس" else "▶  ادامه: ${next.titleFa}", style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Text("✔ همهٔ بخش‌ها را انجام داده‌اید. برای مرور، هر بخش را دوباره باز کنید.", color = Ok)
        }
        secs.forEachIndexed { i, s ->
            val n = s.parts.count { it.key in done }
            StepRow(
                number = i + 1, done = n == s.parts.size, current = next != null && next in s.parts,
                title = "", head = { SectionTitle(s, MaterialTheme.typography.titleMedium) }, subtitle = s.subtitle, subtitleGerman = s.subtitleIsGerman,
                meta = buildString {
                    append(if (s.parts.size > 1) "${s.parts.size.fa()} قسمت · " else "")
                    append("حدود ${s.parts.sumOf { it.minutes }.fa()} دقیقه")
                    if (n in 1 until s.parts.size) append(" · ${n.fa()} از ${s.parts.size.fa()} انجام شد")
                },
            ) { go(Screen.LessonSection(lessonId, s.key)) }
        }
    }
}

/** one row of a numbered list: circle (number / ✔), title, one line of explanation, small meta line */
@Composable
private fun StepRow(number: Int, done: Boolean, current: Boolean, title: String, subtitle: String, meta: String,
                    subtitleGerman: Boolean = false, head: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (current) InfoBg else MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(if (done) Ok else if (current) Brand else Color(0xFFB0BEC5), CircleShape),
                contentAlignment = Alignment.Center) {
                Text(if (done) "✔" else number.fa(), color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (head != null) head() else Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotBlank()) {
                    if (subtitleGerman) FormulaChips(subtitle, compact = true)
                    else FaText(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(meta, style = MaterialTheme.typography.labelMedium, color = if (done) Ok else Brand)
            }
            Text("‹", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- section

@Composable
fun LessonSectionScreen(course: Course, lessonId: String, sectionKey: String, go: (Screen) -> Unit, replace: (Screen) -> Unit) {
    val secs = remember(lessonId) { course.sections(lessonId) }
    val i = secs.indexOfFirst { it.key == sectionKey }.takeIf { it >= 0 } ?: return
    val s = secs[i]
    val done = doneParts(lessonId)
    val next = s.parts.firstOrNull { it.key !in done }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("بخش ${(i + 1).fa()} از ${secs.size.fa()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionTitle(s, MaterialTheme.typography.headlineSmall, Brand)
        if (s.subtitleIsGerman && s.subtitle.isNotBlank()) FormulaChips(s.subtitle)
        Spacer(Modifier.height(4.dp))
        s.parts.forEachIndexed { j, p ->
            val pct = done[p.key]
            StepRow(
                number = j + 1, done = pct != null, current = p == next, title = p.titleFa, subtitle = aboutOf(p),
                meta = buildString {
                    if (p.questions > 0) append("${p.questions.fa()} سؤال · ")
                    append("حدود ${p.minutes.fa()} دقیقه")
                    if (pct != null) append(if (p.isExercise) " · ✔ انجام شد (${pct.fa()}٪)" else " · ✔ انجام شد")
                },
            ) { go(Screen.LessonPart(lessonId, p.key)) }
        }
        Spacer(Modifier.height(4.dp))
        if (next != null) Button(onClick = { go(Screen.LessonPart(lessonId, next.key)) }, Modifier.fillMaxWidth()) {
            Text("▶  ${if (next == s.parts.first()) "شروع" else "ادامه"}: ${next.titleFa}")
        }
        secs.getOrNull(i + 1)?.let { n ->
            OutlinedButton(onClick = { replace(Screen.LessonSection(lessonId, n.key)) }, Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("بخش بعد", style = MaterialTheme.typography.labelMedium)
                    SectionTitle(n, MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** "what is this" + numbered "how" */
@Composable
private fun WhatHowCard(what: String, how: List<String>, whatTitle: String = "در این بخش", howTitle: String = "چطور پیش بروم؟") {
    Column(Modifier.fillMaxWidth().background(InfoBg, RoundedCornerShape(12.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(whatTitle, style = MaterialTheme.typography.labelLarge, color = Brand)
        FaText(what, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(4.dp))
        Text(howTitle, style = MaterialTheme.typography.labelLarge, color = Brand)
        how.forEachIndexed { k, h -> FaText("${(k + 1).fa()}. $h", style = MaterialTheme.typography.bodyMedium) }
    }
}

/** one line about a part, for the list */
private fun aboutOf(p: LessonPart): String = p.guide?.whatFa ?: when (p.step) {
    is LessonStep.Teach -> "قالب جمله، مثال‌ها را بشنوید و با میکروفون تکرار کنید."
    is LessonStep.Intro -> ""
    is LessonStep.Vocabulary -> "کارت‌های واژه: بشنوید، معنی را حدس بزنید، کارت را برگردانید."
    is LessonStep.Patterns -> "فرمول هر الگو، مثال‌ها و تکرار با صدا."
    is LessonStep.Summary -> "قاعده‌ها به زبان ساده، با جدول. اگر الگو را بلدید، می‌توانید رد شوید."
    is LessonStep.Dialogues -> "گفت‌وگو جمله‌به‌جمله مثل چت؛ بعد نقش یک نفر را خودتان بازی کنید."
    is LessonStep.ReadingListening -> "یک متن و یک فایل صوتی، بعد چند پرسش کوتاه."
    is LessonStep.Production -> "چند جملهٔ خودتان را بنویسید یا بگویید؛ برنامه بررسی می‌کند."
    else -> ""
}

// ---------------------------------------------------------------- part

@Composable
fun LessonPartScreen(
    course: Course, lessonId: String, partKey: String,
    go: (Screen) -> Unit, replace: (Screen) -> Unit, backToLesson: () -> Unit, openLesson: (String) -> Unit,
) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val secs = remember(lessonId) { course.sections(lessonId) }
    val flat = remember(secs) { secs.flatMap { s -> s.parts.map { s to it } } }
    val idx = flat.indexOfFirst { it.second.key == partKey }.takeIf { it >= 0 } ?: return
    val (sec, part) = flat[idx]
    val next = flat.getOrNull(idx + 1)?.second
    val scroll = rememberScrollState()
    LaunchedEffect(partKey) { scroll.scrollTo(0) }

    fun markDone(pct: Int) { scope.launch { c.lessonParts.done(lessonId, part.key, pct) } }
    fun goNext() { if (next != null) replace(Screen.LessonPart(lessonId, next.key)) else backToLesson() }
    val nextLabel = next?.let { n ->
        val nextSec = flat.first { it.second == n }.first
        if (nextSec == sec) "بعدی: ${n.titleFa}" else "بعدی: بخش ${(secs.indexOf(nextSec) + 1).fa()}"
    }
        ?: "بازگشت به فهرست درس"

    Column(Modifier.verticalScroll(scroll).padding(12.dp)) {
        SectionTitle(sec, MaterialTheme.typography.labelLarge, MaterialTheme.colorScheme.onSurfaceVariant)
        Text("قسمت ${(sec.parts.indexOf(part) + 1).fa()} از ${sec.parts.size.fa()}",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(part.titleFa, style = MaterialTheme.typography.headlineSmall, color = Brand)
        Spacer(Modifier.height(6.dp))
        when (val st = part.step) {
            is LessonStep.Drill -> ExercisePart(course, part.key, part.guide!!, st.items, scroll, ::markDone, nextLabel, ::goNext, backToLesson)
            is LessonStep.ReadingListening -> {
                ReadingContent(st)
                if (st.items.isEmpty()) FinishBar(nextLabel) { markDone(100); goNext() }
                else {
                    Spacer(Modifier.height(8.dp))
                    Text("پرسش‌ها", style = MaterialTheme.typography.titleLarge, color = Brand)
                    ExercisePart(course, part.key, ExerciseGuide.forDrill("reading", st.items), st.items, scroll, ::markDone, nextLabel, ::goNext, backToLesson)
                }
            }
            is LessonStep.MasteryTest -> {
                part.guide?.let { WhatHowCard(it.whatFa, it.howFa, "این آزمون چیست؟", "چطور؟") }
                Spacer(Modifier.height(8.dp))
                MasteryStep(course, st, onResult = { pct -> markDone(pct) }, onOpenLesson = openLesson)
            }
            is LessonStep.Teach -> TeachFlow(course, st, nextLabel) { markDone(100); goNext() }
            is LessonStep.Vocabulary -> {
                var list by rememberSaveable(partKey) { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (list) OutlinedButton(onClick = { list = false }) { Text("🃏 کارت‌ها") } else Button(onClick = {}) { Text("🃏 کارت‌ها") }
                    if (list) Button(onClick = {}) { Text("📋 فهرست کامل") } else OutlinedButton(onClick = { list = true }) { Text("📋 فهرست کامل") }
                }
                Spacer(Modifier.height(8.dp))
                if (list) VocabularyStep(st.words) else VocabCards(st.words) { markDone(100) }
                FinishBar(nextLabel) { markDone(100); goNext() }
            }
            else -> {
                when (st) {
                    is LessonStep.Intro -> IntroStep(st.lesson)
                    is LessonStep.Patterns -> { PatternsStep(st.lesson); LessonBankPatterns(course, st.lesson, go) }
                    is LessonStep.Summary -> SummaryStep(st.lesson)
                    is LessonStep.Dialogues -> { st.lesson.dialogues.forEach { DialogueChat(course, it) }; PartnerChat(course, st.lesson) }
                    is LessonStep.Production -> ProductionStep(st.lesson)
                    else -> {}
                }
                FinishBar(nextLabel) { markDone(100); goNext() }
            }
        }
    }
}

@Composable
private fun FinishBar(nextLabel: String, onDone: () -> Unit) {
    Spacer(Modifier.height(12.dp))
    Button(onClick = onDone, Modifier.fillMaxWidth().height(52.dp)) {
        Text("✔  این قسمت تمام شد — $nextLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** exercise: 1) what + how + worked example  2) the questions  3) result and where to go next */
@Composable
private fun ExercisePart(
    course: Course, partKey: String, guide: ExerciseGuide, items: List<PracticeItem>, scroll: androidx.compose.foundation.ScrollState,
    onFinished: (Int) -> Unit, nextLabel: String, onNext: () -> Unit, onBack: () -> Unit,
) {
    var stage by rememberSaveable(partKey) { mutableIntStateOf(0) }   // 0 guide · 1 questions · 2 result
    var run by rememberSaveable(partKey) { mutableIntStateOf(0) }
    var pct by rememberSaveable(partKey) { mutableIntStateOf(0) }
    LaunchedEffect(stage) { scroll.scrollTo(0) }
    when (stage) {
        0 -> {
            GuideCard(guide)
            Spacer(Modifier.height(10.dp))
            Button(onClick = { stage = 1 }, Modifier.fillMaxWidth().height(52.dp)) {
                Text("▶  شروع تمرین (${items.size.fa()} سؤال)", style = MaterialTheme.typography.titleMedium)
            }
        }
        1 -> key(run) {
            TextButton(onClick = { stage = 0 }) { Text("ⓘ دوباره دیدن توضیح و مثال") }
            DrillSession(course, items) { p -> pct = p; onFinished(p); stage = 2 }
        }
        else -> {
            SectionCard {
                Text(when { pct >= 90 -> "★★★"; pct >= 70 -> "★★☆"; else -> "★☆☆" }, style = MaterialTheme.typography.displaySmall,
                    color = Color(0xFFF2A900), modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(if (pct >= 90) "عالی! این تمرین تمام شد" else "✔ این تمرین تمام شد", style = MaterialTheme.typography.titleLarge, color = Ok)
                Text("درست در بار اول: ${pct.fa()}٪", style = MaterialTheme.typography.titleMedium)
                Text(if (pct >= 80) "عالی! آماده‌اید برای قسمت بعد."
                    else "پیشنهاد: یک بار دیگر تکرار کنید تا بالای ۸۰٪ بیاورید. اشتباه‌ها در «دفتر خطا» هم ذخیره شدند.",
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Button(onClick = onNext, Modifier.fillMaxWidth()) { Text(nextLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                OutlinedButton(onClick = { run++; stage = 1 }, Modifier.fillMaxWidth()) { Text("تکرار این تمرین") }
                TextButton(onClick = onBack, Modifier.fillMaxWidth()) { Text("بازگشت به فهرست درس") }
            }
        }
    }
}

/** what the exercise is, how to do it, and one question solved from its own items */
@Composable
fun GuideCard(g: ExerciseGuide) {
    WhatHowCard(g.whatFa, g.howFa, "این تمرین چیست؟", "چطور انجام دهم؟")
    g.example?.let { e ->
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().background(OkBg, RoundedCornerShape(12.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("مثال حل‌شده", style = MaterialTheme.typography.labelLarge, color = Ok)
            FaText("📝 ${e.instructionFa}", style = MaterialTheme.typography.bodyMedium)
            e.taskFa?.let { FaText("دستور: ${de.trainer.core.practice.cleanFa(it)}", style = MaterialTheme.typography.titleSmall, color = Brand) }
            LabelledLine(e.promptLabelFa ?: "سؤال:", e.prompt)
            e.cue?.let { LabelledLine(e.cueLabelFa, it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("پاسخ:  ", style = MaterialTheme.typography.labelLarge, color = Ok)
                GermanText(e.answer, key = "guide-${e.answer}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun LabelledLine(label: String, value: String) {
    val fa = value.any { it in '\u0600'..'\u06FF' }
    val de = value.any { it in 'A'..'Z' || it in 'a'..'z' }
    if (fa && de) Column {   // German with a Persian note: label, German line, note line
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        DeText(value, key = "ll-$label-$value", style = MaterialTheme.typography.titleMedium, showIcon = false)
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label  ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (fa) Text(value, style = MaterialTheme.typography.titleMedium)
        else GermanText(value, key = "ll-$label-$value", style = MaterialTheme.typography.titleMedium, showIcon = false)
    }
}

/** "🧩 <title>" with a German title laid out left to right, and a separate «مرور» badge for review sections */
@Composable
internal fun SectionTitle(s: LessonSection, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified) {
    val german = s.titleFa.none { it.isLetter() && it in '\u0600'..'\u06FF' }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(s.icon + "  ", style = style, color = color)
        Text(if (german) de.trainer.core.practice.deNorm(s.titleFa) else s.titleFa, style = if (german) style.copy(textDirection = TextDirection.Ltr) else style, color = color,
            modifier = Modifier.weight(1f, fill = false))
        if (s.isReview) {
            Spacer(Modifier.width(8.dp))
            Text("مرور", style = MaterialTheme.typography.labelSmall, color = Color.White,
                modifier = Modifier.background(Color(0xFF78909C), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
        }
    }
}
