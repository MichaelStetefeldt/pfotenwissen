// Based on CompoSnake (https://github.com/arkivanov/CompoSnake, commit 6bc96a4): DefaultGame.kt (setDirection, step), Main.kt (one step after the other).
// Copyright (c) 2021 Arkadii Ivanov. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: also step by step, two quick turns are kept, he waits where his way is occupied, a break at any time.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction

/**
 * How he gets through the garden: either one field each time the player points somewhere, or [byHimself], from the first
 * direction on, until his way is occupied or the player takes a break. It never changes: every event makes a new one.
 */
data class Walk(
    val garden: Garden,
    val byHimself: Boolean,
    val pace: Pace = Pace.STANDING,
    /** Where he goes on without a new direction. */
    val heading: Direction = garden.facing,
    /** Turns that came faster than he walks: they follow one field after the other. */
    val turns: List<Direction> = emptyList(),
) {
    enum class Pace {
        /** Waits for a direction. Step by step he always does. */
        STANDING,
        WALKING,

        /** Goes on when the player says so, or with a new direction. */
        PAUSED,
    }

    /** The player points [way]. From a standstill he sets out at once, while walking he turns at the next field. */
    fun go(way: Direction): Walk = when {
        garden.end != null -> this
        !byHimself -> copy(garden = garden.step(way))
        pace == Pace.WALKING -> if (turns.size == MAX_TURNS || way == (turns.lastOrNull() ?: heading)) this else copy(turns = turns + way)
        garden.isFree(way) -> copy(pace = Pace.WALKING, turns = listOf(way)).step()
        else -> this
    }

    /** One field further, if he is walking by himself. Where he cannot go he stops, unless the next turn leads on. */
    fun step(): Walk {
        if (pace != Pace.WALKING) return this
        val ways = turns.ifEmpty { listOf(heading) }
        val free = ways.indexOfFirst(garden::isFree)
        if (free < 0) return copy(pace = Pace.STANDING, heading = ways.last(), turns = emptyList())
        val next = garden.step(ways[free])
        val on = next.end == null
        return copy(
            garden = next,
            pace = if (on) Pace.WALKING else Pace.STANDING,
            heading = ways[free],
            turns = if (on) ways.drop(free + 1) else emptyList(),
        )
    }

    fun pause(): Walk = if (pace == Pace.WALKING) copy(pace = Pace.PAUSED) else this

    fun resume(): Walk = if (pace == Pace.PAUSED) copy(pace = Pace.WALKING) else this

    companion object {
        /** Enough for turning back in one go. */
        const val MAX_TURNS = 2
    }
}
