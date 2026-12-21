package io.github.michaelstetefeldt.pfotenwissen.core.learn

import kotlin.math.ceil
import kotlin.random.Random

enum class SessionMode {
    /** New questions with some due repetitions mixed in, explanation after every answer. */
    LEARN,

    /** Only due questions from the flashcard box (wrong answers come back first). */
    REVIEW,
}

data class Candidate(val id: String, val difficulty: Int, val state: ReviewState?)

/** Picks the questions for one round. Pure function, so it can be tested without Android. */
object SessionBuilder {

    /** Share of due repetitions mixed into a learning round. */
    private const val REVIEW_SHARE = 0.3

    fun build(
        candidates: List<Candidate>,
        mode: SessionMode,
        size: Int,
        today: Long,
        random: Random,
    ): List<String> {
        if (size <= 0 || candidates.isEmpty()) return emptyList()
        val due = due(candidates, today)
        return when (mode) {
            SessionMode.REVIEW -> due.take(size).map { it.id }
            SessionMode.LEARN -> {
                val fresh = candidates.filter { it.state == null }
                    // Mostly easier questions first, but not strictly sorted, so rounds stay varied.
                    .map { it to it.difficulty + random.nextDouble() * 1.5 }
                    .sortedBy { it.second }
                    .map { it.first }
                val notDue = candidates.filter { it.state != null && !Leitner.isDue(it.state, today) }
                    .sortedWith(compareBy<Candidate> { it.state!!.dueDay }.thenBy { it.state!!.box })
                val reviewQuota = if (due.isEmpty()) 0 else ceil(size * REVIEW_SHARE).toInt()
                val picked = LinkedHashSet<Candidate>()
                due.take(reviewQuota).forEach { picked += it }
                fresh.forEach { if (picked.size < size) picked += it }
                due.forEach { if (picked.size < size) picked += it }
                notDue.forEach { if (picked.size < size) picked += it }
                picked.toList().shuffled(random).map { it.id }
            }
        }
    }

    /** Due questions, most urgent first: lower compartment, older due date, more mistakes. */
    fun due(candidates: List<Candidate>, today: Long): List<Candidate> =
        candidates.filter { Leitner.isDue(it.state, today) }
            .sortedWith(
                compareBy<Candidate> { it.state!!.box }
                    .thenBy { it.state!!.dueDay }
                    .thenByDescending { it.state!!.wrong },
            )

    /** For "practise anyway" when nothing is due: weakest answered questions first. */
    fun weakest(candidates: List<Candidate>, size: Int, random: Random): List<String> =
        candidates.filter { it.state != null }
            .shuffled(random)
            .sortedWith(compareBy<Candidate> { it.state!!.box }.thenByDescending { it.state!!.wrong })
            .take(size)
            .map { it.id }
}
