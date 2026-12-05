package de.trainer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import de.trainer.app.Course
import de.trainer.app.Screen
import de.trainer.app.container
import de.trainer.app.data.UserSettings
import de.trainer.core.patterns.BankPattern
import de.trainer.core.patterns.PatternProgress
import de.trainer.core.patterns.PatternState

fun PatternState.labelFa() = when (this) {
    PatternState.NEW -> "هنوز شروع نشده"
    PatternState.PRACTISING -> "در حال تمرین"
    PatternState.MASTERED -> "مسلط"
    PatternState.SHAKY -> "نیاز به مرور"
}

fun PatternState.color() = when (this) {
    PatternState.NEW -> Color(0xFF9E9E9E)
    PatternState.PRACTISING -> Warn
    PatternState.MASTERED -> Ok
    PatternState.SHAKY -> Bad
}

/** counts per state for a set of patterns */
fun stateCounts(patterns: List<BankPattern>, prog: Map<String, PatternProgress>) =
    PatternState.entries.associateWith { s -> patterns.count { (prog[it.id]?.state ?: PatternState.NEW) == s } }

@Composable
fun PatternSummaryLine(patterns: List<BankPattern>, prog: Map<String, PatternProgress>) {
    val n = stateCounts(patterns, prog)
    Column {
        Text("${n[PatternState.MASTERED]} مسلط از ${patterns.size} الگو  ·  ${n[PatternState.PRACTISING]} در حال تمرین" +
            (n[PatternState.SHAKY]?.takeIf { it > 0 }?.let { "  ·  $it نیاز به مرور" } ?: ""), style = MaterialTheme.typography.bodySmall)
        LinearProgressIndicator(
            progress = { (n[PatternState.MASTERED] ?: 0).toFloat() / patterns.size.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = Ok,
        )
    }
}

/** The pattern map: every structure of the course with the learner's mastery, by term. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PatternMapScreen(course: Course, initialTerm: String?, go: (Screen) -> Unit) {
    val c = LocalContext.current.container
    val prog by c.patternProgress.collectAsState()
    val terms = course.index.terms
    var term by rememberSaveable { mutableStateOf(initialTerm ?: terms.first().id) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val all = course.bank.patterns
    val shown = all.filter { it.termId == term }
        .filter { p -> filter == null || (prog[p.id]?.state ?: PatternState.NEW).name == filter }

    LazyColumn(Modifier.fillMaxWidth().padding(12.dp)) {
        item {
            SectionCard("همهٔ ساختارهای جملهٔ آلمانی") {
                Text("هر الگو یک ساختار است؛ با جاگذاری کلمه‌ها بی‌نهایت جمله می‌سازد. «مسلط» یعنی: دست‌کم " +
                    "${de.trainer.core.patterns.PatternMastery.MIN_DISTINCT_SENTENCES} جملهٔ متفاوت درست، در " +
                    "${de.trainer.core.patterns.PatternMastery.MIN_DAYS} روز جدا، یک بار با صدا، دقت ۸۰٪ اخیر و بدون خطای باز.",
                    style = MaterialTheme.typography.bodySmall)
                PatternSummaryLine(all, prog)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                terms.forEach { t ->
                    FilterChip(selected = term == t.id, onClick = { term = t.id }, label = { Text(t.id) })
                }
            }
            SectionCard("ترم $term") {
                PatternSummaryLine(all.filter { it.termId == term }, prog)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("همه") })
                    PatternState.entries.forEach { s ->
                        FilterChip(selected = filter == s.name, onClick = { filter = if (filter == s.name) null else s.name },
                            label = { Text(s.labelFa()) })
                    }
                }
            }
        }
        items(shown, key = { it.id }) { p -> PatternRow(course, p, prog[p.id]) { go(Screen.PatternDetail(p.id)) } }
    }
}

@Composable
fun PatternRow(course: Course, p: BankPattern, pp: PatternProgress?, onClick: () -> Unit) {
    val state = pp?.state ?: PatternState.NEW
    SectionCard {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(state.color(), CircleShape))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${p.nameFa}  ·  ${p.id}", style = MaterialTheme.typography.labelMedium)
                Text(p.formula, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr), color = Brand)
                p.examples.firstOrNull()?.let { GermanText(it, key = "pm-${p.id}", style = MaterialTheme.typography.bodySmall) }
                if (pp != null && state != PatternState.NEW)
                    LinearProgressIndicator(progress = { pp.score }, Modifier.fillMaxWidth().padding(top = 4.dp), color = state.color())
            }
        }
    }
}

/** One pattern: formula, all examples (tap to hear), where it is taught, what is still missing for mastery, targeted practice. */
@Composable
fun PatternDetailScreen(course: Course, patternId: String, go: (Screen) -> Unit) {
    val c = LocalContext.current.container
    val p = course.bank.byId[patternId] ?: run { Text("الگو پیدا نشد"); return }
    val prog by c.patternProgress.collectAsState()
    val settings by c.settings.settings.collectAsState(initial = UserSettings())
    val progressList by c.progress.allProgress.collectAsState(initial = emptyList())
    val lessonProgress = remember(progressList) { progressList.associateBy { it.lessonId } }
    val pp = prog[p.id]
    val state = pp?.state ?: PatternState.NEW
    var drilling by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp)) {
        if (drilling) {
            val items = remember(p.id) { practiceItemsFor(course, p.id, 12) }
            DrillSession(course, items) { }
            OutlinedButton(onClick = { drilling = false }) { Text("بازگشت به الگو") }
            return@Column
        }
        SectionCard(p.nameFa) {
            Text(p.formula, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr), color = Brand)
            Text("مبحث: ${course.bank.topicName(course.index, p.topicId)} (${p.topicId})", style = MaterialTheme.typography.bodySmall)
            p.examples.forEachIndexed { i, e -> GermanText(e, key = "pd-${p.id}-$i") }
        }
        SectionCard("وضعیت شما: ${state.labelFa()}") {
            if (pp != null && pp.attempts > 0) Text("${pp.correct} پاسخ درست از ${pp.attempts}", style = MaterialTheme.typography.bodySmall)
            pp?.criteria?.forEach { cr ->
                Text((if (cr.met) "✔ " else "○ ") + "${cr.labelFa}: ${cr.have} / ${cr.need}", color = if (cr.met) Ok else MaterialTheme.colorScheme.onSurface)
            }
            val n = course.bank.itemsOf[p.id].orEmpty().count { it in course.items }
            if (n > 0) {
                Button(onClick = { drilling = true }, Modifier.fillMaxWidth()) { Text("تمرین همین الگو ($n تمرین در دوره)") }
                Text("برای «پاسخ گفتاری» از دکمهٔ میکروفون استفاده کنید.", style = MaterialTheme.typography.bodySmall)
            } else Text("برای این الگو هنوز تمرینی در درس‌های نوشته‌شده نیست.", color = Warn, style = MaterialTheme.typography.bodySmall)
        }
        course.index.lessonsById[p.lessonId]?.let { l ->
            SectionCard("کجا آموزش داده می‌شود") {
                Text("${l.termId} · درس ${l.number}: ${l.title.fa}")
                val open = c.progress.isUnlocked(course.index, l, lessonProgress, settings.unlockAll)
                if (open) OutlinedButton(onClick = { go(Screen.Lesson(l.id)) }) { Text("باز کردن درس") }
                else if (!l.isWritten) Text("محتوای این درس هنوز نوشته نشده است.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** practice items linked to a pattern, items with this pattern alone first (most focused), shuffled */
fun practiceItemsFor(course: Course, patternId: String, limit: Int) =
    course.bank.itemsOf[patternId].orEmpty().mapNotNull { course.items[it] }
        .shuffled()
        .sortedBy { course.bank.itemPatterns[it.id].orEmpty().size }
        .take(limit)
