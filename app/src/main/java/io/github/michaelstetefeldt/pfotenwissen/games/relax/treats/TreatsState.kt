// Based on compose-multiplatform-2048 (https://github.com/alexjlockwood/compose-multiplatform-2048, commit a6943ee):
// viewmodel/GameViewModel.kt, domain/Tile.kt, domain/GridTile.kt, domain/GridTileMovement.kt.
// Copyright (c) 2020 Alex Lockwood. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: immutable states with moves to take back, repeatable random numbers, a text format with strict reading.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom

/**
 * The rules of "Leckerli 2048": the game at one moment, every move gives a new one. Fields are counted row by row from
 * the top left, 0 stands for an empty field.
 */
@ConsistentCopyVisibility
data class TreatsState private constructor(
    private val seed: Long,
    /** How many moves led here. One that was taken back does not count, see [dealer]. */
    val moves: Int,
    /** The boards of the last moves, the newest last: [undo] goes back through them. */
    private val boards: List<Board>,
) {
    val numbers: List<Int> get() = boards.last().numbers

    /** The sum of all numbers that came from merging. */
    val points: Int get() = boards.last().points

    val highest: Int get() = numbers.max()

    val canUndo: Boolean get() = boards.size > 1

    /** No direction moves anything any more. */
    val stuck: Boolean get() = Direction.entries.none { boards.last().slide(it).moved }

    /** Slides everything towards [direction] and deals a new number; null if nothing moves. */
    fun move(direction: Direction): TreatsMove? {
        val slid = boards.last().slide(direction)
        if (!slid.moved) return null
        val dealt = slid.board.deal(dealer(seed, moves + 1))
        return TreatsMove(
            after = copy(moves = moves + 1, boards = (boards + dealt).takeLast(UNDO_STEPS + 1)),
            slides = slid.slides,
            merged = slid.merged,
            dealt = dealt.numbers.indices.first { dealt.numbers[it] != slid.board.numbers[it] },
            gained = dealt.points - points,
        )
    }

    /** The state before the last move; null at the start and once [UNDO_STEPS] moves have been taken back in a row. */
    fun undo(): TreatsState? = if (canUndo) copy(moves = moves - 1, boards = boards.dropLast(1)) else null

    /** The move that led here, to show it backwards; null if it is no longer known. */
    fun lastMove(): TreatsMove? = undo()?.let { before ->
        Direction.entries.firstNotNullOfOrNull { before.move(it)?.takeIf { move -> move.after.numbers == numbers } }
    }

    fun encode(): String = (listOf(FORMAT, "$moves") + boards.map { it.encode() }).joinToString("|")

    companion object {
        const val SIZE = 4

        /** The highest number that fits on the board: 4, 8, 16 … 131072 would fill it completely. */
        const val HIGHEST = 131072
        const val GOAL = 2048
        const val UNDO_STEPS = 20

        private const val START_NUMBERS = 2
        private const val FORMAT = "1"

        fun start(seed: Long): TreatsState {
            val random = dealer(seed, move = 0)
            val empty = Board(List(SIZE * SIZE) { 0 }, points = 0)
            return TreatsState(seed, moves = 0, boards = listOf((1..START_NUMBERS).fold(empty) { board, _ -> board.deal(random) }))
        }

        /** Reads what [encode] wrote. Null if it does not fit together: it may come from another version of the app. */
        fun decode(text: String, seed: Long): TreatsState? {
            val parts = text.split('|')
            if (parts.size !in 3..3 + UNDO_STEPS || parts[0] != FORMAT) return null
            val moves = parts[1].toIntOrNull() ?: return null
            val boards = parts.drop(2).map { Board.decode(it) ?: return null }
            val movesOfOldest = moves - (boards.size - 1)
            if (movesOfOldest < 0 || !boards.first().fitsAfter(movesOfOldest)) return null
            if (boards.zipWithNext().any { (before, after) -> !before.leadsTo(after) }) return null
            // Only one way to write a state: "+5", "05" or other digits than ours were not written by encode.
            return TreatsState(seed, moves, boards).takeIf { it.encode() == text }
        }

        /** The step of a number: 1 for 2, 2 for 4, 3 for 8 … 17 for 131072, and 0 for an empty field. */
        fun level(number: Int): Int = if (number == 0) 0 else number.countTrailingZeroBits()

        /**
         * Random numbers for one move. They only depend on the seed and on which move it is, so the same move deals the
         * same number again: after taking it back, and when the game goes on another day.
         */
        private fun dealer(seed: Long, move: Int) = StableRandom(StableRandom(seed).nextLong() + move)
    }

    /** What lies on the board, and the points up to then. */
    private data class Board(val numbers: List<Int>, val points: Int) {

        class Slid(val board: Board, val slides: List<Slide>, val merged: Set<Int>) {
            val moved: Boolean get() = slides.any { it.from != it.to }
        }

        /** Line by line, from the edge the numbers slide towards: each merges at most once, and those in front come first. */
        fun slide(direction: Direction): Slid {
            val after = MutableList(numbers.size) { 0 }
            val slides = mutableListOf<Slide>()
            val merged = mutableSetOf<Int>()
            for (line in lines(direction)) {
                var free = 0
                for (from in line) {
                    val number = numbers[from]
                    if (number == 0) continue
                    val inFront = line.getOrNull(free - 1)
                    val to = if (inFront != null && after[inFront] == number && inFront !in merged) {
                        inFront.also { merged += it }
                    } else {
                        line[free++]
                    }
                    after[to] += number
                    slides += Slide(number, from, to)
                }
            }
            return Slid(Board(after, points + merged.sumOf { after[it] }), slides, merged)
        }

        /** A 2, or a 4 every tenth time, on one of the empty fields. */
        fun deal(random: StableRandom): Board {
            val empty = numbers.indices.filter { numbers[it] == 0 }
            val field = empty[random.nextInt(empty.size)]
            val number = if (random.nextInt(10) == 0) 4 else 2
            return copy(numbers = numbers.mapIndexed { i, old -> if (i == field) number else old })
        }

        fun encode(): String = "$points:" + numbers.joinToString("") { level(it).toString(LEVEL_DIGITS) }

        /** Whether one move turns this board into [after], wherever the new number lies. */
        fun leadsTo(after: Board): Boolean = Direction.entries.any { direction ->
            val slid = slide(direction)
            val changed = numbers.indices.filter { slid.board.numbers[it] != after.numbers[it] }
            slid.moved && slid.board.points == after.points &&
                changed.size == 1 && slid.board.numbers[changed[0]] == 0 && after.numbers[changed[0]] in DEALT
        }

        /**
         * Whether [moves] moves can lead to this board and its points. Each move deals one number and the start two of
         * them, so the sum tells how many were a 4; a number n has room for n / 4 of them. A number 2^k made of twos alone
         * brought (k - 1) * 2^k points on its way, and every 4 that was dealt saved a merge worth 4. More than
         * 4 + 8 + … + [HIGHEST] never lies on the board.
         */
        fun fitsAfter(moves: Int): Boolean {
            val sum = numbers.sumOf { it.toLong() }
            val dealt = moves.toLong() + START_NUMBERS
            val fours = sum / 2 - dealt
            return sum < 2L * HIGHEST && fours in 0..numbers.sumOf { it / 4L } &&
                points.toLong() == numbers.sumOf { (level(it) - 1L) * it } - 4 * fours &&
                // The number dealt last has not merged yet, and there is always one more.
                numbers.any { it in DEALT } && numbers.count { it > 0 } >= 2
        }

        companion object {
            private const val LEVEL_DIGITS = 18
            private val DEALT = setOf(2, 4)

            fun decode(text: String): Board? {
                val (points, levels) = text.split(':').takeIf { it.size == 2 } ?: return null
                if (levels.length != SIZE * SIZE) return null
                val numbers = levels.map { digit ->
                    val level = digit.digitToIntOrNull(LEVEL_DIGITS) ?: return null
                    if (level == 0) 0 else 1 shl level
                }
                return Board(numbers, points.toIntOrNull() ?: return null)
            }

            /** The fields of every row or column, beginning at the edge that [direction] points to. */
            private fun lines(direction: Direction): List<List<Int>> = List(SIZE) { line ->
                List(SIZE) { step ->
                    when (direction) {
                        Direction.LEFT -> line * SIZE + step
                        Direction.RIGHT -> line * SIZE + SIZE - 1 - step
                        Direction.UP -> step * SIZE + line
                        Direction.DOWN -> (SIZE - 1 - step) * SIZE + line
                    }
                }
            }
        }
    }
}

/** The way of one number in a move; one that stays has the same field twice. */
data class Slide(val number: Int, val from: Int, val to: Int)

/** A move with everything there is to show and to tell about it. */
data class TreatsMove(
    val after: TreatsState,
    val slides: List<Slide>,
    /** Fields where two equal numbers became one. */
    val merged: Set<Int>,
    /** The field of the new number. */
    val dealt: Int,
    /** Points this move brought. */
    val gained: Int,
)
