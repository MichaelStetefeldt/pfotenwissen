// Based on Simon Tatham's Portable Puzzle Collection (https://github.com/ghewgill/puzzles, commit 01c3e38): untangle.c.
// Copyright (c) 2004-2014 Simon Tatham. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: Kotlin; whole numbers and Long instead of fractions and hand-made 64-bit numbers; bounding boxes decide about
// leashes on one line; counts the crossings. New: the gap between two dogs.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A place on the meadow, from 0 to [MAX] both ways, whatever the size and shape of the meadow: stretching it neither
 * makes nor undoes a crossing, so the same game fits upright and sideways.
 */
internal data class Spot(val x: Int, val y: Int) {
    val inside: Boolean get() = x in 0..MAX && y in 0..MAX

    fun coerceInside() = if (inside) this else Spot(x.coerceIn(0, MAX), y.coerceIn(0, MAX))

    companion object {
        const val MAX = 10_000
    }
}

/** A leash between two dogs, given by their index; [a] is the smaller one, so that every leash has one name only. */
internal data class Leash(val a: Int, val b: Int) {
    fun holds(dog: Int) = dog == a || dog == b

    fun otherEnd(dog: Int) = if (dog == a) b else a

    fun sharesDogWith(other: Leash) = holds(other.a) || holds(other.b)

    companion object {
        fun between(dog: Int, other: Int) = Leash(min(dog, other), max(dog, other))
    }
}

/** Whether the straight lines [a1]-[a2] and [b1]-[b2] meet. Touching counts. Exact: nothing is divided or rounded. */
internal fun cross(a1: Spot, a2: Spot, b1: Spot, b2: Spot): Boolean =
    // The bounding boxes first: cheap, and the only thing that tells whether leashes on one line overlap.
    max(a1.x, a2.x) >= min(b1.x, b2.x) && max(b1.x, b2.x) >= min(a1.x, a2.x) &&
        max(a1.y, a2.y) >= min(b1.y, b2.y) && max(b1.y, b2.y) >= min(a1.y, a2.y) &&
        parts(a1, a2, b1, b2) && parts(b1, b2, a1, a2)

/** Whether the line through [from] and [to] runs between [p] and [q] or through one of them. */
private fun parts(from: Spot, to: Spot, p: Spot, q: Spot): Boolean {
    val sideOfP = side(from, to, p)
    val sideOfQ = side(from, to, q)
    return !(sideOfP > 0 && sideOfQ > 0 || sideOfP < 0 && sideOfQ < 0)
}

/** Positive on one side of the line, negative on the other, 0 on it. */
private fun side(from: Spot, to: Spot, p: Spot): Long =
    (to.x - from.x).toLong() * (p.y - from.y) - (to.y - from.y).toLong() * (p.x - from.x)

/** Which of the [leashes] cross another one while the dogs are at [spots]. Leashes of the same dog never count. */
internal class Tangle(leashes: List<Leash>, spots: List<Spot>) {
    /** By index of the leash. */
    val crossed = BooleanArray(leashes.size)

    /** Pairs of leashes that cross. */
    val crossings: Int

    init {
        var count = 0
        for (i in leashes.indices) {
            val one = leashes[i]
            for (j in i + 1 until leashes.size) {
                val other = leashes[j]
                if (one.sharesDogWith(other) || !cross(spots[one.a], spots[one.b], spots[other.a], spots[other.b])) continue
                crossed[i] = true
                crossed[j] = true
                count++
            }
        }
        crossings = count
    }
}

/**
 * How far two dogs must be apart for a finger to get hold of either. Only the screen knows how much that is on its meadow,
 * so it differs between the two directions.
 */
internal data class Gap(val x: Int, val y: Int) {
    init {
        require(x > 0 && y > 0) { "a gap must be positive: $x, $y" }
    }

    /** The distance measured in gaps: from 1 on, it is enough. */
    fun between(a: Spot, b: Spot): Double = hypot((a.x - b.x).toDouble() / x, (a.y - b.y).toDouble() / y)

    /** The same for the distance between [p] and the leash [from]-[to]. */
    fun toLeash(p: Spot, from: Spot, to: Spot): Double {
        val wayX = (to.x - from.x).toDouble() / x
        val wayY = (to.y - from.y).toDouble() / y
        val pX = (p.x - from.x).toDouble() / x
        val pY = (p.y - from.y).toDouble() / y
        val length = wayX * wayX + wayY * wayY
        val nearest = if (length == 0.0) 0.0 else ((pX * wayX + pY * wayY) / length).coerceIn(0.0, 1.0)
        return hypot(pX - nearest * wayX, pY - nearest * wayY)
    }
}

/**
 * Where a dog put down at [wish] comes to sit: right there or, if one of the [others] already sits there, beside it. Null
 * if everything around is taken, which would need far more dogs than this game has.
 */
internal fun freeSpot(wish: Spot, others: List<Spot>, gap: Gap): Spot? {
    fun isFree(spot: Spot) = others.none { gap.between(spot, it) < 1 }
    if (isFree(wish)) return wish
    val neighbour = others.minBy { gap.between(wish, it) }
    // On the side where it was put down, then turning away from there, then further out.
    val side = atan2((wish.y - neighbour.y).toDouble() / gap.y, (wish.x - neighbour.x).toDouble() / gap.x)
    for (ring in 0 until RINGS) {
        val distance = 1.05 + ring * 0.5
        for (turn in 0 until TURNS) {
            val turned = (turn + 1) / 2 * if (turn % 2 == 0) 1 else -1
            val angle = side + turned * 2 * PI / TURNS
            val spot = Spot(
                neighbour.x + (distance * gap.x * cos(angle)).roundToInt(),
                neighbour.y + (distance * gap.y * sin(angle)).roundToInt(),
            )
            if (spot.inside && isFree(spot)) return spot
        }
    }
    return null
}

private const val TURNS = 16
private const val RINGS = 12
