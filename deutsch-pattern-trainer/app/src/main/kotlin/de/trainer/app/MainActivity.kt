package de.trainer.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import de.trainer.app.ui.Brand
import de.trainer.app.ui.ErrorBookScreen
import de.trainer.app.ui.ExamScreen
import de.trainer.app.ui.HomeScreen
import de.trainer.app.ui.LessonOverviewScreen
import de.trainer.app.ui.LessonPartScreen
import de.trainer.app.ui.LessonSectionScreen
import de.trainer.app.ui.PatternDetailScreen
import de.trainer.app.ui.PatternMapScreen
import de.trainer.app.ui.ReviewScreen
import de.trainer.app.ui.SettingsScreen
import de.trainer.app.ui.TermScreen
import de.trainer.app.ui.VoicesScreen

/** Screens of the app. A plain back stack: no navigation library needed for 8 screens. */
sealed interface Screen {
    data object Home : Screen
    data class SpeakLesson(val lessonId: String) : Screen
    data class SpeakStage(val lessonId: String, val stageKey: String) : Screen
    data object SpeakReview : Screen
    data object Archive : Screen
    data class Term(val termId: String) : Screen
    data class Lesson(val lessonId: String) : Screen
    data class LessonSection(val lessonId: String, val sectionKey: String) : Screen
    data class LessonPart(val lessonId: String, val partKey: String) : Screen
    data object Review : Screen
    data object Errors : Screen
    data object Voices : Screen
    data object Settings : Screen
    data class Exam(val termId: String) : Screen
    data class Patterns(val termId: String? = null) : Screen
    data class PatternDetail(val patternId: String) : Screen
    data object DailyPatterns : Screen
    data object OsdList : Screen
    data class Osd(val examId: String) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TrainerTheme { AppRoot() } }
    }
}

@Composable
fun TrainerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(primary = Brand, secondary = Color(0xFF00897B), background = Color(0xFFF6F7FB), surface = Color.White),
    ) {
        // Persian UI: right to left. German text switches to LTR inside GermanText.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot() {
    val app = androidx.compose.ui.platform.LocalContext.current.container
    val course by produceState<Course?>(null) { value = app.course.await() }
    val speak by produceState<de.trainer.core.speak.SpeakCourse?>(null) { value = app.speak.await() }
    val stack = androidx.compose.runtime.saveable.rememberSaveable(saver = StackSaver) { mutableStateListOf<Screen>(Screen.Home) }
    val screen = stack.last()
    fun go(s: Screen) { app.speech.stop(); stack.add(s) }
    fun back() { app.speech.stop(); if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(enabled = stack.size > 1) { back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titleOf(screen, course, speak)) },
                navigationIcon = {
                    if (stack.size > 1) IconButton(onClick = { back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "بازگشت") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Brand, titleContentColor = Color.White, navigationIconContentColor = Color.White),
            )
        },
    ) { pad ->
        // edge-to-edge (Android 15+): adjustResize no longer shrinks the window, so the content itself makes room
        // for the keyboard; a focused text field in a scrolling screen is then scrolled into view above it
        Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
            val c = course
            val sp = speak
            if (c == null || sp == null) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(); Text("بارگذاری محتوای دوره…")
                }
                return@Box
            }
            when (screen) {
                Screen.Home -> HomeScreen(sp, ::go)
                is Screen.SpeakLesson -> de.trainer.app.ui.SpeakLessonScreen(sp, screen.lessonId, ::go)
                is Screen.SpeakStage -> de.trainer.app.ui.SpeakStageScreen(sp, screen.lessonId, screen.stageKey,
                    replace = { s -> stack[stack.lastIndex] = s },
                    backToLesson = { while (stack.size > 1 && stack.last() !is Screen.SpeakLesson) stack.removeAt(stack.lastIndex) })
                Screen.SpeakReview -> de.trainer.app.ui.SpeakReviewScreen(sp)
                Screen.Archive -> de.trainer.app.ui.ArchiveScreen(c, ::go)
                is Screen.Term -> TermScreen(c, screen.termId, ::go)
                is Screen.Lesson -> LessonOverviewScreen(c, screen.lessonId, ::go)
                is Screen.LessonSection -> LessonSectionScreen(c, screen.lessonId, screen.sectionKey, ::go) { s -> stack[stack.lastIndex] = s }
                is Screen.LessonPart -> LessonPartScreen(c, screen.lessonId, screen.partKey,
                    go = ::go,
                    replace = { s -> stack[stack.lastIndex] = s },
                    backToLesson = { while (stack.size > 1 && stack.last() !is Screen.Lesson) stack.removeAt(stack.lastIndex) },
                    openLesson = { next ->
                        while (stack.size > 1 && stack.last() !is Screen.Lesson) stack.removeAt(stack.lastIndex)
                        stack[stack.lastIndex] = Screen.Lesson(next)
                    })
                Screen.Review -> ReviewScreen(c)
                Screen.Errors -> ErrorBookScreen(c)
                Screen.Voices -> VoicesScreen()
                Screen.Settings -> SettingsScreen(c)
                is Screen.Exam -> ExamScreen(c, screen.termId)
                is Screen.Patterns -> PatternMapScreen(c, screen.termId, ::go)
                is Screen.PatternDetail -> PatternDetailScreen(c, screen.patternId, ::go)
                Screen.DailyPatterns -> de.trainer.app.ui.DailyPatternScreen(c)
                Screen.OsdList -> de.trainer.app.ui.OsdListScreen(c, ::go)
                is Screen.Osd -> de.trainer.app.ui.OsdExamScreen(c, screen.examId)
            }
        }
    }
}

