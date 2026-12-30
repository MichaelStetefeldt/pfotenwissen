package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.DOWN
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.LEFT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.RIGHT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.UP
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund.Walk.Pace
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Step by step or by himself: when he walks, turns, waits and takes a break. */
class WalkTest {

    private val garden = garden("1|55|LL|00")
    private val stepByStep = Walk(garden, byHimself = false)
    private val byHimself = Walk(garden, byHimself = true)

    private fun Walk.steps(count: Int): Walk = (1..count).fold(this) { walk, _ -> walk.step() }

    @Test
    fun stepByStepHeGoesOneFieldForEachDirection() {
        assertEquals(garden.walk("UU"), stepByStep.go(UP).go(UP).garden)
        assertEquals(garden, stepByStep.steps(5).garden, "never by himself")
        assertEquals(garden, stepByStep.go(LEFT).garden, "occupied")
        assertEquals(Pace.STANDING, stepByStep.go(UP).pace)
    }

    @Test
    fun byHimselfHeWalksOnFromTheFirstDirection() {
        assertEquals(garden, byHimself.steps(3).garden, "he waits for the first one")
        val walk = byHimself.go(UP)
        assertEquals(Pace.WALKING, walk.pace)
        assertEquals(garden.walk("U"), walk.garden, "he sets out at once")
        assertEquals(garden.walk("UUUU"), walk.steps(3).garden)
    }

    @Test
    fun twoQuickTurnsFollowOneAnother() {
        val walk = byHimself.go(RIGHT)
        val back = walk.go(UP).go(LEFT)
        assertEquals(garden.walk("RULLL"), back.steps(4).garden)
        assertEquals(back, back.go(DOWN), "a third one is too much")
    }

    @Test
    fun theSameDirectionAgainIsNoTurn() {
        val walk = byHimself.go(RIGHT)
        assertSame(walk, walk.go(RIGHT))
        // Tapped twice, then around the corner: the corner must not wait for the second tap.
        assertEquals(listOf(UP, LEFT), walk.go(UP).go(UP).go(LEFT).turns)
    }

    @Test
    fun whereHeLiesHimselfHeWaitsForANewDirection() {
        val walk = byHimself.go(RIGHT)
        val waiting = walk.go(LEFT).step()
        assertEquals(walk.garden, waiting.garden)
        assertEquals(Pace.STANDING, waiting.pace)
        assertEquals(LEFT, waiting.heading, "that is where he cannot go")
        assertEquals(waiting, waiting.steps(3))
        assertEquals(waiting, waiting.go(LEFT), "still occupied")
        assertEquals(garden.walk("RUU"), waiting.go(UP).step().garden)
    }

    @Test
    fun aTurnThatLeadsOnIsNotLostBehindAnOccupiedOne() {
        val walk = byHimself.go(RIGHT).go(LEFT).go(UP).step()
        assertEquals(garden.walk("RU"), walk.garden)
        assertEquals(Pace.WALKING, walk.pace)
    }

    @Test
    fun aBreakEndsWithTheButtonOrWithADirection() {
        val paused = byHimself.go(RIGHT).pause()
        assertEquals(Pace.PAUSED, paused.pace)
        assertEquals(paused, paused.steps(3))
        assertEquals(garden.walk("RRR"), paused.resume().steps(2).garden)
        assertEquals(garden.walk("RDD"), paused.go(DOWN).step().garden)
        assertEquals(paused, paused.go(LEFT), "occupied: the break goes on")
        assertEquals(garden.walk("RUL"), byHimself.go(RIGHT).go(UP).go(LEFT).pause().resume().steps(2).garden, "turns outlast the break")
        assertEquals(byHimself, byHimself.pause(), "who stands needs no break")
        assertEquals(byHimself, byHimself.resume())
    }

    @Test
    fun atTheEndHeStaysWhereHeIs() {
        val curled = Walk(garden("1|54|LDDRRUUU|00"), byHimself = true).go(DOWN)
        assertEquals(Garden.End.CURLED_UP, curled.garden.end)
        assertEquals(Pace.STANDING, curled.pace)
        assertEquals(emptyList(), curled.turns)
        Direction.entries.forEach { assertEquals(curled, curled.go(it).step()) }
    }

    /** Whatever is tapped at whatever moment: he only ever makes single steps, and the queue stays short. */
    @Test
    fun anyInputLeadsToSingleSteps() {
        for (seed in 1L..200L) {
            val random = StableRandom(seed)
            var walk = Walk(Garden.start(seed), byHimself = true)
            repeat(300) {
                val before = walk.garden
                walk = when (random.nextInt(8)) {
                    0 -> walk.pause()
                    1 -> walk.resume()
                    2, 3, 4 -> walk.go(Direction.entries[random.nextInt(4)])
                    else -> walk.step()
                }
                assertTrue(walk.garden === before || Direction.entries.any { before.step(it) == walk.garden })
                assertTrue(walk.turns.size <= Walk.MAX_TURNS)
                assertTrue(walk.garden.end == null || walk.pace == Pace.STANDING)
                assertNotNull(Garden.decode(walk.garden.encode(), seed))
            }
        }
    }
}
