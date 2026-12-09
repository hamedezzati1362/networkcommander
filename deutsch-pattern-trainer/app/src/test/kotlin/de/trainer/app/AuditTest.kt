package de.trainer.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import de.trainer.app.ui.ErrorBookScreen
import de.trainer.app.ui.ExamScreen
import de.trainer.app.ui.ArchiveScreen
import de.trainer.app.ui.LessonOverviewScreen
import de.trainer.app.ui.LessonPartScreen
import de.trainer.app.ui.LessonSectionScreen
import de.trainer.app.ui.OsdExamScreen
import de.trainer.app.ui.OsdListScreen
import de.trainer.app.ui.PatternDetailScreen
import de.trainer.app.ui.PatternMapScreen
import de.trainer.app.ui.ReviewScreen
import de.trainer.app.ui.SettingsScreen
import de.trainer.app.ui.TermScreen
import de.trainer.core.practice.LessonStep
import de.trainer.core.practice.PracticeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Walks through the whole app like a learner: every screen, every part of every written lesson; in each exercise the
 * first question is answered with its own answer and must be accepted. Opt-in (-Paudit=true), it takes minutes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xxhdpi")
class AuditTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var course: Course
    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var where = ""

    @Before fun setUp() {
        assumeTrue(System.getProperty("audit") == "true")
        course = runBlocking { org.robolectric.RuntimeEnvironment.getApplication().container.course.await() }
        rule.setContent { TrainerTheme { screen?.invoke() } }
    }

    private fun show(name: String, content: @Composable () -> Unit) {
        where = name
        try { screen = null; rule.waitForIdle(); screen = content; rule.waitForIdle() }
        catch (e: Throwable) { throw AssertionError("crash at $name", e) }
        scanTexts()
    }

    private fun node(text: String): SemanticsNodeInteraction? =
        rule.onAllNodes(hasText(text, substring = true) and hasClickAction()).fetchSemanticsNodes().takeIf { it.isNotEmpty() }
            ?.let { rule.onAllNodes(hasText(text, substring = true) and hasClickAction())[0] }

    private fun click(text: String): Boolean = try {
        node(text)?.let { n -> runCatching { n.performScrollTo() }; n.performClick(); rule.waitForIdle(); true } ?: false
    }
        catch (e: Throwable) { throw AssertionError("crash at $where after tapping '$text'", e) }

    private fun texts(): List<String> = rule.onAllNodes(androidx.compose.ui.test.isRoot().not() or androidx.compose.ui.test.isRoot(), useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }.orEmpty().map { t -> t.text } }

    private fun waitFor(cond: () -> Boolean): Boolean = runCatching { rule.waitUntil(5_000) { cond() }; true }.getOrDefault(false)

    private fun has(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private val problems = mutableListOf<String>()
    private val seen = mutableSetOf<String>()
    private val latinSentence = Regex("""[A-Za-zÄÖÜäöüß]{2,}[,.!?]?(\s+[A-Za-zÄÖÜäöüß]{2,}[,.!?]?){2,}""")
    private val code = Regex("""\b[A-Z]{2}\d{2}\b""")

    /** every text on screen: no Persian line with a German sentence in it, no internal codes, no markup */
    private fun scanTexts() {
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            (n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null } ?: emptyList()).forEach { t ->
                val s = t.text
                if (!seen.add(s)) return@forEach
                val fa = s.any { it in '\u0600'..'\u06FF' }
                val stripped = s.replace(Regex("\u2066[^\u2069]*\u2069"), "")
                if (fa && latinSentence.containsMatchIn(stripped)) problems += "$where: mixed line «${s.take(90)}»"
                if (code.containsMatchIn(s) && fa) problems += "$where: code in «${s.take(90)}»"
                if (fa && Regex("""\d""").containsMatchIn(stripped.replace(Regex("""[A-Za-zÄÖÜäöüß][\w.\-]*(\s\d+\b)?"""), "")))
                    problems += "$where: latin digits in «${s.take(90)}»"
                if (s.contains("**") || s.contains("<b>") || s.contains("`")) problems += "$where: markup in «${s.take(90)}»"
            }
            n.children.forEach(::walk)
        }
        walk(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode())
    }

    private fun check(ok: Boolean, msg: String) { if (!ok) problems += "$where: $msg" }

    /**
     * Answers a whole exercise like a learner: the 2nd question wrong, all others with their own answer (which must be
     * accepted). Mirrors the drill's queue: outside a test a wrong item comes back 4 questions later.
     */
    private fun runDrill(items: List<de.trainer.core.practice.PracticeItem>, testMode: Boolean): Int {
        val queue = items.toMutableList()
        var pos = 0
        var n = 0
        while (pos < queue.size && n < 200) {
            val it = queue[pos]
            val wrong = pos == 1
            var accepted: Boolean
            if (it.mode == PracticeMode.CHOICE) {
                val opts = it.item.options
                val pick = if (wrong) opts.firstOrNull { o -> !course.checker.checkChoice(it.item.answer, o, it.item.multiCorrect).isCorrect }
                    ?: it.item.answer.primary else it.item.answer.primary
                accepted = course.checker.checkChoice(it.item.answer, pick, it.item.multiCorrect).isCorrect
                val opt = rule.onAllNodes(hasText(pick, substring = false) and hasClickAction())
                if (opt.fetchSemanticsNodes().isEmpty()) { check(false, "option '$pick' not shown (${it.id})"); return n }
                runCatching { opt[0].performScrollTo() }; opt[0].performClick(); rule.waitForIdle()
            } else {
                val field = rule.onAllNodes(hasSetTextAction())
                if (field.fetchSemanticsNodes().isEmpty()) { check(false, "no answer field (${it.id}) at $pos/${queue.size}: " + texts().take(12)); return n }
                val text = if (wrong) "xqz qqq" else it.expected
                accepted = !wrong
                field[0].performTextInput(text); rule.waitForIdle()
                if (!click("بررسی")) { check(false, "no check button (${it.id})"); return n }
            }
            if (accepted) check(has("✔ درست"), "own answer '${it.expected}' not accepted (${it.id})")
            else check(has("✘ نادرست"), "wrong answer not marked wrong (${it.id})")
            if (!click("ادامه")) { check(false, "no continue after feedback (${it.id})"); return n }
            if (!accepted && !testMode) queue.add((pos + 4).coerceAtMost(queue.size), it)
            pos++; n++
            if (System.getProperty("auditLesson").orEmpty().isNotEmpty()) println("AUDIT-TRACE ${it.id} wrong=$wrong accepted=$accepted -> " + texts().filter { t -> t.startsWith("سؤال") || t.startsWith("تمام") })
        }
        return n
    }

    /** The speaking course: every stage of every lesson, from its first screen to its "done" page. */
    @Test fun walkThroughSpeakingCourse() {
        val speak = runBlocking { org.robolectric.RuntimeEnvironment.getApplication().container.speak.await() }
        show("speak home") { de.trainer.app.ui.HomeScreen(speak) {} }
        show("speak review") { de.trainer.app.ui.SpeakReviewScreen(speak) }
        var cards = 0
        for (l in speak.lessons) {
            show("${l.id} lesson") { de.trainer.app.ui.SpeakLessonScreen(speak, l.id) {} }
            check(has("شروع:") || has("ادامه:"), "no start button")
            for (st in l.stages) {
                show("${l.id}/${st.key}") { de.trainer.app.ui.SpeakStageScreen(speak, l.id, st.key, {}, {}) }
                fun loop(max: Int, step: () -> Boolean) { var n = 0; while (!has("بازگشت به صفحهٔ درس") && n++ < max) { if (!step()) { check(false, "stuck: " + texts().take(10)); return } ; scanTexts() } }
                when (st.kind) {
                    de.trainer.core.speak.StageKind.WORDS -> loop(40) { click("بعدی") || click("واژه‌ها تمام شد") }
                    de.trainer.core.speak.StageKind.STORY -> {
                        check(click("مرحلهٔ بعد: با متن"), "no text step"); scanTexts()
                        check(click("مرحلهٔ بعد: سؤال‌ها"), "no question step"); scanTexts()
                        var k = 0
                        loop(40) {
                            val q = l.story.questions[k]
                            val ok = click(if (k % 2 == 0) (if (q.yes) "Ja" else "Nein") else (if (q.yes) "Nein" else "Ja"))
                            check(has(if (k % 2 == 0) "✓ درست" else "جواب درست"), "wrong feedback for ${q.id}")
                            scanTexts()
                            k++
                            ok && (click("سؤال بعد") || click("داستان تمام شد"))
                        }
                    }
                    de.trainer.core.speak.StageKind.SHADOW -> loop(40) { click("جملهٔ بعد") || click("تکرارها تمام شد") }
                    else -> {
                        check(click("شروع"), "no start")
                        var n = 0
                        loop(80) { click("پاسخ"); scanTexts(); n++; cards++; click(if (n == 2) "نشد" else "روان") }
                    }
                }
                check(has("بازگشت به صفحهٔ درس"), "stage ${st.key} did not finish")
            }
        }
        println("AUDIT-SPEAK: ${speak.lessons.size} lessons, $cards cards, ${problems.size} problems")
        problems.forEach { println("AUDIT-PROBLEM $it") }
        java.io.File(System.getProperty("screensDir") ?: "build/screens").also { it.mkdirs() }
            .resolve("audit-speak.txt").writeText(problems.joinToString("\n"))
        assertTrue("${problems.size} problems, see audit-speak.txt", problems.isEmpty())
    }

    @Test fun walkThroughEverything() {

        show("home") { ArchiveScreen(course) {} }
        course.index.course.terms.forEach { t -> show("term ${t.id}") { TermScreen(course, t.id) {} } }
        show("review") { ReviewScreen(course) }
        show("errors") { ErrorBookScreen(course) }
        show("settings") { SettingsScreen(course) }
        show("patterns") { PatternMapScreen(course, null) {} }
        course.bank.patterns.take(30).forEach { p -> show("pattern ${p.id}") { PatternDetailScreen(course, p.id) {} } }
        show("osd list") { OsdListScreen(course) {} }
        course.osd.exams.forEach { e -> show("osd ${e.id}") { OsdExamScreen(course, e.id) } }
        course.index.course.terms.filter { it.id.startsWith("A") }.forEach { t -> show("exam ${t.id}") { ExamScreen(course, t.id) } }

        val only = System.getProperty("auditLesson").orEmpty()
        val lessons = course.index.course.lessons.filter { it.isWritten && (only.isEmpty() || it.id == only) }
        var answered = 0
        for (l in lessons) {
            val secs = course.sections(l.id)
            check(secs.isNotEmpty(), "no sections")
            show("${l.id} overview") { LessonOverviewScreen(course, l.id) {} }
            check(has("شروع درس") || has("ادامه"), "no start button")
            for (s in secs) {
                show("${l.id}/${s.key}") { LessonSectionScreen(course, l.id, s.key, {}) {} }
                for (p in s.parts) {
                    show("${l.id}/${p.key}") { LessonPartScreen(course, l.id, p.key, {}, {}, {}, {}) }
                    when (val st = p.step) {
                        is LessonStep.Teach -> {
                            var n = 0
                            while (!has("شروع تمرین") && n++ < 60) check(click("بعدی") || click("فهمیدم"), "teach: stuck at card $n")
                        }
                        is LessonStep.Vocabulary -> { repeat(3) { click("بلدم") }; check(click("فهرست کامل"), "no list toggle") }
                        is LessonStep.Drill -> {
                            check(click("شروع تمرین"), "no start button")
                            answered += runDrill(st.items, testMode = false)
                            check(has("درست در بار اول"), "no result page after the last question")
                        }
                        is LessonStep.Dialogues -> repeat(l.dialogues.firstOrNull()?.lines?.size ?: 0) { click("شروع گفت‌وگو") || click("جملهٔ بعد") }
                        is LessonStep.MasteryTest -> {
                            check(click("شروع آزمون"), "no start of the test")
                            answered += runDrill(st.items, testMode = true)
                            check(waitFor { has("قبول شدید") || has("هنوز نه") }, "no test result")
                        }
                        else -> {}
                    }
                }
            }
        }
        println("AUDIT: ${lessons.size} lessons, $answered exercises answered, ${problems.size} problems")
        problems.forEach { println("AUDIT-PROBLEM $it") }
        java.io.File(System.getProperty("screensDir") ?: "build/screens").also { it.mkdirs() }
            .resolve("audit.txt").writeText(problems.joinToString("\n"))
        assertTrue("${problems.size} problems, see audit.txt", problems.isEmpty())
    }
}
