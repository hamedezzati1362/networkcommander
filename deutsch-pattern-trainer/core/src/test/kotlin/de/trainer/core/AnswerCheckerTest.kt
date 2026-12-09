package de.trainer.core

import de.trainer.core.check.AnswerChecker
import de.trainer.core.check.ErrorKind
import de.trainer.core.check.Outcome
import de.trainer.core.content.Answer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnswerCheckerTest {
    private val c = AnswerChecker()
    private fun kinds(expected: String, given: String) = c.compareSentence(expected, given).issues.map { it.kind }

    @Test fun speechWithoutPunctuationIsRight() {
        // what the phone's speech recognition returns for a three-sentence answer
        val r = c.compareSentence("Guten Morgen! Ich heiße Anna Müller. Das ist Ali.", "Guten Morgen Ich heiße Anna Müller das ist Ali")
        assertEquals(Outcome.CORRECT, r.outcome, r.issues.toString())
        // a lower-case noun is still pointed out, but accepted
        val n = c.compareSentence("Das ist der Tisch.", "das ist der tisch")
        assertEquals(Outcome.CORRECT_WITH_WARNING, n.outcome)
        assertEquals(listOf(ErrorKind.CAPITALIZATION), n.issues.map { it.kind })
        // a real word-order mistake is still one
        assertEquals(listOf(ErrorKind.WORD_ORDER), kinds("Ich heiße Anna.", "Anna ich heiße"))
    }

    @Test fun exactIgnoringCasePunctuationSpaces() {
        assertEquals(Outcome.CORRECT, c.compareSentence("Ich helfe dem Besucher.", "  ich helfe dem besucher ").outcome.let {
            // lower-case noun gives a capitalization warning but is accepted
            if (it == Outcome.CORRECT_WITH_WARNING) Outcome.CORRECT else it
        })
        assertEquals(Outcome.CORRECT, c.compareSentence("Ich helfe dem Besucher.", "Ich helfe dem Besucher").outcome)
    }

    @Test fun umlautFallback() {
        assertEquals(Outcome.CORRECT, c.compareSentence("Er fährt nach München.", "Er faehrt nach Muenchen").outcome)
        assertEquals(Outcome.CORRECT, c.compareSentence("Die Straße ist groß.", "Die Strasse ist gross.").outcome)
    }

    @Test fun capitalizationWarning() {
        val r = c.compareSentence("Ich brauche den Zettel.", "Ich brauche den zettel.")
        assertEquals(Outcome.CORRECT_WITH_WARNING, r.outcome)
        assertEquals(listOf(ErrorKind.CAPITALIZATION), r.issues.map { it.kind })
    }

    @Test fun articleCaseError() {
        val r = c.compareSentence("Ich helfe dem Besucher.", "Ich helfe den Besucher.")
        assertEquals(Outcome.WRONG, r.outcome)
        assertEquals(listOf(ErrorKind.ARTICLE_OR_CASE), r.issues.map { it.kind })
    }

    @Test fun conjugationIsNotATypo() {
        assertEquals(listOf(ErrorKind.ENDING), kinds("Anna braucht den Zettel.", "Anna brauche den Zettel."))
        assertEquals(listOf(ErrorKind.ENDING), kinds("Ich sehe den netten Mann.", "Ich sehe den nette Mann."))
    }

    @Test fun umlautSlipIsGrammar() {
        assertEquals(listOf(ErrorKind.STEM_VOWEL), kinds("Er fährt nach Berlin.", "Er fahrt nach Berlin."))
    }

    @Test fun realTypoAccepted() {
        val r = c.compareSentence("Ich brauche den Zettel.", "Ich brauche den Zetel.")
        assertEquals(Outcome.CORRECT_WITH_WARNING, r.outcome)
        assertEquals(ErrorKind.SPELLING, r.issues.single().kind)
    }

    @Test fun wordOrder() {
        val r = c.compareSentence("Heute gehe ich ins Kino.", "Heute ich gehe ins Kino.")
        assertEquals(Outcome.WRONG, r.outcome)
        assertEquals(ErrorKind.WORD_ORDER, r.issues.single().kind)
    }

    @Test fun verbAtEndInSubordinateClause() {
        val r = c.compareSentence("Ich komme nicht, weil ich krank bin.", "Ich komme nicht, weil ich bin krank.")
        assertEquals(ErrorKind.WORD_ORDER, r.issues.single().kind)
    }

    @Test fun missingWord() {
        assertEquals(listOf(ErrorKind.MISSING_WORD), kinds("Lesen Sie das Wort bitte langsam.", "Lesen Sie das Wort langsam."))
    }

    @Test fun alternativesAccepted() {
        val a = Answer(primary = "Ich gehe zum Arzt.", alternatives = listOf("Ich gehe zu dem Arzt."))
        assertEquals(Outcome.CORRECT, c.checkSentence(a, "ich gehe zu dem Arzt").outcome)
    }

    @Test fun comprehensionKeywords() {
        val a = Answer(primary = "Eine lange Schlange", keywords = listOf("lange", "Schlange"))
        assertTrue(c.checkComprehension(a, "Da steht eine lange Schlange.").isCorrect)
        assertTrue(!c.checkComprehension(a, "eine Schlange").isCorrect)
    }

    @Test fun choice() {
        val a = Answer(primary = "dem")
        assertTrue(c.checkChoice(a, "dem").isCorrect)
        assertEquals(ErrorKind.WRONG_CHOICE, c.checkChoice(a, "den").issues.single().kind)
    }
}
