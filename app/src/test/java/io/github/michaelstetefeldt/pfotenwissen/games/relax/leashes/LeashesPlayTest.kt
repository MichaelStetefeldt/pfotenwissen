package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What goes on around the rules of "Leinensalat": hints, shifts, and what is said about them. Still without a screen. */
class LeashesPlayTest {

    /** About what 24 dp are on a tall phone, and on the same phone turned sideways. */
    private val upright = Gap(700, 370)
    private val sideways = Gap(500, 1_100)

    private val saves = mutableListOf<LeashesState>()

    private fun play(state: LeashesState, gap: Gap = upright) = LeashesPlay(state) { saves += it }.also { it.gap = gap }

    // Hints

    /** With this seed seven hints leave one crossing. A single move still frees it, but only to places the first look misses. */
    @Test
    fun beforeItSaysThatNothingHelpsTheSearchLooksCloser() {
        var state = newGame(15, 2)
        while (true) state = state.bestMove(upright)?.let { state.move(it.dog, it.spot, upright) } ?: break
        assertEquals(1, state.crossings)
        val asked = play(state)
        runBlocking { asked.advise() }
        val dog = assertNotNull(asked.hint, "a single move would solve the puzzle").dog
        asked.follow()
        assertTrue(asked.state.solved)

        val other = play(state)
        runBlocking { other.improve(dog) }
        assertTrue(other.state.solved, "for one dog it says: ${other.note}")
    }

    /** The search takes a moment. Whoever has chosen a dog or moved one in the meantime has decided without it. */
    @Test
    fun anAnswerThatComesTooLateDoesNotInterfere() {
        for (question in listOf<suspend (LeashesPlay) -> Unit>({ it.advise() }, { it.improve(3) }))
            for (meanwhile in listOf<(LeashesPlay) -> Unit>({ it.tap(5) }, { it.shift(5, Direction.LEFT) })) {
                val play = play(newGame(10, 2))
                var after: Pair<LeashesState, Int?>? = null
                runBlocking {
                    val search = launch { question(play) }
                    yield()
                    meanwhile(play)
                    after = play.state to play.chosen
                    search.join()
                }
                assertEquals(after, play.state to play.chosen)
                assertNull(play.hint)
                assertNull(play.note)
            }
    }

    /** Here the leashes are all free a little to the right of the ring. The status says so while the dog is there. */
    @Test
    fun lettingGoNearTheRingIsNotWorseThanWhereTheDogIs() {
        val play = play(newGame(6, 1087))
        runBlocking { play.advise() }
        val ring = assertNotNull(play.hint)
        play.lift(ring.dog)
        play.lead(Spot(5_080, 30))
        assertTrue(upright.between(play.shown(ring.dog), ring.spot) < 1, "still in reach of the ring")
        assertEquals(0 to 1, play.lying.crossings to ring.crossings)
        play.drop()
        assertEquals(0, play.state.crossings)
    }

    /** Sideways a place may count as taken that was free upright, and the other way round. */
    @Test
    fun theRingKeepsItsPromiseAfterThePhoneWasTurned() {
        var narrow = 0
        for (seed in 0L until 20L) {
            val play = play(newGame(10, seed))
            while (true) {
                runBlocking { play.advise() }
                val ring = play.hint ?: break
                play.gap = if (play.gap == upright) sideways else upright
                if (play.state.move(ring.dog, ring.spot, play.gap).spots[ring.dog] != ring.spot) narrow++
                play.follow()
                assertEquals(ring.spot, play.state.spots[ring.dog], "seed $seed")
                assertEquals(ring.crossings, play.state.crossings, "seed $seed")
            }
        }
        assertTrue(narrow > 0, "nowhere another dog is close enough")
    }

    // Without looking

    /** Whoever cannot see it hears the same row and column again: the dog has not moved, and that must not cost a move. */
    @Test
    fun aShiftToTheSameRowAndColumnIsNoMove() {
        val atTheEdge = newGame(6, 1).move(0, Spot(5_000, 500), TINY)
        val behindAnother = newGame(6, 1).move(1, Spot(5_000, 1_200), TINY).move(0, Spot(5_000, 2_500), TINY)
        for ((state, words) in listOf(atTheEdge to "Hier ist die Wiese zu Ende.", behindAnother to "Dort sitzt schon ein Hund.")) {
            val play = play(state, sideways)
            play.shift(0, Direction.UP)
            assertEquals(words, play.note?.spoken)
            assertEquals(state, play.state)
        }
        assertEquals(emptyList(), saves)
    }

    /** TalkBack reads out what has changed. Asked the same again, it would say nothing at all. */
    @Test
    fun theSameWordsAreNewEveryTime() {
        val play = play(newGame(6, 1).move(0, Spot(5_000, 0), TINY))
        val heard = List(3) {
            play.shift(0, Direction.UP)
            assertNotNull(play.note).spoken
        }
        assertEquals(setOf("Hier ist die Wiese zu Ende."), heard.map { it.trim() }.toSet())
        assertTrue(heard[0] != heard[1] && heard[1] != heard[2], "$heard")
    }

    @Test
    fun aMoveTakenBackIsSpokenOf() {
        val play = play(newGame(6, 1))
        play.shift(2, Direction.LEFT)
        assertNull(play.note)
        play.undo()
        assertEquals(Note("Hund 3 sitzt wieder in Reihe 7, Spalte 8.", text = null), play.note)
    }

    @Test
    fun theLeashesOfADogAreNamedByWhereTheyLead() {
        val spots = listOf(Spot(0, 0), Spot(10_000, 10_000), Spot(10_000, 0), Spot(0, 10_000), Spot(5_000, 0), Spot(5_000, 1_000))
        val leashes = listOf(0 to 1, 0 to 4, 1 to 2, 1 to 3, 2 to 3, 2 to 4, 3 to 4, 4 to 5).map { (a, b) -> Leash(a, b) }
        val state = LeashesState(LeashPuzzle(leashes, start = spots, solution = spots))
        val words = spots.indices.map { leashWords(it, state) }
        assertEquals("gekreuzte Leine zu Hund 2, freie zu Hund 5", words[0])
        assertEquals("gekreuzte Leine zu Hund 1, freie zu Hund 3 und 4", words[1])
        assertEquals("gekreuzte Leinen zu Hund 3 und 5, freie zu Hund 2", words[3])
        assertEquals("gekreuzte Leine zu Hund 4, freie zu Hund 1, 3 und 6", words[4])
        assertEquals("freie Leine zu Hund 5", words[5])
        val untied = LeashesState(LeashPuzzle(leashes.take(4), start = spots, solution = spots))
        assertEquals("freie Leinen zu Hund 2 und 5", leashWords(0, untied))
        val onlyCrossed = LeashesState(LeashPuzzle(listOf(Leash(0, 1), Leash(2, 3)), start = spots, solution = spots))
        assertEquals("gekreuzte Leine zu Hund 3", leashWords(3, onlyCrossed))
    }
}
