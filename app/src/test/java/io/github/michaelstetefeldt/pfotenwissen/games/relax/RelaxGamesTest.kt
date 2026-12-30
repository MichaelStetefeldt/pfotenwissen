package io.github.michaelstetefeldt.pfotenwissen.games.relax

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes.TINY
import io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes.newGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.patience.solutions
import io.github.michaelstetefeldt.pfotenwissen.games.relax.piles.storedMeadow
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.NOTICES_ASSET
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.parseNotices
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What holds for every game "Zum Abschalten", and the notices their licences ask for. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RelaxGamesTest {

    private val notices = ApplicationProvider.getApplicationContext<Context>().assets.open(NOTICES_ASSET).bufferedReader().use { it.readText() }

    @Test
    fun idsAreUniqueAndStable() {
        val ids = RelaxGames.all.map { it.id }
        assertEquals(listOf("leinensalat", "patience", "haeufchen", "leckerli2048", "dackel"), ids)
        assertTrue(ids.none { id -> MiniGames.all.any { it.id == id } })
        // The store separates game and value with a dot.
        assertTrue(ids.none { '.' in it })
        RelaxGames.all.forEach { assertEquals(it, RelaxGames.byId(it.id)) }
        assertNull(RelaxGames.byId("blitz"))
    }

    @Test
    fun variantIdsAreStable() {
        val variants = RelaxGames.all.associate { game -> game.id to game.variants.map { it.id } }
        assertEquals(
            mapOf(
                "leinensalat" to listOf("6", "10", "15"),
                "patience" to listOf("1", "3"),
                "haeufchen" to listOf("vorgarten", "hundewiese", "stadtpark"),
                "leckerli2048" to emptyList(),
                "dackel" to listOf("schritt", "gemuetlich"),
            ),
            variants,
        )
    }

    @Test
    fun nothingAchievedMeansNoLine() {
        for (game in RelaxGames.all) {
            assertNull(game.recordLine(RelaxRecord()), game.id)
            assertTrue(!game.recordLine(RelaxRecord(solved = 1234, best = 1234)).isNullOrBlank(), game.id)
        }
    }

    /** Left before its end, or in the short pause before the result, and never gone on with: what was reached in it still counts. */
    @Test
    fun whatWasReachedInAGameThatWasLeftCounts() {
        val (deal, solution) = solutions(drawCount = 3).first()
        val tangled = newGame(dogs = 6, seed = 5)
        val untangled = (0 until 6).fold(tangled) { state, dog -> state.move(dog, state.puzzle.solution[dog], TINY) }
        val left = mapOf(
            Triple("leinensalat", "6", untangled.encode()) to RelaxRecord(solved = 1),
            Triple("leinensalat", "6", tangled.encode()) to null,
            Triple("patience", "3", "1|3|$deal|$solution") to RelaxRecord(solved = 1),
            Triple("patience", "3", "1|3|$deal|${solution.first()}") to null,
            Triple("haeufchen", "vorgarten", storedMeadow("BBBBBBBB")) to RelaxRecord(solved = 1),
            Triple("haeufchen", "vorgarten", storedMeadow("BBBBBBBB", "coooooooo")) to null,
            Triple("leckerli2048", null, "1|1023|20480:b100000000000000") to RelaxRecord(solved = 1, best = 20480),
            Triple("leckerli2048", null, "1|3|0:0000000000110000|0:0010000000000011|4:1000000000102000|4:0000200010002010") to RelaxRecord(best = 4),
            Triple("dackel", "schritt", "1|55|LLL|65") to RelaxRecord(best = 4),
        )
        assertEquals(RelaxGames.all.map { it.id }, left.keys.map { it.first }.distinct())
        for ((stored, worth) in left) {
            val (id, variant, state) = stored
            assertEquals(worth, worthOf(id, variant, state), "$stored")
            for (unreadable in listOf(null, "", "kaputt", "$state|")) assertNull(worthOf(id, variant, unreadable), "$id: $unreadable")
        }
    }

    private fun worthOf(id: String, variant: String?, state: String?): RelaxRecord? {
        val game = RelaxGames.byId(id)!!
        return game.endOf(RelaxSession(5, game.variants.firstOrNull { it.id == variant }, state))?.let { RelaxRecord(if (it.solved) 1 else 0, it.value ?: 0) }
    }

    /** MIT: the copyright notice and the permission notice go with every copy, so also with the app. */
    @Test
    fun theAppShipsTheNoticesOfEveryGame() {
        val sections = notices.split("\n### ").drop(1).associateBy { it.lineSequence().first().trim() }
        for (game in RelaxGames.all) {
            val section = sections[game.title] ?: error("no notice for ${game.title}")
            assertTrue("„${game.origin.work}“" in section, game.id)
            assertTrue(game.origin.url in section, game.id)
            assertTrue(Regex("""Copyright \(c\) \d{4}(-\d{4})? """ + Regex.escape(game.origin.author)).containsMatchIn(section), game.id)
        }
        val text = parseNotices(notices).joinToString("\n") { it.text }
        assertTrue("Permission is hereby granted, free of charge, to any person obtaining a copy" in text)
        assertTrue("The above copyright notice and this permission notice shall be included in all copies or substantial portions" in text)
        assertTrue("Apache License Version 2.0, January 2004" in text)
        assertTrue("END OF TERMS AND CONDITIONS" in text)
    }
}
