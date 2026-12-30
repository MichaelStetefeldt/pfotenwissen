package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.DOWN
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.LEFT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.RIGHT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.UP
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The rules of "Langer Dackel": a step, the treats, the end, and the text a garden is stored as. */
class GardenTest {

    private fun assertSound(garden: Garden) {
        val body = garden.body
        assertTrue(body.size in Garden.START_LENGTH..Garden.SIZE * Garden.SIZE)
        assertTrue(body.all { it.x in 0 until Garden.SIZE && it.y in 0 until Garden.SIZE }, "outside: $body")
        assertEquals(body.size, body.toSet().size, "twice on a field: $body")
        assertTrue(body.zipWithNext().all { (a, b) -> Direction.entries.any { a.next(it) == b } }, "torn: $body")
        assertEquals(body.size == Garden.SIZE * Garden.SIZE, garden.treat == null)
        assertTrue(garden.treat !in body)
    }

    @Test
    fun heStartsInTheMiddleWithThreeFields() {
        val gardens = List(200) { Garden.start(it.toLong()) }
        gardens.forEach(::assertSound)
        assertEquals(setOf(listOf(Cell(5, 5), Cell(4, 5), Cell(3, 5))), gardens.map { it.body }.toSet())
        assertTrue(gardens.all { it.facing == RIGHT && it.end == null && it.length == 3 && it.treats == 0 })
        assertTrue(gardens.map { it.treat }.toSet().size > 60, "the first treat lies somewhere else in every game")
        assertEquals(gardens[7], Garden.start(7))
    }

    @Test
    fun aStepMovesHeadAndTail() {
        val garden = garden("1|55|LL|00")
        assertEquals(listOf(Cell(5, 4), Cell(5, 5), Cell(4, 5)), garden.step(UP).body)
        assertEquals(UP, garden.step(UP).facing)
        assertEquals(listOf(Cell(5, 7), Cell(5, 6), Cell(5, 5)), garden.walk("DD").body)
        assertEquals(garden.treat, garden.walk("DD").treat)
    }

    @Test
    fun beyondTheEdgeHeComesInOnTheOtherSide() {
        assertEquals(Cell(0, 5), garden("1|95|LL|00").step(RIGHT).head)
        assertEquals(Cell(9, 5), garden("1|05|RR|00").step(LEFT).head)
        assertEquals(Cell(5, 9), garden("1|50|DD|00").step(UP).head)
        val below = garden("1|59|UU|00").walk("DD")
        assertEquals(listOf(Cell(5, 1), Cell(5, 0), Cell(5, 9)), below.body)
        assertEquals(DOWN, below.facing)
    }

    @Test
    fun whereHeLiesHimselfHeStops() {
        val garden = garden("1|55|LL|00")
        assertFalse(garden.isFree(LEFT))
        assertSame(garden, garden.step(LEFT), "no turning on the spot")
        // Below his head lies his own back: 55, 45, 46, 56, 66, 67.
        val curled = garden("1|55|LDRRD|00")
        assertEquals(listOf(UP, RIGHT), Direction.entries.filter(curled::isFree))
        assertSame(curled, curled.step(DOWN))
        assertNull(curled.end)
    }

    @Test
    fun theTipOfHisTailMovesOutOfHisWay() {
        // A closed ring of four: his head may follow his tail for ever.
        val ring = garden("1|55|LDR|00")
        assertEquals(Cell(5, 6), ring.body.last())
        assertTrue(ring.isFree(DOWN))
        val next = ring.step(DOWN)
        assertEquals(listOf(Cell(5, 6), Cell(5, 5), Cell(4, 5), Cell(4, 6)), next.body)
        assertEquals(ring, ring.walk("DLUR"))
    }

    @Test
    fun aTreatMakesHimOneFieldLonger() {
        val before = garden("1|55|LL|65")
        val after = before.step(RIGHT)
        assertEquals(listOf(Cell(6, 5), Cell(5, 5), Cell(4, 5), Cell(3, 5)), after.body)
        assertEquals(4, after.length)
        assertEquals(1, after.treats)
        assertNotEquals(before.treat, after.treat)
        assertSound(after)
    }

    @Test
    fun withoutAnyWayOutHeIsCurledUp() {
        // Nine fields: his head in the middle, the other eight around it, the last one still outside.
        val curled = garden("1|55|ULDDRRUU|00")
        assertEquals(Garden.End.CURLED_UP, curled.end)
        assertTrue(Direction.entries.none(curled::isFree))
        // One field less, and the tip of his tail leaves the way free.
        val almost = garden("1|55|ULDDRRU|00")
        assertNull(almost.end)
        assertEquals(listOf(RIGHT), Direction.entries.filter(almost::isFree))
    }

