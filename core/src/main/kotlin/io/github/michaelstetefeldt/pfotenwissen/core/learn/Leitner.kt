package io.github.michaelstetefeldt.pfotenwissen.core.learn

/** Learning state of one question in the flashcard box ("Karteikasten"). */
data class ReviewState(
    /** 0 = never answered, 1..[Leitner.MAX_BOX] = compartment. */
    val box: Int,
    /** Epoch day on which the question is due again. */
    val dueDay: Long,
    val seen: Int,
    val correct: Int,
    val wrong: Int,
)

/**
 * Leitner system: a correct answer moves the card one compartment up and the next repetition
 * further into the future; a wrong answer moves it back to compartment 1, due today.
 * Spaced repetition and retrieval practice are among the best supported learning techniques.
 *
 * Only answers to due cards move a card up. Extra practice before the due day (a card that came
 * up again in a "Noch eine Runde") is counted, but leaves compartment and due day alone - otherwise
 * a few rounds in one sitting would push a whole chapter to "sicher" and the spacing would be lost.
 */
object Leitner {
    const val MAX_BOX = 5

    /** Days until the next repetition, indexed by compartment (compartment 1 = again today). */
    private val intervalDays = intArrayOf(0, 0, 2, 4, 8, 16)

    /** Compartment from which a question counts as "sicher" (well known). */
    const val SAFE_BOX = 3

    fun intervalFor(box: Int): Int = intervalDays[box.coerceIn(0, MAX_BOX)]

    fun next(previous: ReviewState?, correct: Boolean, today: Long): ReviewState {
        val early = previous != null && previous.box >= 1 && previous.dueDay > today
        val box = when {
            !correct -> 1
            early -> previous!!.box
            else -> ((previous?.box ?: 0).coerceAtLeast(1) + 1).coerceAtMost(MAX_BOX)
        }
        val due = when {
            !correct -> today + intervalFor(1)
            early -> previous!!.dueDay
            else -> today + intervalFor(box)
        }
        return ReviewState(
            box = box,
            dueDay = due,
            seen = (previous?.seen ?: 0) + 1,
            correct = (previous?.correct ?: 0) + if (correct) 1 else 0,
            wrong = (previous?.wrong ?: 0) + if (correct) 0 else 1,
        )
    }

    fun isDue(state: ReviewState?, today: Long): Boolean = state != null && state.box >= 1 && state.dueDay <= today
}
