package de.trainer.core.srs

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/** What a card trains. The id of the referenced object is stored in [Card.refId]. */
enum class CardKind { VOCAB, PATTERN, ITEM, ERROR }

enum class Rating(val value: Int) { AGAIN(1), HARD(2), GOOD(3), EASY(4) }

data class Card(
    val id: String,
    val kind: CardKind,
    val refId: String,
    val lessonId: String,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReviewMs: Long = 0,
    val dueMs: Long = 0,
) {
    val isNew get() = reps == 0
}

/**
 * FSRS-4.5 scheduler (open spaced-repetition algorithm, default parameters).
 * The content's fixed plan (R1..R5 = day 1,3,6,13,29) is the floor for new material:
 * FSRS takes over once a card has history, so well-known cards are not over-reviewed and
 * weak ones (errors) come back sooner.
 */
class Fsrs(
    private val w: DoubleArray = DEFAULT_W,
    private val requestRetention: Double = 0.9,
    private val maxIntervalDays: Double = 365.0,
) {
    fun retrievability(card: Card, nowMs: Long): Double {
        if (card.isNew || card.stability <= 0) return 0.0
        val t = max(0.0, (nowMs - card.lastReviewMs) / DAY_MS.toDouble())
        return (1 + FACTOR * t / card.stability).pow(DECAY)
    }

    fun review(card: Card, rating: Rating, nowMs: Long): Card {
        val g = rating.value
        val (s, d) = if (card.isNew) {
            w[g - 1] to clampD(w[4] - (g - 3) * w[5])
        } else {
            val r = retrievability(card, nowMs)
            val d0 = card.difficulty
            val dNext = clampD(w[7] * w[4] + (1 - w[7]) * (d0 - w[6] * (g - 3)))
            val sNext = if (g == 1) {
                w[11] * d0.pow(-w[12]) * ((card.stability + 1).pow(w[13]) - 1) * exp(w[14] * (1 - r))
            } else {
                val hard = if (g == 2) w[15] else 1.0
                val easy = if (g == 4) w[16] else 1.0
                card.stability * (exp(w[8]) * (11 - d0) * card.stability.pow(-w[9]) *
                    (exp(w[10] * (1 - r)) - 1) * hard * easy + 1)
            }
            min(sNext, maxIntervalDays * 10) to dNext
        }
        val intervalDays = when {
            g == 1 -> 0.0 // again: back in the same session / today
            card.isNew -> 1.0 // first sighting follows the course plan: R1 = next day
            else -> min(maxIntervalDays, max(1.0, nextInterval(s)))
        }
        val due = nowMs + if (g == 1) 10 * MIN_MS else (intervalDays * DAY_MS).roundToLong()
        return card.copy(
            stability = s, difficulty = d,
            reps = card.reps + 1,
            lapses = card.lapses + if (g == 1 && !card.isNew) 1 else 0,
            lastReviewMs = nowMs, dueMs = due,
        )
    }

    /** Converts a checked answer into a rating: errors => AGAIN, warnings (typo/caps) => HARD. */
    fun ratingFor(correct: Boolean, withWarning: Boolean, fast: Boolean): Rating = when {
        !correct -> Rating.AGAIN
        withWarning -> Rating.HARD
        fast -> Rating.EASY
        else -> Rating.GOOD
    }

    fun nextInterval(stability: Double): Double =
        stability / FACTOR * (requestRetention.pow(1 / DECAY) - 1)

    private fun clampD(d: Double) = min(10.0, max(1.0, d))

    companion object {
        const val DECAY = -0.5
        val FACTOR = 0.9.pow(1 / DECAY) - 1 // = 19/81
        const val MIN_MS = 60_000L
        const val DAY_MS = 86_400_000L
        val DEFAULT_W = doubleArrayOf(
            0.4872, 1.4003, 3.7145, 13.8206, 5.1618, 1.2298, 0.8975, 0.031,
            1.6474, 0.1367, 1.0461, 2.1072, 0.0793, 0.3246, 1.587, 0.2272, 2.8755,
        )
    }
}
