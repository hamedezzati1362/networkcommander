package de.trainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import de.trainer.app.Screen
import de.trainer.app.container
import de.trainer.app.data.ProgressRepository
import de.trainer.app.data.UserSettings
import de.trainer.core.practice.faNum
import de.trainer.core.speak.ItemKind
import de.trainer.core.speak.SpeakCourse
import de.trainer.core.speak.SpeakItem
import de.trainer.core.speak.SpeakLesson
import de.trainer.core.speak.Stage
import de.trainer.core.speak.StageKind
import kotlinx.coroutines.launch

/** progress key of a speaking lesson in LessonPartsRepository */
fun speakKey(lessonId: String) = "speak:$lessonId"

private fun SpeakLesson.doneStages(parts: Map<String, Int>): Int = stages.count { parts.containsKey("${speakKey(id)}/${it.key}") }

private fun stageInfo(l: SpeakLesson, s: Stage): String = faNum(when (s.kind) {
    StageKind.WORDS -> "${l.words.size} واژه"
    StageKind.STORY -> "${l.story.lines.size} جمله · ${l.story.questions.size} سؤال شنیداری"
    StageKind.SHADOW -> "${l.shadow.size} جمله"
    StageKind.DRILL -> "${s.drill?.items?.size ?: 0} کارت"
    StageKind.QA -> "${l.qa.size} سؤال"
    StageKind.TRANSLATE -> "${l.translate.size} جمله"
})

private val PART_MINUTES = listOf(8, 14, 8)

