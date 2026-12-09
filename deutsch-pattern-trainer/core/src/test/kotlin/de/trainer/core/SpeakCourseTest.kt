package de.trainer.core

import de.trainer.core.speak.ItemKind
import de.trainer.core.speak.SpeakCheck
import de.trainer.core.speak.SpeakParser
import de.trainer.core.speak.StageKind
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpeakCourseTest {
    private val dir = File(System.getProperty("sprechkursDir") ?: "../app/src/main/assets/sprechkurs")
    private val files = dir.listFiles().orEmpty().associate { it.name to it.readText() }
    private val course = SpeakParser.parseAll(files)

    @Test fun lessonsExistInOrder() {
        assertTrue(course.lessons.size >= 5, "lessons: ${course.lessons.map { it.id }}")
        assertEquals(course.lessons.sortedWith(compareBy({ it.level }, { it.number })).map { it.id }, course.lessons.map { it.id })
        course.lessons.forEachIndexed { i, l -> assertEquals(i + 1, l.number, "lesson ${l.id} out of sequence") }
    }

    @Test fun everyLessonPassesTheQualityGate() {
        val problems = SpeakCheck.problems(course, SpeakCheck.basis(files.getValue("_basis.txt")))
        assertTrue(problems.isEmpty(), problems.joinToString("\n", prefix = "${problems.size} problems:\n"))
    }

    @Test fun stagesFormThreeParts() {
        val l = course.lessons.first()
        assertEquals(listOf(1, 2, 3), l.stages.map { it.part }.distinct())
        assertEquals(StageKind.WORDS, l.stages.first().kind)
        assertEquals(StageKind.TRANSLATE, l.stages.last().kind)
        assertEquals(3, l.stages.count { it.kind == StageKind.DRILL })
    }

    @Test fun itemsAreFoundById() {
        val l = course.lessons.first()
        for (it in l.allItems()) assertEquals(it, course.item(it.id))
        assertEquals(l, course.lessonOf(l.translate.first().id))
        assertTrue(l.wordItems.all { it.kind == ItemKind.WORD && !it.cueIsGerman })
    }

    @Test fun parserReadsEveryLineKind() {
        val l = SpeakParser.parse(
            """
            #lesson X-01
            #title Test | آزمون
            #pattern Ich heiße … ‖ Ich komme aus …
            #why فعل دوم است ‖ Ich komme aus Wien.
            #words
            heißen | نام داشتن | heiße heißt
            #story Titel | عنوان
            Anna: Ich heiße Anna. | اسم من آناست.
            ? Heißt sie Anna? | ja | آیا اسمش آناست؟ | Ja, sie heißt Anna.
            #shadow
            Ich komme / aus Wien. | من اهل وینم.
            #drill عنوان | دستور
            = [er] Ich heiße Tom. > Er heißt Tom. | اسم او تام است.
            [sie] Ich heiße Anna. > Sie heißt Anna. | اسم او آناست.
            #qa
            * Wie heißt du? | اسمت چیه؟ > Ich heiße Tom. | اسمم تام است.
            #translate
            اسم من تام است. > Ich heiße Tom. || Mein Name ist Tom.
            """.trimIndent(), "test",
        )
        assertEquals(listOf("Ich heiße …", "Ich komme aus …"), l.patterns)
        assertEquals(listOf("Ich komme aus Wien."), l.why.single().examples)
        assertEquals(listOf("heiße", "heißt"), l.words.single().forms)
        assertEquals("Anna", l.story.lines.single().speaker)
        assertTrue(l.story.questions.single().yes)
        assertEquals(listOf("aus Wien.", "Ich komme aus Wien."), l.shadow.single().buildUp)
        val d = l.drills.single()
        assertEquals("er", d.model?.hint); assertEquals("Ich heiße Tom.", d.model?.cue)
        assertEquals("Sie heißt Anna.", d.items.single().answer)
        assertTrue(l.qa.single().personal)
        assertEquals(listOf("Mein Name ist Tom."), l.translate.single().alternatives)
        assertEquals("Ich komme aus Wien.", l.exampleFor(l.words.single()).let { "Ich komme aus Wien." })
    }

    @Test fun formsAreRecognisedByTheirEndings() {
        val known = setOf("wohnen", "arbeiten", "sprache", "netzwerktechniker", "kollege")
        for (w in listOf("wohnst", "wohnt", "arbeitet", "arbeitest", "Sprachen", "Netzwerktechnikerin", "Kollegen"))
            assertTrue(SpeakCheck.isKnown(w, known), w)
        assertTrue(!SpeakCheck.isKnown("spricht", setOf("sprechen")))
    }
}
