package de.trainer.core

import de.trainer.core.srs.Card
import de.trainer.core.srs.CardKind
import de.trainer.core.srs.Fsrs
import de.trainer.core.srs.Rating
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FsrsTest {
    private val f = Fsrs()
    private val day = Fsrs.DAY_MS

    @Test fun firstReviewIsNextDayLikeCoursePlan() {
        val c = f.review(Card("c", CardKind.VOCAB, "v", "l"), Rating.GOOD, 0)
        assertEquals(day, c.dueMs)
    }

    @Test fun intervalsGrowWhenRemembered() {
        var c = f.review(Card("c", CardKind.VOCAB, "v", "l"), Rating.GOOD, 0)
        var last = 0L
        repeat(4) {
            val now = c.dueMs
            c = f.review(c, Rating.GOOD, now)
            val interval = c.dueMs - now
            assertTrue(interval > last, "interval should grow: $interval <= $last")
            last = interval
        }
    }

    @Test fun lapseComesBackSoon() {
        var c = f.review(Card("c", CardKind.ERROR, "e", "l"), Rating.GOOD, 0)
        c = f.review(c, Rating.GOOD, c.dueMs)
        val failed = f.review(c, Rating.AGAIN, c.dueMs)
        assertEquals(1, failed.lapses)
        assertTrue(failed.dueMs - failed.lastReviewMs < day)
        assertTrue(failed.stability < c.stability)
    }
}
