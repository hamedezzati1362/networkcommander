package de.trainer.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import de.trainer.app.ui.HomeScreen
import de.trainer.app.ui.SpeakLessonScreen
import de.trainer.app.ui.SpeakStageScreen
import de.trainer.core.speak.SpeakCourse
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The speaking course screens as PNG (build/screens/), only with -Pscreens=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xxhdpi")
class SpeakScreensTest {
    @get:Rule val rule = createComposeRule()
    private val out = System.getProperty("screensDir") ?: "build/screens"
    private lateinit var speak: SpeakCourse

    @Before fun setUp() {
        assumeTrue(System.getProperty("screens") == "true")
        speak = runBlocking { org.robolectric.RuntimeEnvironment.getApplication().container.speak.await() }
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { TrainerTheme { content() } }
        rule.waitForIdle()
    }
    private fun snap(name: String) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); rule.onRoot().captureRoboImage("$out/$name.png") }
    /** scrolling is animated: with the clock stopped (timers frozen for the picture) it only runs while the clock runs */
    private fun tap(text: String) {
        val n = rule.onAllNodes(hasText(text, substring = true) and hasClickAction()).onFirst()
        if (!n.isDisplayed()) {
            val auto = rule.mainClock.autoAdvance
            rule.mainClock.autoAdvance = true; n.performScrollTo(); rule.mainClock.autoAdvance = auto
        }
        n.performClick()
        repeat(3) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
    }
    private fun has(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun texts(): List<String> = rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes()
        .flatMap { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }.orEmpty().map { it.text } }
    private fun stage(key: String, lesson: String = "A1-01") = show { SpeakStageScreen(speak, lesson, key, {}, {}) }

    @Test fun home() { show { HomeScreen(speak) {} }; snap("s01_home") }

    @Test fun lesson() { show { SpeakLessonScreen(speak, "A1-01") {} }; snap("s02_lesson") }

    @Test fun words() { rule.mainClock.autoAdvance = false; stage("words"); snap("s03_words") }

    @Test fun story() {
        rule.mainClock.autoAdvance = false
        stage("story"); snap("s04_story_listen")
        tap("مرحلهٔ بعد: با متن"); snap("s05_story_text")
        tap("مرحلهٔ بعد: سؤال‌ها"); snap("s06_story_question")
        tap("Nein"); snap("s07_story_answer")
    }

    @Test fun shadow() { rule.mainClock.autoAdvance = false; stage("shadow"); snap("s08_shadow") }

    @Test fun drill() {
        rule.mainClock.autoAdvance = false
        stage("d1"); snap("s09_drill_intro")
        tap("شروع"); snap("s10_drill_cue")
        tap("پاسخ"); snap("s11_drill_answer")
    }

    @Test fun drillGerman() {
        rule.mainClock.autoAdvance = false
        stage("d2"); tap("شروع"); tap("پاسخ"); snap("s12_drill2_answer")
    }

    @Test fun question() {
        rule.mainClock.autoAdvance = false
        stage("qa"); tap("شروع")
        repeat(6) { tap("پاسخ"); tap("روان") }
        snap("s13_question_personal")
    }

    @Test fun translate() {
        rule.mainClock.autoAdvance = false
        stage("translate"); tap("شروع"); snap("s14_translate_cue")
        tap("پاسخ"); snap("s15_translate_answer")
    }

    @Test fun drillDoneWithWhy() {
        rule.mainClock.autoAdvance = false
        stage("d3"); tap("شروع")
        var n = 0
        while (!has("بازگشت به صفحهٔ درس")) {
            check(n < 30) { "card $n: " + texts() }
            if (has("👁  پاسخ")) tap("👁  پاسخ")
            check(has("روان")) { "card $n: " + texts() }
            tap(if (n == 2) "نشد" else "روان"); n++
        }
        snap("s16_drill_done_why")
    }
}
