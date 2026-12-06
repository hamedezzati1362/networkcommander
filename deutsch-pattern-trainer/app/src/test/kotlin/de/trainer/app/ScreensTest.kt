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

    @Test fun section() { show { LessonSectionScreen(course, lesson, "practice", {}) {} }; snap("2_section_practice") }

    private fun part(key: String) = show { LessonPartScreen(course, lesson, key, {}, {}, {}, {}) }

    @Test fun substitution() {
        part("substitution"); snap("3_substitution_guide")
        rule.onNodeWithText("شروع تمرین", substring = true).performClick(); snap("4_substitution_question")
    }

    @Test fun transformation() {
        part("transformation"); rule.onNodeWithText("شروع تمرین", substring = true).performClick(); snap("5_transformation_question")
    }

    @Test fun expansion() {
        part("expansion"); snap("6_expansion_guide")
    }

    @Test fun intro() { part("intro"); snap("7_intro") }
}
