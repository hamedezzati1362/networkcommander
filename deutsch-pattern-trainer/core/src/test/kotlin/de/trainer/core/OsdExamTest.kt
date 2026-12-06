package de.trainer.core

import de.trainer.core.osd.OsdExam
import de.trainer.core.osd.OsdFile
import de.trainer.core.osd.OsdScoring
import de.trainer.core.osd.OsdTask
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OsdExamTest {
    private val file: OsdFile = OsdScoring.parse(File(System.getProperty("osdJson")).readText())
    private val za1 = file.exams.first { it.level == "A1" }
    private val za2 = file.exams.first { it.level == "A2" }
    private fun OsdExam.task(id: String): OsdTask = subtests.flatMap { it.tasks }.first { it.id == id }

    @Test fun `exam structure matches the ÖSD format`() {
        // ZA1: Lesen 30 + Hören 30 + Schreiben 15 = 75 written, 25 oral
        assertEquals(mapOf("lesen" to 30, "hoeren" to 30, "schreiben" to 15, "sprechen" to 25),
            za1.subtests.associate { it.key to it.maxPoints })
        assertEquals(listOf(25, 10, 20, 10), za1.subtests.map { it.minutes })
        // ZA2: Lesen 25 + Hören 30 + Schreiben 15 = 70 written, 20 oral
        assertEquals(mapOf("lesen" to 25, "hoeren" to 30, "schreiben" to 15, "sprechen" to 20),
            za2.subtests.associate { it.key to it.maxPoints })
        assertEquals(listOf(30, 15, 30, 10), za2.subtests.map { it.minutes })
        assertTrue(za2.passApproximate)
        assertFalse(za1.passApproximate)
    }

    @Test fun `three sets per level, all in the same format`() {
        assertEquals(listOf(3, 3), listOf("A1", "A2").map { l -> file.exams.count { it.level == l } })
        file.exams.forEach { x ->
            val ref = if (x.level == "A1") za1 else za2
            assertEquals(ref.subtests.map { it.key to it.maxPoints }, x.subtests.map { it.key to it.maxPoints }, x.id)
            assertEquals(ref.subtests.flatMap { s -> s.tasks.map { it.type } }, x.subtests.flatMap { s -> s.tasks.map { it.type } }, x.id)
            // every objective task can be fully solved with its own key
            x.subtests.flatMap { it.tasks }.filter { it.type !in setOf("email", "speak") }.forEach { t ->
                assertEquals(t.points, OsdScoring.score(t, t.items.associate { it.id to it.answer.let { a -> if (t.type in setOf("grid", "multiselect")) a else a.take(1) } }), t.id)
            }
        }
        val ids = file.exams.flatMap { x -> x.subtests.flatMap { s -> s.tasks.map { it.id } } }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun `objective tasks use the official point tables`() {
        val l1 = za1.task("za1-l1")
        val all = l1.items.associate { it.id to it.answer }
        assertEquals(10, OsdScoring.score(l1, all))
        assertEquals(8, OsdScoring.score(l1, all - l1.items.first().id))
        assertEquals(0, OsdScoring.score(l1, emptyMap()))
        // 6 true/false items: 5 right -> 8, 1 right -> 0
        val l2 = za1.task("za1-l2")
        val tf = l2.items.associate { it.id to it.answer }
        assertEquals(10, OsdScoring.score(l2, tf))
        assertEquals(8, OsdScoring.score(l2, tf - l2.items[0].id))
        assertEquals(0, OsdScoring.score(l2, mapOf(l2.items[0].id to l2.items[0].answer)))
        // ZA2 reading 1: 5 headings -> 15
        val z = za2.task("za2-l1")
        assertEquals(15, OsdScoring.score(z, z.items.associate { it.id to it.answer }))
        assertEquals(9, OsdScoring.score(z, z.items.take(3).associate { it.id to it.answer }))
    }

    @Test fun `fill answers tolerate case and punctuation but not wrong numbers`() {
        val h2 = za1.task("za1-h2")
        val right = mapOf("za1-h2-1" to listOf("mittwoch"), "za1-h2-2" to listOf("23"), "za1-h2-3" to listOf("17.30"),
            "za1-h2-4" to listOf("Foto"), "za1-h2-5" to listOf("0732 48 15 90"))
        assertEquals(10, OsdScoring.score(h2, right))
        assertEquals(8, OsdScoring.score(h2, right + ("za1-h2-5" to listOf("0732 48 15 91"))))
    }

    @Test fun `form of 10 answers gives 5 points`() {
        val s1 = za1.task("za1-s1")
        val all = s1.items.associate { it.id to it.answer.take(1) }
        assertEquals(5, OsdScoring.score(s1, all))
        assertEquals(4, OsdScoring.score(s1, all - s1.items[0].id))   // 9 -> 4
        assertEquals(3, OsdScoring.score(s1, all - s1.items[0].id - s1.items[1].id - s1.items[2].id)) // 7 -> 3
    }

    @Test fun `multiselect penalises over-marking`() {
        val h1 = za2.task("za2-h1")
        val item = h1.items.single()
        val wrong = h1.options.first { it !in item.answer }
        assertEquals(10, OsdScoring.score(h1, mapOf(item.id to item.answer)))
        assertEquals(7, OsdScoring.score(h1, mapOf(item.id to item.answer.take(3))))
        assertEquals(7, OsdScoring.score(h1, mapOf(item.id to item.answer + wrong)))   // 5 marks: 10 - 3
        val wrong2 = h1.options.filter { it !in item.answer }.take(2)
        assertEquals(0, OsdScoring.score(h1, mapOf(item.id to item.answer + wrong2))) // > 5 marks
    }

    @Test fun `grid gives 2, 1 or 0 per row`() {
        val h3 = za2.task("za2-h3")
        val all = h3.items.associate { it.id to it.answer }
        assertEquals(10, OsdScoring.score(h3, all))
        val first = h3.items[0]
        val extra = h3.options.first { it !in first.answer }
        assertEquals(9, OsdScoring.score(h3, all + (first.id to first.answer + extra)))
        assertEquals(8, OsdScoring.score(h3, all + (first.id to listOf(extra))))
    }

    @Test fun `module pass needs total and every subtest minimum`() {
        val pts = za1.subtests.flatMap { it.tasks }.associate { it.id to it.points }
        val (w, o) = OsdScoring.evaluate(za1, pts)
        assertTrue(w.passed); assertEquals("sehr gut", w.grade); assertEquals(75, w.points)
        assertTrue(o.passed)
        // full reading and writing, nothing in listening: 45 points, but Hören < 6 fails the module
        val noListening = pts.filterKeys { !it.startsWith("za1-h") }
        val (w2, _) = OsdScoring.evaluate(za1, noListening)
        assertEquals(45, w2.points)
        assertFalse(w2.passed)
        assertEquals(listOf("hoeren"), w2.failedMinimums)
        // e-mail below 4 points fails the written module even with a high total
        val (w3, _) = OsdScoring.evaluate(za1, pts + ("za1-s2" to 3))
        assertFalse(w3.passed)
        assertNull(w3.grade)
        // grade bands
        val (w4, _) = OsdScoring.evaluate(za1, pts + ("za1-l1" to 0) + ("za1-h1" to 0))
        assertEquals(55, w4.points); assertEquals("bestanden", w4.grade)
    }

    @Test fun `examiner reply is parsed and clamped`() {
        val t = za2.task("za2-s1")
        val v = OsdScoring.parseExaminer(t, "Hier: {\"points\":[6,9,2,1],\"corrected\":\"Lieber Paul, …\",\"commentFa\":\"خوب\"}")
        assertNotNull(v)
        assertEquals(listOf(6, 4, 2, 1), v.points)
        assertEquals(13, OsdScoring.scaleRubric(t, v.points))
        assertNull(OsdScoring.parseExaminer(t, "no json"))
        assertNull(OsdScoring.parseExaminer(t, "{\"points\":[1]}"))
        assertTrue(OsdScoring.examinerPrompt(t, "A2").contains("ÖSD Zertifikat A2"))
        assertEquals(5, OsdScoring.wordCount("Lieber Paul, ich komme gern!"))
    }
}
