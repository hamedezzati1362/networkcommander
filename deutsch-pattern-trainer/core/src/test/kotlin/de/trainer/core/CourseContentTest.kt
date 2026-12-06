package de.trainer.core

import de.trainer.core.check.AnswerChecker
import de.trainer.core.content.CourseIndex
import de.trainer.core.content.CourseLoader
import de.trainer.core.practice.LessonPlanner
import de.trainer.core.practice.LessonStep
import de.trainer.core.practice.ExerciseGuide
import de.trainer.core.practice.sections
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
        assertEquals(2400, c.vocabulary.count { it.variety == null && !it.id.startsWith("WL-") })
        assertTrue(c.vocabulary.count { it.variety == "AT" } >= 70)            // Austrian words (content 1.0.4)
        assertEquals(319, c.vocabulary.count { it.id.startsWith("WL-") })     // official A1/A2 word lists (1.0.5)
        val std = c.vocabulary.filter { it.variety == null }
        assertEquals(std.size, std.map { it.lemma to it.pos }.toSet().size, "duplicate lemma")
        assertEquals(4, c.exams.size)
    }

    @Test fun everyLessonTeachesItsWords() {
        val planner = LessonPlanner(index)
        val ids = mutableSetOf<String>()
        for (lesson in index.course.lessons.filter { it.isWritten }) {
            val steps = planner.plan(lesson)
            val voc = steps.filterIsInstance<LessonStep.Vocabulary>().single()
            assertEquals(lesson.vocabulary!!.newIds.size, voc.words.size, lesson.id)
            val drill = steps.filterIsInstance<LessonStep.Drill>().first { it.key == "vocab" }
            assertTrue(drill.items.size >= voc.words.size * 8 / 10, "${lesson.id}: ${drill.items.size} vocab items")
            drill.items.forEach { assertTrue(ids.add(it.id), "duplicate ${it.id}") }
        }
        // Austrian words are asked as Austrian words
        val at = index.course.vocabulary.first { it.lemma == "Paradeiser" }
        assertEquals("Tomate", at.standardDe)
        assertTrue(de.trainer.core.practice.VocabPractice(index).question(at).contains("اتریشی"))
    }

    @Test fun everyLessonSplitsIntoTopicSections() {
        val planner = LessonPlanner(index)
        val bank = de.trainer.core.patterns.PatternBank.parse(File(System.getProperty("patternBankJson")).readText())
        var mixedItems = 0; var allItems = 0
        for (lesson in index.course.lessons.filter { it.isWritten }) {
            val secs = planner.sections(lesson, bank)
            val plan = planner.plan(lesson)
            // every exercise question of the plan lands in exactly one section, none twice
            val planIds = plan.filterIsInstance<LessonStep.Drill>().flatMap { d -> d.items.map { it.id } }.sorted()
            val secIds = secs.flatMap { it.parts }.mapNotNull { it.step as? LessonStep.Drill }.flatMap { d -> d.items.map { it.id } }.sorted()
            assertEquals(planIds, secIds, lesson.id)
            // one section per pattern, each starting with its teaching part; all explanations kept
            assertEquals(lesson.patterns.size, secs.count { it.key.matches(Regex("p\\d+")) }, lesson.id)
            secs.filter { it.key.startsWith("p") }.forEach { assertTrue(it.parts.first().step is LessonStep.Teach, "${lesson.id}/${it.key}") }
            assertEquals(lesson.explanations.size, secs.flatMap { it.parts }.mapNotNull { it.step as? LessonStep.Teach }.sumOf { it.explanations.size })
            // keys are unique (they are the progress keys)
            val keys = secs.flatMap { s -> s.parts.map { it.key } }
            assertEquals(keys.size, keys.toSet().size, lesson.id)
            assertTrue(secs.last().key == "test" || lesson.mastery == null, lesson.id)
            secs.flatMap { it.parts }.filter { it.step is LessonStep.Drill && it.key != "vocab" }.forEach { p ->
                assertTrue(p.guide!!.example != null, "${lesson.id}/${p.key}")
            }
            mixedItems += secs.filter { it.key == "mixed" }.flatMap { it.parts }.sumOf { it.questions }
            allItems += secIds.size
        }
        // nearly everything is practised under its own pattern
        assertTrue(mixedItems * 100 < allItems * 5, "$mixedItems of $allItems questions only in mixed practice")
        // transformation tasks reach the question (e.g. "حال ← Perfekt")
        val tr = index.course.lessons.filter { it.isWritten }.flatMap { planner.plan(it) }
            .filterIsInstance<LessonStep.Drill>().filter { it.key == "transformation" }.flatMap { it.items }
        assertTrue(tr.count { !it.taskFa.isNullOrBlank() } * 10 >= tr.size * 8)
    }

    @Test fun everyA1A2LessonHasCanDoStatements() {
        val skills = setOf("Hören", "Lesen", "Schreiben", "Sprechen", "Interaktion")
        val ls = index.course.lessons.filter { it.isWritten && it.termId.startsWith("A") }
        assertEquals(80, ls.size)
        ls.forEach { l ->
            assertTrue(l.canDo.size >= 2, l.id)
            l.canDo.forEach { assertTrue(it.skill in skills && it.de.startsWith("Ich kann") && it.fa.isNotBlank(), "${l.id}: $it") }
        }
        // every skill is covered in every term
        ls.groupBy { it.termId }.forEach { (t, xs) -> assertEquals(skills, xs.flatMap { l -> l.canDo.map { it.skill } }.toSet(), t) }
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
