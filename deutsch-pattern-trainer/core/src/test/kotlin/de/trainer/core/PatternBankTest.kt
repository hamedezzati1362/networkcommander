package de.trainer.core

import de.trainer.core.patterns.Answer
import de.trainer.core.patterns.PatternBank
import de.trainer.core.patterns.PatternMastery
import de.trainer.core.patterns.PatternState
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PatternBankTest {
    private val bank by lazy { PatternBank.parse(File(System.getProperty("patternBankJson")).readText()) }
    private val index get() = CourseContentTest.index

    @Test fun bankIsConsistentWithCourse() {
        assertTrue(bank.patterns.size >= 380)
        val lessons = index.lessonsById
        for (p in bank.patterns) {
            assertTrue(p.lessonId in lessons, "${p.id}: lesson ${p.lessonId}")
            assertEquals(lessons.getValue(p.lessonId).termId, p.termId, p.id)
            assertTrue(p.examples.isNotEmpty(), "${p.id} has no example")
        }
        // every grammar topic of the course has at least one pattern
        val covered = bank.patterns.map { it.topicId }.toSet()
        assertEquals(emptyList(), index.course.grammarTopics.map { it.id }.filter { it !in covered })
    }

    @Test fun itemMappingPointsToKnownPatternsTaughtNoLaterThanTheItem() {
        assertTrue(bank.itemPatterns.size > 5000)
        val lessonOfItem = HashMap<String, Int>()
        for (l in index.course.lessons.filter { it.isWritten }) {
            l.exercises.let { ex -> (ex.substitution + ex.expansion + ex.transformation + ex.controlled).flatMap { it.allItems } }
                .forEach { lessonOfItem[it.id] = l.globalIndex }
        }
        for ((item, ids) in bank.itemPatterns) for (id in ids) {
            val p = bank.byId[id] ?: error("$item -> unknown $id")
            lessonOfItem[item]?.let { assertTrue(p.order <= it, "$item uses $id before it is taught") }
        }
    }

    @Test fun masteryNeedsSpacingVarietyAndSpeech() {
        val day = 86_400_000L
        // 4 different sentences, all on one day, typed: not mastered
        val oneDay = (1..6).map { Answer("i${it % 4}", true, false, 1_000L * it) }
        assertEquals(PatternState.PRACTISING, PatternMastery.evaluate("p", oneDay, 0).state)
        // spread over 3 days, one spoken: mastered
        val spread = (0..5).map { Answer("i${it % 4}", true, it == 5, day * (it / 2) + 1) }
        assertEquals(PatternState.MASTERED, PatternMastery.evaluate("p", spread, 0).state)
        // an open error blocks mastery
        assertEquals(PatternState.SHAKY, PatternMastery.evaluate("p", spread, 1).state)
        // then three mistakes in a row: shaky (needs review)
        val slipped = spread + (1..3).map { Answer("i9", false, false, day * 4 + it) }
        assertEquals(PatternState.SHAKY, PatternMastery.evaluate("p", slipped, 0).state)
        assertEquals(PatternState.NEW, PatternMastery.evaluate("p", emptyList(), 0).state)
    }
}
