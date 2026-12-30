// Based on CompoSnake (https://github.com/arkivanov/CompoSnake, commit 6bc96a4): DefaultGame.kt, Board.kt, Snake.kt, Point.kt, RandomPointGenerator.kt.
// Copyright (c) 2021 Arkadii Ivanov. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: immutable, repeatable from a seed, no walls around the field, an occupied field stops him instead of ending the game, stored as text.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom

/** A field of the garden, counted from the top left. */
data class Cell(val x: Int, val y: Int) {
    /** The neighbour that way. There is no fence: beyond the edge the garden goes on at the opposite side. */
    fun next(way: Direction): Cell = Cell((x + way.dx).mod(Garden.SIZE), (y + way.dy).mod(Garden.SIZE))

    fun wayTo(neighbour: Cell): Direction = Direction.entries.first { next(it) == neighbour }
}

/** The garden with the dachshund and a treat. It never changes: a step makes a new one. */
data class Garden(
    /** Decides where the treats turn up. */
    val seed: Long,
    /** The fields he lies on, from his head to the tip of his tail. */
    val body: List<Cell>,
    /** Null only if he fills the whole garden. */
    val treat: Cell?,
) {
    enum class End { CURLED_UP, FULL }

    val head: Cell get() = body.first()
    val length: Int get() = body.size

    /** How many treats he has had. */
    val treats: Int get() = length - START_LENGTH

    /** Where he looks: the way of his last step. */
    val facing: Direction get() = body[1].wayTo(head)

    /** Why the game is over; null as long as he can go somewhere. */
    val end: End? = when {
        body.size == SIZE * SIZE -> End.FULL
        Direction.entries.none(::isFree) -> End.CURLED_UP
        else -> null
    }

    /** The tip of his tail is not in his way: it moves on in the same step. */
    fun isFree(way: Direction): Boolean {
        val next = head.next(way)
        return next == body.last() || next !in body
    }

    /** One field [way]; the same garden if he lies there himself. */
    fun step(way: Direction): Garden {
        if (!isFree(way)) return this
        val next = head.next(way)
        val longer = listOf(next) + body
        return if (next == treat) Garden(seed, longer, newTreat(seed, longer)) else copy(body = longer.dropLast(1))
    }

    /** Version, head, the way from there along the body to the tail, treat: "1|55|LL|82". The seed belongs to the session. */
    fun encode(): String {
        val ways = body.zipWithNext { from, to -> from.wayTo(to).name.first() }.joinToString("")
        return listOf(FORMAT, head.text(), ways, treat?.text().orEmpty()).joinToString("|")
    }

    companion object {
        const val SIZE = 10
        const val START_LENGTH = 3
        private const val FORMAT = "1"
        private val STORED = Regex("""$FORMAT\|([0-9]{2})\|([URDL]{2,99})\|([0-9]{2})?""")

        private val allCells = List(SIZE * SIZE) { Cell(it % SIZE, it / SIZE) }

        /** He starts in the middle and looks to the right. */
        fun start(seed: Long): Garden {
            val head = Cell(SIZE / 2, SIZE / 2)
            val body = generateSequence(head) { it.next(Direction.LEFT) }.take(START_LENGTH).toList()
            return Garden(seed, body, newTreat(seed, body))
        }

        /** Reads what [encode] wrote. Null for everything that cannot be a garden: the text may come from another app version. */
        fun decode(text: String, seed: Long): Garden? {
            val (head, ways, treat) = STORED.matchEntire(text)?.destructured ?: return null
            val body = ways.runningFold(cell(head)) { cell, letter -> cell.next(Direction.entries.first { it.name.first() == letter }) }
            val treatCell = treat.takeIf { it.isNotEmpty() }?.let(::cell)
            val isGarden = body.toSet().size == body.size && treatCell !in body && (treatCell == null) == (body.size == SIZE * SIZE)
            return if (isGarden) Garden(seed, body, treatCell) else null
        }

        /**
         * A free field by chance. It only depends on the seed and on how long he is, so a game that goes on after a break
         * brings the same treats as without one.
         */
        private fun newTreat(seed: Long, body: List<Cell>): Cell? {
            val free = allCells - body.toSet()
            return if (free.isEmpty()) null else free[StableRandom(seed + body.size).nextInt(free.size)]
        }

        private fun Cell.text() = "$x$y"

        private fun cell(text: String) = Cell(text[0].digitToInt(), text[1].digitToInt())
    }
}
