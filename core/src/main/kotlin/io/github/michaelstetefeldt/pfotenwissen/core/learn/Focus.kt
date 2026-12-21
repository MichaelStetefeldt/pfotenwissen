package io.github.michaelstetefeldt.pfotenwissen.core.learn

import kotlin.random.Random

/**
 * The learner's chosen focus ("Wunschfokus"): topics (tags) and chapters (categories) are combined
 * with OR, difficulty levels restrict additionally. An empty focus means "everything mixed".
 */
data class Focus(
    val tags: Set<String> = emptySet(),
    val categories: Set<String> = emptySet(),
    val difficulties: Set<Int> = emptySet(),
) {
    val isEmpty: Boolean get() = tags.isEmpty() && categories.isEmpty() && difficulties.isEmpty()

    fun matches(itemTags: Collection<String>, category: String, difficulty: Int?): Boolean {
        val themeFilter = tags.isNotEmpty() || categories.isNotEmpty()
        val themeMatch = !themeFilter || itemTags.any { it in tags } || category in categories
        val difficultyMatch = difficulties.isEmpty() || difficulty == null || difficulty in difficulties
        return themeMatch && difficultyMatch
    }
}

/** Order of answer options as shown on screen; [order] maps display index -> original index. */
data class AnswerOrder(val order: List<Int>) {
    fun toOriginal(displayIndex: Int): Int = order[displayIndex]
    fun toDisplay(originalIndex: Int): Int = order.indexOf(originalIndex)

    companion object {
        fun shuffled(count: Int, random: Random): AnswerOrder = AnswerOrder((0 until count).shuffled(random))
    }
}

object AnswerCheck {
    /** Multiple choice is all-or-nothing: exactly the correct options must be selected. */
    fun isCorrect(selectedOriginal: Set<Int>, correctOriginal: Set<Int>): Boolean =
        selectedOriginal.isNotEmpty() && selectedOriginal == correctOriginal
}
