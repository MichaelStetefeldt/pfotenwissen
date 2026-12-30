// Based on Simon Tatham's Portable Puzzle Collection (https://github.com/ghewgill/puzzles, commit 01c3e38): untangle.c.
// Copyright (c) 2004-2014 Simon Tatham. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: Kotlin; our own random numbers; the start has a minimum of crossings instead of one; the solution is kept with
// the puzzle instead of written into a text.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The leashes of one game, the places of the dogs at the [start], and places where no leash crosses another: the
 * [solution] the leashes were tied for. The game does not show it, it proves that there is one.
 */
internal data class LeashPuzzle(val leashes: List<Leash>, val start: List<Spot>, val solution: List<Spot>) {
    val dogs: Int get() = start.size

    companion object {
        /** A dog has at most this many leashes, so that no dog is the hub of everything. */
        const val MAX_LEASHES = 4

        /** The same [seed] always gives the same puzzle: a stored game only knows its seed. */
        fun generate(dogs: Int, seed: Long): LeashPuzzle {
            val random = StableRandom(seed)
            val grid = grid(dogs, random)
            val leashes = tie(grid)
            val circle = circle(dogs)

            // Mixes the dogs until the circle is tangled enough. Nearly always the first try is; the best one always does.
            var places = emptyList<Int>()
            var most = -1
            for (attempt in 1..MAX_ATTEMPTS) {
                val mixed = random.shuffled(circle.indices.toList())
                val crossings = Tangle(leashes, mixed.map { circle[it] }).crossings
                if (crossings > most) {
                    most = crossings
                    places = mixed
                }
                if (most >= minCrossings(dogs)) break
            }

            // From here on a dog goes by its place in the circle: number 1 sits at the top, the others follow clockwise.
            return LeashPuzzle(
                leashes = leashes.map { Leash.between(places[it.a], places[it.b]) }.sortedWith(compareBy(Leash::a, Leash::b)),
                start = circle,
                solution = List(dogs) { grid[places.indexOf(it)] },
            )
        }

        fun minCrossings(dogs: Int): Int = when {
            dogs <= 6 -> 3
            dogs <= 10 -> 8
            else -> 15
        }

        /** Random places on a square grid of which the dogs take up a third. */
        private fun grid(dogs: Int, random: StableRandom): List<Spot> {
            val side = sqrt((dogs * 3).toDouble()).toInt()
            // The same whole step everywhere: rounding each place would bend straight rows.
            val step = Spot.MAX / (side - 1)
            return random.shuffled((0 until side * side).toList()).take(dogs).map { Spot(it % side * step, it / side * step) }
        }

        /** Ties leashes as long as there is room for another one that crosses no leash and touches no other dog. */
        private fun tie(spots: List<Spot>): List<Leash> {
            val leashes = mutableListOf<Leash>()
            val count = IntArray(spots.size)

            fun fits(new: Leash): Boolean {
                val from = spots[new.a]
                val to = spots[new.b]
                return spots.indices.none { !new.holds(it) && cross(from, to, spots[it], spots[it]) } &&
                    leashes.none { !it.sharesDogWith(new) && cross(from, to, spots[it.a], spots[it.b]) }
            }

            fun distance(dog: Int, other: Int): Long {
                val x = (spots[dog].x - spots[other].x).toLong()
                val y = (spots[dog].y - spots[other].y).toLong()
                return x * x + y * y
            }

            /** Always for the dog with the fewest leashes, to the nearest dog possible. */
            fun next(): Leash? {
                val byCount = spots.indices.sortedBy { count[it] }
                byCount.forEachIndexed { i, dog ->
                    if (count[dog] >= MAX_LEASHES) return null
                    // The dogs before this one have already looked at it in vain.
                    byCount.drop(i + 1)
                        .filter { count[it] < MAX_LEASHES && Leash.between(dog, it) !in leashes }
                        .sortedWith(compareBy({ distance(dog, it) }, { it }))
                        .map { Leash.between(dog, it) }
                        .firstOrNull(::fits)
                        ?.let { return it }
                }
                return null
            }

            while (true) {
                val leash = next() ?: return leashes
                leashes += leash
                count[leash.a]++
                count[leash.b]++
            }
        }

        /** Evenly around the middle, with a little free meadow outside. */
        fun circle(dogs: Int): List<Spot> = List(dogs) {
            val angle = it * 2 * PI / dogs
            Spot((Spot.MAX / 2 + RADIUS * sin(angle)).roundToInt(), (Spot.MAX / 2 - RADIUS * cos(angle)).roundToInt())
        }

        /**
         * 3/7 of the meadow. With 4285 some places would lie halfway between two whole numbers, where another device may
         * round the other way: a game from a backup would no longer fit its start.
         */
        const val RADIUS = 4_286
        private const val MAX_ATTEMPTS = 100
    }
}
