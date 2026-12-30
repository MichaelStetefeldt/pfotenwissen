package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction

// What TalkBack says about the garden, enough to play without seeing it.

/** The whole garden: "Dackel, 5 Felder lang. Leckerli: 3 nach rechts, 2 nach oben. Belegt: links." */
internal fun Garden.description(): String =
    listOfNotNull("Dackel, $length Felder lang.", treatText(), endText() ?: occupiedText(Direction.entries)).joinToString(" ")

/** The garden and, where he walks by himself, whether he does. */
internal fun Walk.description(): String =
    if (!byHimself || garden.end != null) garden.description() else "${garden.description()} " + when (pace) {
        Walk.Pace.STANDING -> "Er wartet auf eine Richtung."
        Walk.Pace.WALKING -> "Er läuft."
        Walk.Pace.PAUSED -> PAUSE
    }

internal const val PAUSE = "Pause."

/** What a step has changed, as short as possible. Behind him is always occupied, that is no news. */
internal fun Garden.news(ate: Boolean): String =
    listOfNotNull(
        eatenNews().takeIf { ate },
        endText() ?: treatText(),
        occupiedText(Direction.entries - facing.opposite).takeIf { end == null },
    ).joinToString(" ")

internal fun Garden.eatenNews(): String = "Gefressen! $length Felder lang."

/** [last] is what was said last: TalkBack is silent about the same words again, and the press would seem lost. */
internal fun occupiedNews(way: Direction, last: String): String {
    val news = "Nach ${way.side} ist belegt."
    return if (news == last) "Nach ${way.side} ist immer noch belegt." else news
}

private fun Garden.endText(): String? = when (end) {
    Garden.End.CURLED_UP -> "Er hat sich eingerollt."
    Garden.End.FULL -> "Der ganze Garten ist voll Dackel."
    null -> null
}

private fun Garden.treatText(): String? {
    val to = treat ?: return null
    val right = shortestWay(head.x, to.x)
    val down = shortestWay(head.y, to.y)
    return "Leckerli: " + listOfNotNull(
        if (right > 0) "$right nach rechts" else "${-right} nach links".takeIf { right < 0 },
        if (down > 0) "$down nach unten" else "${-down} nach oben".takeIf { down < 0 },
    ).joinToString(", ") + "."
}

/** Over the edge if that is nearer; negative to the left and up. */
private fun shortestWay(from: Int, to: Int): Int {
    val way = (to - from).mod(Garden.SIZE)
    return if (way > Garden.SIZE / 2) way - Garden.SIZE else way
}

private fun Garden.occupiedText(ways: List<Direction>): String? {
    val occupied = ways.filterNot(::isFree).map { it.side }
    return when (occupied.size) {
        0 -> null
        1 -> "Belegt: ${occupied.single()}."
        else -> "Belegt: ${occupied.dropLast(1).joinToString(", ")} und ${occupied.last()}."
    }
}

private val Direction.side: String
    get() = when (this) {
        Direction.UP -> "oben"
        Direction.RIGHT -> "rechts"
        Direction.DOWN -> "unten"
        Direction.LEFT -> "links"
    }
