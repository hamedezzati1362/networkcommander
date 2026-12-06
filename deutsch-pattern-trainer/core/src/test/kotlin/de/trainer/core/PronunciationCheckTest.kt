package de.trainer.core

import de.trainer.core.check.PronunciationCheck
import de.trainer.core.check.PronunciationCheck.Mark
import kotlin.test.Test
import kotlin.test.assertEquals

class PronunciationCheckTest {
    private fun marks(exp: String, vararg h: String) = PronunciationCheck.check(exp, h.toList()).map { it.mark }

    @Test fun allHeard() {
        assertEquals(List(5) { Mark.CLEAR }, marks("Ich wohne in der Stadt.", "ich wohne in der Stadt"))
    }

    @Test fun umlautAndMinimalPairsCount() {
        // "schön" heard as "schon": the vowel was not clear
        assertEquals(listOf(Mark.CLEAR, Mark.CLEAR, Mark.MISSED), marks("Das ist schön.", "das ist schon"))
        assertEquals(listOf(Mark.CLEAR, Mark.CLEAR, Mark.UNCLEAR), marks("Das ist schön.", "das ist schon", "das ist schön"))
    }

    @Test fun omittedAndExtraWords() {
        val w = PronunciationCheck.check("Ich möchte einen Kaffee, bitte.", listOf("ich möchte Kaffee bitte"))
        assertEquals(listOf(Mark.CLEAR, Mark.CLEAR, Mark.MISSED, Mark.CLEAR, Mark.CLEAR), w.map { it.mark })
        assertEquals(80, PronunciationCheck.score(w))
        assertEquals(List(3) { Mark.CLEAR }, marks("Wie geht's dir?", "ja wie geht's dir"))
    }

    @Test fun topHypothesisIsWhatWasHeard() {
        assertEquals(listOf(Mark.UNCLEAR, Mark.CLEAR, Mark.UNCLEAR), marks("Guten Morgen, Anna!", "gute morgen", "guten Morgen Anna"))
        assertEquals(List(2) { Mark.MISSED }, marks("Hallo Tom", ""))
    }
}
