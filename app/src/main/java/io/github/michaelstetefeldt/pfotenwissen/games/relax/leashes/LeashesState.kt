package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import kotlin.math.min

/** One move seen from behind: [dog] came from here. */
internal data class Step(val dog: Int, val from: Spot)

/** One position of a game. Every move gives a new one. */
internal data class LeashesState(
    val puzzle: LeashPuzzle,
    /** By index of the dog. */
    val spots: List<Spot> = puzzle.start,
    val moves: Int = 0,
    /** The way back, the newest move last. */
    val past: List<Step> = emptyList(),
) {
    val tangle: Tangle by lazy { Tangle(puzzle.leashes, spots) }
    val crossings: Int get() = tangle.crossings
    val solved: Boolean get() = crossings == 0

    /** Puts [dog] down at [wish], or beside the dog that already sits there. Without a change it is no move. */
    fun move(dog: Int, wish: Spot, gap: Gap): LeashesState {
        val spot = freeSpot(wish.coerceInside(), spots.filterIndexed { other, _ -> other != dog }, gap)
        if (spot == null || spot == spots[dog]) return this
        return copy(
            spots = spots.with(dog, spot),
            moves = min(moves + 1, MAX_MOVES),
            past = (past + Step(dog, spots[dog])).takeLast(MAX_PAST),
        )
    }

    /** As if the last move had never been, so it does not count as a move either. */
    fun undo(): LeashesState {
        val step = past.lastOrNull() ?: return this
        return copy(spots = spots.with(step.dog, step.from), moves = moves - 1, past = past.dropLast(1))
    }

    /**
     * Version, leashes, spots, moves and the way back, e.g. `1|0,2;1,3|5000,714;…|1|2,8712,2857`. The leashes follow from
     * the seed. They are written down all the same: should another version of the app tie them differently, the spots would
     * belong to another puzzle.
     */
    fun encode(): String = listOf(
        VERSION,
        puzzle.leashes.joinToString(";") { "${it.a},${it.b}" },
        spots.joinToString(";") { "${it.x},${it.y}" },
        moves.toString(),
        past.joinToString(";") { "${it.dog},${it.from.x},${it.from.y}" },
    ).joinToString("|")

    /** Going back all the way must end at the start, and every step of it must lead to a place that is free. */
    private val pastIsTrue: Boolean
        get() {
            var then = spots
            for (step in past.asReversed()) {
                if (step.from in then) return false
                then = then.with(step.dog, step.from)
            }
            return past.size < moves || then == puzzle.start
        }

    companion object {
        /** Enough to think again, and the stored text stays short. */
        const val MAX_PAST = 100
        private const val MAX_MOVES = 99_999
        private const val VERSION = "1"

        /** Longer than any text of [encode]: whatever is longer need not be taken apart. */
        private const val MAX_TEXT = 4_000

        /** The state in [text], or null if it was not written by [encode] for this [puzzle]. */
        fun decode(text: String, puzzle: LeashPuzzle): LeashesState? {
            if (text.length > MAX_TEXT) return null
            val fields = text.split('|')
            if (fields.size != 5) return null
            val spots = numbers(fields[2], perItem = 2)?.map { (x, y) -> Spot(x, y) } ?: return null
            val moves = fields[3].toIntOrNull() ?: return null
            val past = numbers(fields[4], perItem = 3)?.map { (dog, x, y) -> Step(dog, Spot(x, y)) } ?: return null

            if (spots.size != puzzle.dogs || spots.toSet().size != spots.size || !spots.all { it.inside }) return null
            if (moves !in 0..MAX_MOVES || past.size > min(moves, MAX_PAST)) return null
            if (!past.all { it.dog in spots.indices && it.from.inside }) return null
            // Writing it again also compares version and leashes, and turns down "+1", "01" and the like.
            return LeashesState(puzzle, spots, moves, past).takeIf { it.pastIsTrue && it.encode() == text }
        }

        private fun numbers(field: String, perItem: Int): List<List<Int>>? {
            if (field.isEmpty()) return emptyList()
            return field.split(';').map { item ->
                val parts = item.split(',')
                if (parts.size != perItem) return null
                parts.map { it.toIntOrNull() ?: return null }
            }
        }

        private fun List<Spot>.with(dog: Int, spot: Spot): List<Spot> = mapIndexed { i, old -> if (i == dog) spot else old }
    }
}
