package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom

// Playing without a screen: what several tests of "Langer Dackel" need.

/** "RRD": two steps to the right, one down. */
internal fun ways(letters: String): List<Direction> = letters.map { letter -> Direction.entries.first { it.name.first() == letter } }

internal fun Garden.walk(letters: String): Garden = ways(letters).fold(this) { garden, way -> garden.step(way) }

internal fun garden(text: String): Garden = Garden.decode(text, seed = 1) ?: error("no garden: $text")

/**
 * Row by row through the whole garden and back to where he started, again and again: on this way he is never in his own way.
 * Each round passes every treat, so after a hundred rounds the garden is full. Then the way ends: a test must fail, not hang.
 */
internal fun roundTrip(): Sequence<Direction> = sequence {
    // His body already covers three fields of the first row.
    repeat(Garden.SIZE - Garden.START_LENGTH) { yield(Direction.RIGHT) }
    repeat(100 * Garden.SIZE) {
        yield(Direction.DOWN)
        repeat(Garden.SIZE - 1) { yield(Direction.RIGHT) }
    }
}

/** A player without a plan, but one who never walks into an occupied field. */
internal fun Garden.anyWay(random: StableRandom): Direction = Direction.entries.filter(::isFree).let { it[random.nextInt(it.size)] }

/** Plays by ear: all it knows is what TalkBack reads about the garden. */
internal fun wayByEar(description: String): Direction {
    val sides = mapOf("oben" to Direction.UP, "rechts" to Direction.RIGHT, "unten" to Direction.DOWN, "links" to Direction.LEFT)
    fun said(part: String) = Regex("$part([^.]*)\\.").find(description)?.groupValues?.get(1).orEmpty().split(' ', ',').mapNotNull(sides::get)
    val free = Direction.entries - said("Belegt: ").toSet()
    return said("Leckerli: ").firstOrNull { it in free } ?: free.first()
}
