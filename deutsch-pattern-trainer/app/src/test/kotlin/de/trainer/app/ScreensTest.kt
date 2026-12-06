package de.trainer.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import de.trainer.app.ui.LessonOverviewScreen
import de.trainer.app.ui.LessonPartScreen
import de.trainer.app.ui.LessonSectionScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders real screens to PNG (build/screens/). Only with -Pscreens=true, so normal test runs stay fast. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val out = System.getProperty("screensDir") ?: "build/screens"
    private lateinit var course: Course
    private val lesson = "A1.2-L16"

    @Before fun setUp() {
        assumeTrue(System.getProperty("screens") == "true")
        course = runBlocking { org.robolectric.RuntimeEnvironment.getApplication().container.course.await() }
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { TrainerTheme { content() } }
        rule.waitForIdle()
    }
    private fun snap(name: String) { rule.waitForIdle(); rule.onRoot().captureRoboImage("$out/$name.png") }

    @Test fun overview() { show { LessonOverviewScreen(course, lesson) {} }; snap("1_overview") }

    @Test fun section() { show { LessonSectionScreen(course, lesson, "p1", {}) {} }; snap("2_section_pattern1") }

    private fun part(key: String) = show { LessonPartScreen(course, lesson, key, {}, {}, {}, {}) }
    private fun tap(text: String) { rule.onNodeWithText(text, substring = true).performClick(); rule.waitForIdle() }

    @Test fun teach() {
        part("p1-teach"); snap("3_teach_frame")
        tap("بعدی"); snap("4_teach_example")
    }

    @Test fun words() {
        part("vocabulary"); snap("5_word_card")
        tap("لمس کنید تا کارت برگردد"); snap("6_word_card_flipped")
    }

    @Test fun dialogue() {
        part("dialogues"); tap("شروع گفت‌وگو"); tap("جملهٔ بعد"); tap("جملهٔ بعد"); snap("7_dialogue_chat")
    }

    @Test fun exercise() {
        part("p1-substitution"); snap("8_exercise_guide")
        tap("شروع تمرین"); snap("9_exercise_question")
    }

    @Test fun vocabDrill() { part("vocab"); tap("شروع تمرین"); snap("10_vocab_question") }

    @Test fun formulaNotes() { show { LessonOverviewScreen(course, "A1.2-L01") {} }; snap("11_overview_formula_notes") }

    @Test fun teachFormulaNotes() { show { LessonPartScreen(course, "A1.2-L01", "p1-teach", {}, {}, {}, {}) }; snap("12_teach_formula_notes") }

    @Test fun questionWithNote() {
        val item = course.sections("A1.2-L08").flatMap { it.parts }.mapNotNull { it.step as? de.trainer.core.practice.LessonStep.Drill }
            .flatMap { it.items }.first { it.item.prompt.contains("Das Kleid gefällt") }
        show { androidx.compose.foundation.layout.Column { de.trainer.app.ui.PracticeCard(course, item, false, "k") {} } }
        snap("13_question_with_note")
    }

    @Test fun production() { show { LessonPartScreen(course, "A1.2-L05", "production", {}, {}, {}, {}) }; snap("14_production") }

    @Test fun reading() { show { LessonPartScreen(course, "A1.1-L09", "reading", {}, {}, {}, {}) }; snap("15_reading") }

    @Test fun reviewBadge() { show { LessonSectionScreen(course, "A1.2-L09", course.sections("A1.2-L09").first { it.isReview }.key, {}) {} }; snap("16_section_review") }
}