private fun titleOf(s: Screen, c: Course?, sp: de.trainer.core.speak.SpeakCourse?): String = when (s) {
    Screen.Home -> "Deutsch in Mustern"
    is Screen.SpeakLesson -> sp?.byId?.get(s.lessonId)?.let { de.trainer.core.practice.faNum("درس ${it.number} · ${it.level}") } ?: "درس"
    is Screen.SpeakStage -> sp?.byId?.get(s.lessonId)?.stages?.firstOrNull { it.key == s.stageKey }?.titleFa?.let { de.trainer.core.practice.faNum(it) } ?: "تمرین"
    Screen.SpeakReview -> "مرور گفتاری امروز"
    Screen.Archive -> "بایگانی: درس‌های نسخهٔ قبل"
    is Screen.Term -> "ترم ${s.termId}"
    is Screen.Lesson -> c?.index?.lessonsById?.get(s.lessonId)?.let { de.trainer.core.practice.faNum("${it.termId} · درس ${it.number}") } ?: "درس"
    is Screen.LessonSection -> c?.let { de.trainer.app.ui.sectionsOf(it, s.lessonId).firstOrNull { x -> x.key == s.sectionKey }?.titleFa } ?: "بخش"
    is Screen.LessonPart -> c?.let { de.trainer.app.ui.sectionsOf(it, s.lessonId).flatMap { x -> x.parts }.firstOrNull { x -> x.key == s.partKey }?.titleFa } ?: "تمرین"
    Screen.Review -> "مرور امروز"
    Screen.Errors -> "دفتر خطا"
    Screen.Voices -> "صداهای آلمانی"
    Screen.Settings -> "تنظیمات"
    is Screen.Exam -> "آزمون پایان ترم ${s.termId}"
    is Screen.Patterns -> "نقشهٔ الگوها"
    is Screen.PatternDetail -> c?.bank?.patterns?.firstOrNull { it.id == s.patternId }?.nameFa?.let { de.trainer.core.practice.cleanFa(it) } ?: "الگو"
    Screen.DailyPatterns -> "تمرین روزانهٔ الگوها"
    Screen.OsdList -> "آزمون‌های آزمایشی ÖSD"
    is Screen.Osd -> c?.osd?.exams?.firstOrNull { it.id == s.examId }?.title ?: "آزمون ÖSD"
}

/** the navigation stack as strings, so that it survives rotation, dark-mode or font-size changes (activity re-creation) */
private fun Screen.encode(): String = when (this) {
    Screen.Home -> "Home"
    is Screen.SpeakLesson -> "SpeakLesson|$lessonId"
    is Screen.SpeakStage -> "SpeakStage|$lessonId|$stageKey"
    Screen.SpeakReview -> "SpeakReview"
    Screen.Archive -> "Archive"
    is Screen.Term -> "Term|$termId"
    is Screen.Lesson -> "Lesson|$lessonId"
    is Screen.LessonSection -> "LessonSection|$lessonId|$sectionKey"
    is Screen.LessonPart -> "LessonPart|$lessonId|$partKey"
    Screen.Review -> "Review"
    Screen.Errors -> "Errors"
    Screen.Voices -> "Voices"
    Screen.Settings -> "Settings"
    is Screen.Exam -> "Exam|$termId"
    is Screen.Patterns -> "Patterns|${termId.orEmpty()}"
    is Screen.PatternDetail -> "PatternDetail|$patternId"
    Screen.DailyPatterns -> "DailyPatterns"
    Screen.OsdList -> "OsdList"
    is Screen.Osd -> "Osd|$examId"
}

private fun decodeScreen(s: String): Screen? {
    val a = s.split('|')
    fun arg(i: Int) = a.getOrNull(i)
    return when (a[0]) {
        "Home" -> Screen.Home
        "SpeakLesson" -> Screen.SpeakLesson(arg(1) ?: return null)
        "SpeakStage" -> Screen.SpeakStage(arg(1) ?: return null, arg(2) ?: return null)
        "SpeakReview" -> Screen.SpeakReview
        "Archive" -> Screen.Archive
        "Term" -> Screen.Term(arg(1) ?: return null)
        "Lesson" -> Screen.Lesson(arg(1) ?: return null)
        "LessonSection" -> Screen.LessonSection(arg(1) ?: return null, arg(2) ?: return null)
        "LessonPart" -> Screen.LessonPart(arg(1) ?: return null, arg(2) ?: return null)
        "Review" -> Screen.Review
        "Errors" -> Screen.Errors
        "Voices" -> Screen.Voices
        "Settings" -> Screen.Settings
        "Exam" -> Screen.Exam(arg(1) ?: return null)
        "Patterns" -> Screen.Patterns(a.getOrNull(1)?.ifEmpty { null })
        "PatternDetail" -> Screen.PatternDetail(arg(1) ?: return null)
        "DailyPatterns" -> Screen.DailyPatterns
        "OsdList" -> Screen.OsdList
        "Osd" -> Screen.Osd(arg(1) ?: return null)
        else -> null
    }
}

private val StackSaver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<Screen>, String>(
    save = { st -> st.map { it.encode() } },
    restore = { saved -> mutableStateListOf<Screen>().apply { addAll(saved.mapNotNull(::decodeScreen).ifEmpty { listOf(Screen.Home) }) } },
)