    @Test
    fun theWholeGardenCanBeFilled() {
        for (seed in 1L..5L) {
            var garden = Garden.start(seed)
            val way = roundTrip().iterator()
            while (garden.end == null) {
                val next = garden.step(way.next())
                assertNotEquals(garden, next, "never in his own way")
                garden = next
            }
            assertEquals(Garden.End.FULL, garden.end)
            assertEquals(100, garden.length)
            assertEquals(97, garden.treats)
            assertSound(garden)
            assertEquals(garden, Garden.decode(garden.encode(), seed))
        }
    }

    @Test
    fun everyStepOfAnyGameIsSoundAndCanBeStored() {
        val last = (1L..150L).map { seed ->
            val random = StableRandom(-seed)
            var garden = Garden.start(seed)
            var steps = 0
            while (garden.end == null && steps++ < 1_500) {
                garden = garden.step(garden.anyWay(random))
                assertSound(garden)
                assertEquals(garden, Garden.decode(garden.encode(), seed))
            }
            garden
        }
        // Without a plan nearly every game ends curled up, some of them late.
        assertTrue(last.count { it.end == Garden.End.CURLED_UP } > 100)
        assertTrue(last.maxOf { it.length } > 20)
    }

    /** Going on later must not change what comes: the treats only depend on the seed and on his length. */
    @Test
    fun aGameThatWasStoredGoesOnTheSameWay() {
        val way = roundTrip().take(600).toList()
        val inOneGo = way.fold(Garden.start(3)) { garden, next -> garden.step(next) }
        val withBreaks = way.fold(Garden.start(3)) { garden, next -> assertNotNull(Garden.decode(garden.encode(), 3)).step(next) }
        assertEquals(inOneGo, withBreaks)
        assertTrue(inOneGo.treats > 5)
        assertNotEquals(inOneGo, way.fold(Garden.start(4)) { garden, next -> garden.step(next) }.copy(seed = 3))
    }

    /** Stored games live longer than an app version, so this text must never read differently. */
    @Test
    fun theStoredTextNeverChanges() {
        assertEquals("1|55|LL|82", Garden(1, listOf(Cell(5, 5), Cell(4, 5), Cell(3, 5)), Cell(8, 2)).encode())
        val garden = garden("1|09|LURU|37")
        assertEquals(listOf(Cell(0, 9), Cell(9, 9), Cell(9, 8), Cell(0, 8), Cell(0, 7)), garden.body)
        assertEquals(Cell(3, 7), garden.treat)
    }

    @Test
    fun whatIsNoGardenCannotBeRead() {
        val broken = listOf(
            "", " ", "1", "1|", "1||||", "kaputt", "{\"a\":1}",
            "2|55|LL|82", "01|55|LL|82", "1|55|LL|82 ", " 1|55|LL|82", "1|55|LL|82\n", "1|55|LL|82|", "1|55|LL|8", "1|55|LL|821",
            "1|5|LL|82", "1|555|LL|82", "1|-5|LL|82", "1|5a|LL|82", "1|٥٥|LL|82",
            "1|55|L|82", "1|55||82", "1|55|ll|82", "1|55|LX|82", "1|55|L L|82",
            // Back onto himself, a ring that closes, a treat under him, no treat.
            "1|55|LR|82", "1|55|LDRU|82", "1|55|LL|45", "1|55|LL|55", "1|55|LL|",
            "1|55|" + "L".repeat(10) + "|82", "1|55|" + "L".repeat(100) + "|82", "1|55|" + "L".repeat(100_000),
        )
        for (text in broken) assertNull(Garden.decode(text, 1), text.take(40))
        assertNotNull(Garden.decode("1|55|" + "L".repeat(9) + "|82", 1), "once around the garden")
    }

    /** One wrong letter somewhere: then it is no garden or another sound one, never something in between. */
    @Test
    fun aDamagedTextIsNoGardenOrASoundOne() {
        val text = "1|55|ULDDRRUURRDDDLL|01"
        assertNotNull(Garden.decode(text, 1))
        val damaged = buildList {
            for (i in text.indices) {
                add(text.removeRange(i, i + 1))
                for (letter in "0159-|URDLx ") {
                    add(text.replaceRange(i, i + 1, letter.toString()))
                    add(text.substring(0, i) + letter + text.substring(i))
                }
            }
        }
        val read = damaged.mapNotNull { changed -> Garden.decode(changed, 1)?.also { assertSound(it); assertEquals(changed, it.encode()) } }
        assertTrue(read.size in 1 until damaged.size / 2, "${read.size} of ${damaged.size}")
    }
}
