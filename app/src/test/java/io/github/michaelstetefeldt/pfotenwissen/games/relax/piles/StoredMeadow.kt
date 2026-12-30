package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

/**
 * A meadow by hand, as the game stores it: eight letters a row. c is closed, b has a bag, o is open; the capital letters are
 * the same with a pile. In a front garden rows left out are open.
 */
internal fun storedMeadow(vararg rows: String): String = "1|" + rows.joinToString("").padEnd(MeadowSize.FRONT_GARDEN.fields, 'o')

/** Where the piles of a stored meadow lie: only the tests may know. */
internal fun pilesIn(stored: String): List<Int> = stored.substringAfter('|').let { codes -> codes.indices.filter { codes[it].isUpperCase() } }
