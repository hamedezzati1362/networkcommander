package de.trainer.app.ui

import de.trainer.core.practice.faNum

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.Screen
import de.trainer.app.container
import de.trainer.app.data.UserSettings

@Composable
fun HomeScreen(course: Course, go: (Screen) -> Unit) {
    val c = LocalContext.current.container
    val progressList by c.progress.allProgress.collectAsState(initial = emptyList())
    val progress = remember(progressList) { progressList.associateBy { it.lessonId } }
    val settings by c.settings.settings.collectAsState(initial = UserSettings())
    val due by remember { c.progress.dueCount() }.collectAsState(initial = 0)
    val errors by c.progress.openErrorCount.collectAsState(initial = 0)
    val prog by c.patternProgress.collectAsState()
    val idx = course.index
    val next = idx.course.lessons.filter { it.isWritten }.sortedBy { it.globalIndex }.firstOrNull { progress[it.id]?.passed != true }

    LazyColumn(Modifier.fillMaxWidth().padding(12.dp)) {
        item {
            SectionCard("امروز") {
                next?.let { n ->
                    Button(onClick = { go(Screen.Lesson(n.id)) }, Modifier.fillMaxWidth()) { Text(faNum("ادامه: ${n.termId} · درس ${n.number} — ${n.title.fa}")) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { go(Screen.Review) }) { Text(faNum("مرور ($due)")) }
                    OutlinedButton(onClick = { go(Screen.Errors) }) { Text(faNum("دفتر خطا ($errors)")) }
                }
                Button(onClick = { go(Screen.DailyPatterns) }, Modifier.fillMaxWidth()) { Text("🎯 تمرین روزانهٔ الگوها") }
                OutlinedButton(onClick = { go(Screen.Patterns()) }, Modifier.fillMaxWidth()) { Text("🗺 نقشهٔ الگوها") }
                PatternSummaryLine(course.bank.patterns, prog)
                OutlinedButton(onClick = { go(Screen.OsdList) }, Modifier.fillMaxWidth()) { Text("🎓 آزمون آزمایشی ÖSD (A1 / A2)") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { go(Screen.Voices) }) { Text("🔊 صداها") }
                    OutlinedButton(onClick = { go(Screen.Settings) }) { Text("⚙ تنظیمات") }
                }
                val lastBackup by c.settings.lastBackupMs.collectAsState(initial = -1L)
                if (lastBackup >= 0 && progressList.isNotEmpty() && System.currentTimeMillis() - lastBackup > 7L * 86_400_000)
                    Text("یادآوری: بیش از یک هفته از آخرین پشتیبان گذشته — تنظیمات ← «ذخیره در فایل».", color = Warn,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { go(Screen.Settings) })
                if (settings.voiceDefault == "system" && !c.installer.isInstalled("thorsten-medium") && !c.installer.isInstalled("kerstin-low"))
                    Text("پیشنهاد: از «صداها» یک صدای مرد و یک صدای زن نصب کنید تا همه‌چیز آفلاین و طبیعی خوانده شود.", color = Warn,
                        style = MaterialTheme.typography.bodySmall)
            }
        }
        items(idx.terms) { t ->
            val lessons = idx.lessonsOf(t.id)
            val passed = lessons.count { progress[it.id]?.passed == true }
            SectionCard {
                Column(Modifier.fillMaxWidth().clickable(enabled = t.isWritten) { go(Screen.Term(t.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${t.id}  (${t.cefr})", style = MaterialTheme.typography.titleMedium, color = if (t.isWritten) Brand else MaterialTheme.colorScheme.outline)
                        Text(if (t.isWritten) faNum("   $passed / ${lessons.size} درس") else "   محتوا هنوز نوشته نشده", style = MaterialTheme.typography.bodySmall)
                    }
                    if (t.isWritten) LinearProgressIndicator(progress = { passed.toFloat() / lessons.size.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
fun TermScreen(course: Course, termId: String, go: (Screen) -> Unit) {
    val c = LocalContext.current.container
    val progressList by c.progress.allProgress.collectAsState(initial = emptyList())
    val progress = remember(progressList) { progressList.associateBy { it.lessonId } }
    val settings by c.settings.settings.collectAsState(initial = UserSettings())
    val lessons = course.index.lessonsOf(termId)
    val prog by c.patternProgress.collectAsState()
    LazyColumn(Modifier.fillMaxWidth().padding(12.dp)) {
        item {
            SectionCard("الگوهای ترم $termId") {
                PatternSummaryLine(course.bank.ofTerm(termId), prog)
                OutlinedButton(onClick = { go(Screen.Patterns(termId)) }) { Text("نقشهٔ الگوهای این ترم") }
                course.osd.exams.filter { it.afterTermId == termId }.forEach { x ->
                    OutlinedButton(onClick = { go(Screen.Osd(x.id)) }) { Text("🎓 ${x.title}") }
                }
            }
        }
        items(lessons) { l ->
            val open = c.progress.isUnlocked(course.index, l, progress, settings.unlockAll)
            val p = progress[l.id]
            SectionCard {
                Row(Modifier.fillMaxWidth().clickable(enabled = open) { go(Screen.Lesson(l.id)) }, verticalAlignment = Alignment.CenterVertically) {
                    Text(when { p?.passed == true -> "✅"; open -> "▶"; else -> "🔒" } + "  ")
                    Column {
                        Text(faNum("درس ${l.number}: ${l.title.fa}"), style = MaterialTheme.typography.titleSmall)
                        Text(l.title.de, style = MaterialTheme.typography.bodySmall)
                        if (p != null && p.masteryBest > 0) Text(faNum("بهترین نمرهٔ آزمون: ${p.masteryBest}٪"), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        val canDo = lessons.flatMap { l -> l.canDo.map { l to it } }
        if (canDo.isNotEmpty()) item {
            var open by remember { mutableStateOf(false) }
            val done = canDo.count { (l, _) -> progress[l.id]?.passed == true }
            SectionCard("چک‌لیست «می‌توانم …» (CEFR)") {
                Text(faNum("$done از ${canDo.size} توانایی این ترم با قبولی در درس تأیید شده است."), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(progress = { done.toFloat() / canDo.size }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                TextButton(onClick = { open = !open }) { Text(if (open) "بستن فهرست" else "نمایش فهرست") }
                if (open) canDo.forEach { (l, c) ->
                    val ok = progress[l.id]?.passed == true
                    Text(faNum("${if (ok) "☑" else "☐"} ${skillIcon(c.skill)} ${c.fa}  (درس ${l.number})"),
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (course.index.examOf(termId) != null) item {
            val allPassed = lessons.all { progress[it.id]?.passed == true } || settings.unlockAll
            Button(onClick = { go(Screen.Exam(termId)) }, enabled = allPassed, modifier = Modifier.fillMaxWidth()) {
                Text(if (allPassed) "آزمون پایان ترم" else "آزمون پایان ترم (بعد از قبولی در همهٔ درس‌ها)")
            }
        }
    }
}