/* ----------------------------------------------------------------------------------------------------------
 * Home: today's review, today's lesson, all lessons.
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun HomeScreen(speak: SpeakCourse, go: (Screen) -> Unit) {
    val c = LocalContext.current.container
    val parts by c.lessonParts.all.collectAsState(initial = emptyMap())
    val due by remember { c.progress.dueSpeakCount() }.collectAsState(initial = 0)
    val cards by c.progress.speakCardCount.collectAsState(initial = 0)
    val settings by c.settings.settings.collectAsState(initial = UserSettings())
    val next = speak.lessons.firstOrNull { it.doneStages(parts) < it.stages.size }

    LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        item {
            SectionCard("امروز") {
                val n = minOf(due, ProgressRepository.SPEAK_REVIEW_MAX)
                if (n > 0) {
                    Button(onClick = { go(Screen.SpeakReview) }, Modifier.fillMaxWidth().height(52.dp)) {
                        Text(faNum("🔁  مرور گفتاری: $n کارت"))
                    }
                    FaText(faNum("حدود ${(n + 2) / 3} دقیقه. اول مرور، بعد درس تازه."), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (cards > 0) {
                    Text("✓ مرور گفتاری امروز انجام شده", color = Ok, style = MaterialTheme.typography.bodyMedium)
                }
                if (next != null) TodayLesson(next, next.doneStages(parts)) { go(Screen.SpeakLesson(next.id)) }
                else FaText("🎉 همهٔ درس‌های موجود را تمام کرده‌ای؛ مرور روزانه را ادامه بده.")
            }
        }
        speak.levels().forEach { level ->
            item { Text("درس‌ها · $level", style = MaterialTheme.typography.titleMedium, color = Brand, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)) }
            items(speak.lessons.filter { it.level == level }) { l -> LessonRow(l, l.doneStages(parts)) { go(Screen.SpeakLesson(l.id)) } }
        }
        item {
            SectionCard {
                OutlinedButton(onClick = { go(Screen.OsdList) }, Modifier.fillMaxWidth()) { Text("🎓 آزمون آزمایشی ÖSD (A1 / A2)") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { go(Screen.Voices) }, Modifier.weight(1f)) { Text("🔊 صداها") }
                    OutlinedButton(onClick = { go(Screen.Settings) }, Modifier.weight(1f)) { Text("⚙ تنظیمات") }
                }
                TextButton(onClick = { go(Screen.Archive) }) { Text("درس‌های نسخهٔ قبل (بایگانی)") }
                val lastBackup by c.settings.lastBackupMs.collectAsState(initial = -1L)
                if (lastBackup >= 0 && cards > 0 && System.currentTimeMillis() - lastBackup > 7L * 86_400_000)
                    Text("یادآوری: بیش از یک هفته از آخرین پشتیبان گذشته — تنظیمات ← «ذخیره در فایل».", color = Warn,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { go(Screen.Settings) })
                if (settings.voiceDefault == "system" && !c.installer.isInstalled("thorsten-medium") && !c.installer.isInstalled("kerstin-low"))
                    Text("پیشنهاد: از «صداها» یک صدای مرد و یک صدای زن نصب کنید تا داستان‌ها با دو صدای طبیعی و آفلاین خوانده شوند.",
                        color = Warn, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TodayLesson(l: SpeakLesson, done: Int, open: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(InfoBg, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(faNum("درس ${l.number} از ${l.level}"), style = MaterialTheme.typography.labelMedium, color = Brand)
        FaText(l.titleFa, style = MaterialTheme.typography.titleLarge)
        GermanText(l.titleDe, key = "title-${l.id}", style = MaterialTheme.typography.titleMedium)
        PatternLines(l, compact = true)
        LinearProgressIndicator(progress = { done.toFloat() / l.stages.size }, Modifier.fillMaxWidth().padding(top = 6.dp))
        Text(faNum("$done از ${l.stages.size} مرحله · حدود ۳۰ دقیقه"), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = open, Modifier.fillMaxWidth().height(52.dp)) { Text(if (done == 0) "▶  شروع درس" else "▶  ادامهٔ درس") }
    }
}

/** the lesson's sentence patterns, each on its own left-to-right line */
@Composable
fun PatternLines(l: SpeakLesson, compact: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        l.patterns.forEach { p ->
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(p, style = (if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium)
                    .copy(textDirection = TextDirection.Ltr), color = Brand,
                    modifier = Modifier.background(Color.White, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
    }
}

@Composable
private fun LessonRow(l: SpeakLesson, done: Int, open: () -> Unit) {
    val complete = done == l.stages.size
    SectionCard {
        Row(Modifier.fillMaxWidth().clickable(onClick = open), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(if (complete) Ok else if (done > 0) Brand else InfoBg, CircleShape), contentAlignment = Alignment.Center) {
                Text(if (complete) "✓" else l.number.fa(), color = if (complete || done > 0) Color.White else Brand,
                    style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                FaText(l.titleFa, style = MaterialTheme.typography.titleSmall)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(l.titleDe, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (done in 1 until l.stages.size) Text(faNum("$done از ${l.stages.size} مرحله"), style = MaterialTheme.typography.labelSmall, color = Brand)
            }
        }
    }
}

/* ----------------------------------------------------------------------------------------------------------
 * A lesson: three parts, each a few stages; the "why?" explanations at the end.
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun SpeakLessonScreen(speak: SpeakCourse, lessonId: String, go: (Screen) -> Unit) {
    val c = LocalContext.current.container
    val lesson = speak.byId[lessonId] ?: return
    val parts by c.lessonParts.of(speakKey(lessonId)).collectAsState(initial = emptyMap())
    val nextStage = lesson.stages.firstOrNull { it.key !in parts }
    val nextLesson = speak.lessons.getOrNull(speak.lessons.indexOf(lesson) + 1)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard {
            FaText(lesson.titleFa, style = MaterialTheme.typography.titleLarge)
            GermanText(lesson.titleDe, key = "title-${lesson.id}", style = MaterialTheme.typography.titleMedium)
            Text("الگوهای این درس:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp))
            PatternLines(lesson)
            FaText("قاعده‌ای حفظ نمی‌کنی: این الگوها را آن‌قدر می‌شنوی و می‌گویی تا بی‌فکر از دهانت بیرون بیایند.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (nextStage != null) {
            Button(onClick = { go(Screen.SpeakStage(lessonId, nextStage.key)) }, Modifier.fillMaxWidth().height(54.dp).padding(vertical = 2.dp)) {
                Text(faNum((if (parts.isEmpty()) "▶  شروع: " else "▶  ادامه: ") + nextStage.titleFa))
            }
        } else {
            SectionCard {
                Text("🎉 این درس تمام شد", style = MaterialTheme.typography.titleMedium, color = Ok)
                FaText("جمله‌ها و واژه‌هایی که سخت بودند، از فردا در «مرور گفتاری» برمی‌گردند.", style = MaterialTheme.typography.bodyMedium)
                nextLesson?.let { n ->
                    Button(onClick = { go(Screen.SpeakLesson(n.id)) }, Modifier.fillMaxWidth()) { Text(faNum("درس بعد: درس ${n.number}")) }
                }
            }
        }
        (1..3).forEach { part ->
            val stages = lesson.stages.filter { it.part == part }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(faNum("بخش $part · ${SpeakLesson.PARTS[part - 1]}"), style = MaterialTheme.typography.titleMedium, color = Brand,
                        modifier = Modifier.weight(1f))
                    Text(faNum("حدود ${PART_MINUTES[part - 1]} دقیقه"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                stages.forEach { s ->
                    val done = s.key in parts
                    val isNext = s == nextStage
                    Row(Modifier.fillMaxWidth().clickable { go(Screen.SpeakStage(lessonId, s.key)) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(if (done) "✅" else if (isNext) "▶" else "○", style = MaterialTheme.typography.titleMedium,
                            color = if (isNext) Brand else Color.Unspecified, modifier = Modifier.padding(end = 10.dp))
                        Column(Modifier.weight(1f)) {
                            FaText(faNum(s.titleFa), style = MaterialTheme.typography.bodyLarge)
                            Text(stageInfo(lesson, s), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        WhyCard(lesson)
    }
}

/* ----------------------------------------------------------------------------------------------------------
 * One stage of a lesson, then a short "done" page that leads to the next stage.
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun SpeakStageScreen(speak: SpeakCourse, lessonId: String, stageKey: String, replace: (Screen) -> Unit, backToLesson: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val lesson = speak.byId[lessonId] ?: return
    val stage = lesson.stages.firstOrNull { it.key == stageKey } ?: return
    var summary by rememberSaveable("$lessonId/$stageKey") { mutableStateOf<String?>(null) }
    fun finish(s: String) {
        scope.launch {
            c.lessonParts.done(speakKey(lessonId), stageKey, 100)
            if (stage.kind == StageKind.WORDS) c.progress.enrolSpeak(lesson.wordItems.map { it.id }, lessonId)
        }
        c.speech.stop()
        summary = s
    }
    summary?.let { StageDone(lesson, stage, it, replace, backToLesson); return }
    val rateAll: suspend (SpeakItem, Rate) -> Unit = { item, r -> c.progress.rateSpeak(item.id, lessonId, r.rating) }
    when (stage.kind) {
        StageKind.WORDS -> WordsStage(lesson) { finish(faNum("${lesson.words.size} واژهٔ تازه؛ از فردا در مرور گفتاری از تو پرسیده می‌شوند.")) }
        StageKind.STORY -> StoryStage(lesson) { finish(it) }
        StageKind.SHADOW -> ShadowStage(lesson) { finish(faNum("${lesson.shadow.size} جمله را همراه گوینده گفتی.")) }
        StageKind.DRILL -> {
            val d = stage.drill ?: return
            CardSession("$lessonId/$stageKey", d.items, d.instructionFa, d.model,
                // a drill card that went well needs no review: the pattern comes back in the next lessons anyway
                onRated = { item, r -> if (r != Rate.GOOD) c.progress.rateSpeak(item.id, lessonId, r.rating) },
            ) { finish(rateSummary(it)) }
        }
        StageKind.QA -> CardSession("$lessonId/$stageKey", lesson.qa,
            "سؤال را بشنو و بلند، با یک جملهٔ کامل جواب بده.", onRated = rateAll) { finish(rateSummary(it)) }
        StageKind.TRANSLATE -> CardSession("$lessonId/$stageKey", lesson.translate,
            "جملهٔ فارسی را بخوان و بی‌درنگ به آلمانی بلند بگو؛ کلمه‌به‌کلمه ترجمه نکن.", onRated = rateAll) { finish(rateSummary(it)) }
    }
}

@Composable
private fun StageDone(lesson: SpeakLesson, stage: Stage, summary: String, replace: (Screen) -> Unit, backToLesson: () -> Unit) {
    val idx = lesson.stages.indexOf(stage)
    val next = lesson.stages.getOrNull(idx + 1)
    val lastDrill = stage.kind == StageKind.DRILL && next?.kind != StageKind.DRILL
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard {
            FaText("✓ " + faNum(stage.titleFa), style = MaterialTheme.typography.titleMedium, color = Ok)
            FaText(summary, style = MaterialTheme.typography.bodyLarge)
        }
        if (lastDrill) WhyCard(lesson, startOpen = true)
        if (next != null) {
            if (next.part != stage.part) FaText(faNum("بخش ${stage.part} تمام شد. اگر وقت نداری همین‌جا توقف کن؛ دفعهٔ بعد از همین‌جا ادامه می‌دهی."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { replace(Screen.SpeakStage(lesson.id, next.key)) }, Modifier.fillMaxWidth().height(54.dp).padding(top = 6.dp)) {
                Text(faNum("ادامه: ${next.titleFa}"))
            }
        } else SectionCard {
            Text(faNum("🎉 درس ${lesson.number} تمام شد!"), style = MaterialTheme.typography.titleLarge, color = Ok)
            FaText("جمله‌ها و واژه‌هایی که سخت بودند از فردا در «مرور گفتاری» برمی‌گردند. فردا اول مرور، بعد درس تازه.")
        }
        TextButton(onClick = backToLesson) { Text("بازگشت به صفحهٔ درس") }
    }
}

/* ----------------------------------------------------------------------------------------------------------
 * Daily review: the speaking cards that are due today (at most 20).
 * -------------------------------------------------------------------------------------------------------- */

@Composable
fun SpeakReviewScreen(speak: SpeakCourse) {
    val c = LocalContext.current.container
    var items by remember { mutableStateOf<List<SpeakItem>?>(null) }
    var summary by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { items = c.progress.dueSpeak().mapNotNull { speak.item(it.refId) } }
    val list = items
    when {
        summary != null -> Column(Modifier.padding(12.dp)) {
            SectionCard {
                Text("✓ مرور امروز تمام شد", style = MaterialTheme.typography.titleMedium, color = Ok)
                FaText(summary!!)
                FaText("کارت‌هایی که «نشد» یا «با مکث» بودند زودتر برمی‌گردند؛ «روان»ها دیرتر.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        list == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        list.isEmpty() -> Column(Modifier.padding(12.dp)) { SectionCard { FaText("امروز کارتی برای مرور نداری ✓") } }
        else -> CardSession("review", list,
            "کارت‌هایی که امروز نوبت مرورشان است: از درس‌های قبل، با فاصلهٔ زمانی که خودت با ارزیابی‌ات تعیین کرده‌ای.",
            instructionOf = { item ->
                when (item.kind) {
                    ItemKind.DRILL -> speak.drillOf(item.id)?.instructionFa
                    ItemKind.WORD -> "معادل آلمانی را بلند بگو؛ اسم را با حرف تعریفش."
                    ItemKind.QUESTION -> "به سؤال بلند جواب بده."
                    ItemKind.TRANSLATE -> "به آلمانی بلند بگو."
                }
            },
            onRated = { item, r -> c.progress.rateSpeak(item.id, item.id.substringBefore('.'), r.rating) },
        ) { summary = rateSummary(it) }
    }
}
