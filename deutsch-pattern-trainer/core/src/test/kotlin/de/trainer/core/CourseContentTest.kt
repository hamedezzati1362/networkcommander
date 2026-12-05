package de.trainer.core

import de.trainer.core.check.AnswerChecker
import de.trainer.core.content.CourseIndex
import de.trainer.core.content.CourseLoader
import de.trainer.core.practice.LessonPlanner
import de.trainer.core.practice.LessonStep
import de.trainer.core.practice.PracticeBuilder
import de.trainer.core.practice.PracticeMode
import de.trainer.core.practice.ProductionEvaluator
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Runs the real course file through the app logic: every item must be answerable with its own answer. */
class CourseContentTest {
    companion object {
        val index: CourseIndex by lazy {
            CourseIndex(CourseLoader.parse(File(System.getProperty("courseJson")).readText()))
        }
    }

    @Test fun parsesWholeCourse() {
        val c = index.course
        assertEquals(10, c.terms.size)
        assertEquals(200, c.lessons.size)
        assertEquals(80, c.lessons.count { it.isWritten })
        assertEquals(2400, c.vocabulary.size)
        assertEquals(4, c.exams.size)
    }

    @Test fun everyItemAcceptsItsOwnAnswer() {
        val checker = AnswerChecker(index.course.matching)
        val planner = LessonPlanner(index)
        var n = 0
        for (lesson in index.course.lessons.filter { it.isWritten }) {
            for (step in planner.plan(lesson)) {
                val items = when (step) {
                    is LessonStep.Drill -> step.items
                    is LessonStep.MasteryTest -> step.items
                    is LessonStep.ReadingListening -> step.items
                    else -> emptyList()
                }
                for (p in items) {
                    val r = checker.check(p.item, p.item.answer.primary)
                    assertTrue(r.isCorrect, "${p.id}: own answer rejected ${r.issues}")
                    n++
                }
            }
        }
        assertTrue(n > 8000, "only $n items")
    }

    @Test fun substitutionCuesAreNoLongerTrivial() {
        val b = PracticeBuilder(index)
        var total = 0; var oral = 0; var other = 0
        for (l in index.course.lessons.filter { it.isWritten }) for (blk in l.exercises.substitution) {
            for (p in b.fromBlock(blk, "substitution", l.id)) {
                total++
                if (p.preferSpeech) oral++ else other++
                // the learner never sees the answer verbatim as prompt + cue
                if (!p.preferSpeech) assertTrue(p.promptDe != p.expected, p.id)
            }
        }
        println("substitution: total=$total thinking(base form or genuine change)=$other oral-drill=$oral")
        assertTrue(other * 100 / total >= 35, "only $other of $total need a grammatical decision")
    }

    @Test fun baseFormCues() {
        val b = PracticeBuilder(index)
        assertEquals("der Besucher", b.baseFormCue("dem Besucher"))
        assertEquals("die Frau", b.baseFormCue("der Frau"))
        assertEquals("das Kind", b.baseFormCue("dem Kind"))
        assertEquals("die Kinder", b.baseFormCue("den Kindern"))
        assertEquals("mein Vater", b.baseFormCue("meinem Vater"))
        assertEquals("meine Eltern", b.baseFormCue("meinen Eltern"))
        assertEquals("auf + das Sofa", b.baseFormCue("auf dem Sofa"))
        assertEquals("(warm)", b.baseFormCue("warmen"))
        assertEquals("(arbeiten)", b.baseFormCue("arbeitet"))
        assertEquals("(ihr)", b.baseFormCue("euch"))
    }

    @Test fun patternAnchorsExist() {
        val withAnchors = index.course.lessons.filter { it.isWritten }.flatMap { it.patterns }
            .count { ProductionEvaluator.anchors(it).isNotEmpty() }
        assertTrue(withAnchors > 100, "anchors for $withAnchors patterns")
    }
}
