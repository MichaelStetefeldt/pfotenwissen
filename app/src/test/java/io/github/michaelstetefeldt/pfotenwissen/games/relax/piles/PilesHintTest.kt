package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The line below the meadow tells what to do next, also to somebody who has not read how the game goes. */
class PilesHintTest {

    private fun game(saved: String? = null, seed: Long = 2, size: MeadowSize = MeadowSize.FRONT_GARDEN) =
        PilesState(RelaxSession(seed, PilesGame.variants.single { it.id == size.id }, saved))

    private val PilesState.hint: String get() = PilesTexts.hint(meadow, mode)

    private fun PilesState.tap(index: Int) = act(index, mode, fade = false)

    private fun PilesState.hold(index: Int) = act(index, mode.other, fade = false)

    @Test
    fun itBeginsWithTheFirstLook() {
        val game = game()
        assertEquals("Tipp ein Feld an.\nDas erste ist immer sauber.", game.hint)
        game.hold(0)
        assertEquals("Tipp ein Feld an.\nDas erste ist immer sauber.", game.hint, "a bag opens nothing")
        game.choose(TapMode.BAG)
        assertEquals("Gedrückt halten: nachsehen", game.hint)
        game.hold(27)
        assertEquals("Gedrückt halten: nachsehen", game.hint)
        game.choose(TapMode.LOOK)
        assertEquals("Gedrückt halten: Beutel hinlegen", game.hint)
        assertNull(game.message)
    }

    @Test
    fun afterTheLastBagItCountsTheCleanFields() {
        val game = game(storedMeadow("BBBBBBBC", "cccooooo"))
        assertEquals("Gedrückt halten: Beutel hinlegen", game.hint)
        game.hold(7)
        assertEquals("Öffne noch 3 saubere Felder, dann ist alles abgesucht.", game.hint)
        assertEquals(game.hint, game.message, "it is read out")
        game.tap(8)
        assertEquals("Öffne noch 2 saubere Felder, dann ist alles abgesucht.", game.hint)
        assertNull(game.message, "but only once")
        game.tap(9)
        assertEquals("Öffne noch 1 sauberes Feld, dann ist alles abgesucht.", game.hint)
        game.tap(10)
        assertEquals("Alles abgesucht!", game.message)
        assertEquals("Alles abgesucht!", game.hint)
    }

    @Test
    fun thereAreOtherWaysToGetThere() {
        val tooMany = game(storedMeadow("BBBBBBBB", "bccooooo"))
        assertEquals("Gedrückt halten: Beutel hinlegen", tooMany.hint)
        tooMany.hold(8)
        assertEquals("Öffne noch 3 saubere Felder, dann ist alles abgesucht.", tooMany.message)

        val steppedIn = game(storedMeadow("BBBBBBBC", "ccoooooo"))
        steppedIn.tap(7)
        assertEquals(PilesTexts.STEPPED_IN, steppedIn.message)
        assertEquals("Öffne noch 2 saubere Felder, dann ist alles abgesucht.", steppedIn.hint)
    }

    /** Wherever the bags lie. So the number is right, and it does not tell that one of them lies in the wrong place. */
    @Test
    fun theNumberIsAlwaysThatOfTheClosedFieldsAndOfTheCleanOnes() {
        var wrongBags = 0
        for (seed in 1L..200L) {
            val random = StableRandom(seed)
            val game = game(seed = seed)
            val size = game.meadow.size
            repeat(120) {
                val index = random.nextInt(size.fields)
                if (random.nextInt(3) == 0) game.hold(index) else if (index !in pilesIn(game.meadow.encode())) game.tap(index)
                val meadow = game.meadow
                if (meadow.left != 0 || meadow.done || (0 until size.fields).none { meadow.cover(it) == Cover.OPEN }) return@repeat
                val number = Regex("Öffne noch (\\d+) saubere.*").matchEntire(game.hint)!!.groupValues[1].toInt()
                val fields = meadow.encode()
                assertEquals(size.fields - size.piles - fields.count { it == 'o' }, number, fields)
                assertEquals((0 until size.fields).count { meadow.cover(it) == Cover.CLOSED }, number, fields)
                if ('b' in fields) wrongBags++
            }
        }
        assertTrue(wrongBags > 100, "$wrongBags")
    }
}
