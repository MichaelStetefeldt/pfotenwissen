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
 */
object Leitner {
    const val MAX_BOX = 5

    /** Days until the next repetition, indexed by compartment. */
    private val intervalDays = intArrayOf(0, 1, 2, 4, 8, 16)

    /** Compartment from which a question counts as "sicher" (well known). */
    const val SAFE_BOX = 3

    fun intervalFor(box: Int): Int = intervalDays[box.coerceIn(0, MAX_BOX)]

    fun next(previous: ReviewState?, correct: Boolean, today: Long): ReviewState {
        val base = (previous?.box ?: 0).coerceAtLeast(1)
        val box = if (correct) (base + 1).coerceAtMost(MAX_BOX) else 1
        val due = if (correct) today + intervalFor(box) else today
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
