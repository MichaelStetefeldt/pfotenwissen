package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider

// What the tests of "Leinensalat" share.

/** So small that every place counts as free. */
internal val TINY = Gap(1, 1)

internal fun newGame(dogs: Int, seed: Long) = LeashesState(LeashPuzzle.generate(dogs, seed))

/** A game in which no single move helps, whatever the size of the screen, with its seed. */
internal fun stuckGame(dogs: Int): Pair<LeashesState, Long> = (0L..200L).firstNotNullOf { seed ->
    var state = newGame(dogs, seed)
    while (true) state = state.helpfulMove(TINY)?.let { state.move(it.dog, it.spot, TINY) } ?: break
    (state to seed).takeIf { !state.solved }
}

/** A game with one dog left, the second value, whose leashes still cross others. */
internal fun nearlySolved(dogs: Int, seed: Long): Pair<LeashesState, Int> = (0 until dogs).firstNotNullOf { last ->
    val state = (0 until dogs - 1).map { if (it < last) it else it + 1 }
        .fold(newGame(dogs, seed)) { state, dog -> state.move(dog, state.puzzle.solution[dog], TINY) }
    (state to last).takeIf { !state.solved }
}

internal fun described(start: String) = SemanticsMatcher("described as $start…") { node ->
    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(start) }
}

/** What the one element says that speaks up by itself. */
internal val SemanticsNodeInteractionsProvider.status: String
    get() = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNode().config.let {
        it.getOrNull(SemanticsProperties.ContentDescription)?.single() ?: it[SemanticsProperties.Text].single().text
    }

internal fun SemanticsNodeInteractionsProvider.dog(number: Int) = onNode(described("Hund $number,"))

internal val SemanticsNodeInteraction.center: Offset get() = fetchSemanticsNode().boundsInRoot.center

/** Where [spot] is on the screen, going by dogs whose spots are known. */
internal fun SemanticsNodeInteractionsProvider.onScreen(spot: Spot, state: LeashesState): Offset {
    fun along(way: (Spot) -> Int, at: (Offset) -> Float): Float {
        val low = state.spots.indices.minBy { way(state.spots[it]) }
        val high = state.spots.indices.maxBy { way(state.spots[it]) }
        val from = at(dog(low + 1).center)
        val perUnit = (at(dog(high + 1).center) - from) / (way(state.spots[high]) - way(state.spots[low]))
        return from + (way(spot) - way(state.spots[low])) * perUnit
    }
    return Offset(along(Spot::x, Offset::x), along(Spot::y, Offset::y))
}
