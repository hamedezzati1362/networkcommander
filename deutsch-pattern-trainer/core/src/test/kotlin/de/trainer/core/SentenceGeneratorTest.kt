package de.trainer.core

import de.trainer.core.gen.Person
import de.trainer.core.gen.SentenceGenerator
import de.trainer.core.gen.Template
import de.trainer.core.gen.VerbForms
import de.trainer.core.patterns.PatternBank
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SentenceGeneratorTest {
    private val index get() = CourseContentTest.index
    private val bank by lazy { PatternBank.parse(File(System.getProperty("patternBankJson")).readText()) }
    private val gen by lazy { SentenceGenerator(index, bank) }
    private fun verb(lemma: String) = VerbForms(index.course.vocabulary.first { it.isVerb && it.lemma == lemma })

    @Test fun conjugation() {
        fun all(l: String) = Person.entries.filter { it != Person.SIE_SG && it != Person.SIE_FORMAL }.joinToString(" ") { verb(l).present(it) }
        assertEquals("arbeite arbeitest arbeitet arbeiten arbeitet arbeiten", all("arbeiten"))
        assertEquals("fahre fährst fährt fahren fahrt fahren", all("fahren"))
        assertEquals("lese liest liest lesen lest lesen", all("lesen"))
        assertEquals("esse isst isst essen esst essen", all("essen"))
        assertEquals("halte hältst hält halten haltet halten", all("halten"))
        assertEquals("öffne öffnest öffnet öffnen öffnet öffnen", all("öffnen"))
        assertEquals("heiße heißt heißt heißen heißt heißen", all("heißen"))
        assertEquals("wandere wanderst wandert wandern wandert wandern", all("wandern"))
        assertEquals("stehe stehst steht stehen steht stehen", all("aufstehen"))
        assertEquals("auf", verb("aufstehen").prefix)
        assertEquals("gib", verb("geben").imperativeDu())
        assertEquals("lies", verb("lesen").imperativeDu())
        assertEquals("fahr", verb("fahren").imperativeDu())
        assertEquals("fahre", verb("fahren").imperativeDuAlternative())
        assertEquals("erziehe", verb("erziehen").imperativeDu())
        assertEquals(null, verb("geben").imperativeDuAlternative())
        assertEquals("arbeite", verb("arbeiten").imperativeDu())
        assertEquals("nimm", verb("nehmen").imperativeDu())
    }

    @Test fun idsRoundTripAndMapToPatterns() {
        val r = Random(7)
        var n = 0
        for (p in bank.patterns.filter { gen.supports(it.id) }) {
            for (g in gen.generate(p.id, frontier = 80, count = 5, random = r)) {
                assertTrue(p.id in g.patternIds)
                assertEquals(g, gen.fromId(g.id)?.copy(newWordIds = g.newWordIds))
                assertTrue(p.id in gen.patternsOfId(g.id))
                n++
            }
        }
        assertTrue(n > 60, "only $n sentences")
    }

    @Test fun dumpSamples() {
        val out = StringBuilder()
        val r = Random(42)
        for (p in bank.patterns.filter { gen.supports(it.id) }) {
            out.appendLine("## ${p.id} ${p.formula}")
            gen.generate(p.id, frontier = 80, count = 8, random = r).forEach { out.appendLine("${it.cueDe}  =>  ${it.answer}   ${if (it.newWordIds.isNotEmpty()) "[NEW ${it.newWordIds}]" else ""}") }
        }
        out.appendLine("frames: ${gen.frames.values.sumOf { it.size }} verbs: ${gen.frames.size}")
        // every frame once per template (rotating persons) for an external grammar check
        val all = StringBuilder()
        var k = 0
        for (f in gen.frames.values.flatten()) for (t in Template.entries) {
            gen.build(t, f, Person.entries[k++ % Person.entries.size], k)?.let { all.appendLine(it.answer) }
        }
        File(System.getProperty("java.io.tmpdir"), "generated_all.txt").writeText(all.toString())
        File(System.getProperty("java.io.tmpdir"), "generated_samples.txt").writeText(out.toString())
    }
}
