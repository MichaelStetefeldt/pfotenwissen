package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import kotlin.math.min

/** A single move that helps: with [dog] at [spot], only [crossings] are left. */
internal data class Hint(val dog: Int, val spot: Spot, val crossings: Int)

/**
 * The single move that leaves the fewest crossings, or null if none leaves fewer than now. Tries every one of [dogs] at
 * places spread over the whole meadow. Among equally good ones it takes the airiest, then the nearest: a dog squeezed in
 * between others would soon be in the way again.
 *
 * For all of 15 dogs that is some hundred thousand comparisons, too many for the main thread.
 */
internal fun LeashesState.bestMove(gap: Gap, dogs: Iterable<Int> = spots.indices, raster: Int = RASTER): Hint? {
    var best: Hint? = null
    var bestRoom = 0.0
    var bestWay = 0.0
    for (dog in dogs) {
        val search = OtherSpots(this, dog, gap)
        // The crossings this dog has no part in stay, wherever it goes.
        val others = crossings - search.crossingsAt(spots[dog], limit = Int.MAX_VALUE)
        for (y in 0..Spot.MAX step raster) for (x in 0..Spot.MAX step raster) {
            val limit = best?.crossings ?: (crossings - 1)
            if (others > limit) break
            val spot = Spot(x, y)
            if (!search.isFree(spot)) continue
            val left = others + search.crossingsAt(spot, limit - others)
            if (left > limit) continue
            val room = search.roomAt(spot)
            val way = gap.between(spot, spots[dog])
            val better = best == null || left < best.crossings || room > bestRoom || room == bestRoom && way < bestWay
            if (better) {
                best = Hint(dog, spot, left)
                bestRoom = room
                bestWay = way
            }
        }
    }
    return best
}

/**
 * The best move of these [dogs]. Before it says that nothing helps it looks closer: in about one of six such cases there is
 * a narrow place between the others that does.
 */
internal fun LeashesState.helpfulMove(gap: Gap, dogs: Iterable<Int> = spots.indices): Hint? =
    bestMove(gap, dogs) ?: bestMove(gap, dogs, raster = CLOSE_RASTER)

/** What changes when [dog] sits somewhere else while all others stay. */
private class OtherSpots(state: LeashesState, dog: Int, private val gap: Gap) {
    private val spots = state.spots
    private val own = state.puzzle.leashes.filter { it.holds(dog) }.map { it.otherEnd(dog) }
    private val others = state.puzzle.leashes.filterNot { it.holds(dog) }
    private val dogs = spots.indices - dog

    fun isFree(spot: Spot): Boolean = dogs.none { gap.between(spot, spots[it]) < 1 }

    /** How often the dog's own leashes cross others. Beyond [limit] it does not matter by how much. */
    fun crossingsAt(spot: Spot, limit: Int): Int {
        var count = 0
        for (friend in own) for (leash in others) {
            if (leash.holds(friend) || !cross(spot, spots[friend], spots[leash.a], spots[leash.b])) continue
            if (++count > limit) return count
        }
        return count
    }

    /** The narrowest place around the dog and along its leashes, in gaps. More than [AIRY] is as good as [AIRY]. */
    fun roomAt(spot: Spot): Double {
        val toDogs = dogs.minOf { gap.between(spot, spots[it]) }
        val toLeashes = others.minOfOrNull { gap.toLeash(spot, spots[it.a], spots[it.b]) } ?: AIRY
        val ownToDogs = own.minOfOrNull { friend -> dogs.minOf { if (it == friend) AIRY else gap.toLeash(spots[it], spot, spots[friend]) } } ?: AIRY
        // A leash may come closer than a dog: it is thin.
        return min(AIRY, min(toDogs, min(toLeashes, ownToDogs) * 1.5))
    }
}

/** Places per direction: 21. Close enough to find most gaps between other dogs. */
private const val RASTER = Spot.MAX / 20

/** Places per direction: 81. Sixteen times the work, so only where it matters. */
private const val CLOSE_RASTER = Spot.MAX / 80
private const val AIRY = 2.0
