package de.trainer.core

import de.trainer.core.practice.cleanFa
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CleanFaTest {
    @Test fun removesTopicCodes() {
        assertEquals("فعل را در جایگاه دوم بگذارد.", cleanFa("فعل را در جایگاه دوم بگذارد (SB08)."))
        assertEquals("صداهای `sch` را بشناسد (تعمیق).".replace("`", ""), cleanFa("صداهای `sch` را بشناسد (AS03، تعمیق)."))
        assertEquals("الزام و خواسته.", cleanFa("الزام و خواسته؛ مرور VB05."))
        assertEquals("(الفبا، املا)", cleanFa("AS01، AS02 (الفبا، املا)"))
        assertEquals("جملهٔ خبری", cleanFa("ZM01، MD01؛ جملهٔ خبری"))
        assertEquals("Beeilen Sie sich nicht!", cleanFa("Beeilen Sie sich nicht! (+ KS03)."))
        assertEquals("ضمیر بازتابی را انتخاب کند:" to "mich, dich, sich.",
            de.trainer.core.practice.splitGermanTail("ضمیر بازتابی را انتخاب کند: mich، dich، sich."))
    }

    @Test fun noCodesLeftInTheCourse() {
        val idx = CourseContentTest.index
        val leftovers = idx.course.lessons.filter { it.isWritten }.flatMap { l ->
            l.goalsFa + l.patterns.map { it.usageFa } + listOfNotNull(l.preknowledge?.grammarFa, l.preknowledge?.vocabFa)
        }.map(::cleanFa).filter { Regex("""\b[A-Z]{2}\d{2}\b""").containsMatchIn(it) || it.contains("()") }
        assertTrue(leftovers.isEmpty(), leftovers.take(5).joinToString("\n"))
    }
}

class FaSegmentsTest {
    @Test fun germanSentencesGetTheirOwnLine() {
        val s = de.trainer.core.practice.faSegments("فعل‌های بازتابی را بسازد: Ich freue mich. Du fühlst dich gut. سپس ضمیر Dativ را ببینید.")
        assertEquals(3, s.size)
        assertEquals("فعل‌های بازتابی را بسازد:", s[0].text)
        assertTrue(s[1].isGerman && s[1].text == "Ich freue mich. Du fühlst dich gut.", s[1].text)
        assertTrue(!s[2].isGerman && s[2].text.contains("⁦Dativ⁩"), s[2].text)
    }

    @Test fun shortTermsStayInline() {
        val s = de.trainer.core.practice.faSegments("ضمیر بازتابی (mich، dich) را انتخاب کنید.")
        assertEquals(1, s.size)
    }
}
