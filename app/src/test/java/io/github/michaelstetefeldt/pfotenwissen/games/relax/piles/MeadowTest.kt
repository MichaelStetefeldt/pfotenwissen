package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The rules of "Vorsicht, Häufchen!". */
class MeadowTest {

    private val Meadow.piles: List<Int> get() = pilesIn(encode())
    private fun Meadow.withCover(cover: Cover): List<Int> = (0 until size.fields).filter { cover(it) == cover }

    private fun started(size: MeadowSize, seed: Long, first: Int = 0) = Meadow.untouched(size).look(first, seed)

    private fun meadow(vararg rows: String): Meadow = assertNotNull(Meadow.decode(storedMeadow(*rows), MeadowSize.FRONT_GARDEN), rows.toList().toString())

    private fun field(row: Int, column: Int) = (row - 1) * MEADOW_COLUMNS + column - 1

    /** Opens every clean field that is still closed, so the game ends. Bags in the wrong place are taken away. */
    private fun Meadow.finished(seed: Long): Meadow {
        // Without piles they are spread by this look, so away from the first field.
        val start = if (piles.isEmpty()) withoutBag(0).look(0, seed) else this
        val clean = (0 until size.fields) - start.piles.toSet()
        return clean.fold(start) { meadow, index -> meadow.withoutBag(index).look(index, seed) }
    }

    private fun Meadow.withoutBag(index: Int): Meadow = if (cover(index) == Cover.BAG) toggleBag(index) else this

    // --- Size and neighbours -----------------------------------------------------------------------------------------

    @Test
    fun thereAreThreeSizes() {
        val sizes = MeadowSize.entries.map { Triple(it.id, it.rows, it.piles) }
        assertEquals(listOf(Triple("vorgarten", 8, 8), Triple("hundewiese", 12, 15), Triple("stadtpark", 16, 24)), sizes)
        assertEquals(sizes.map { it.first }, PilesGame.variants.map { it.id })
    }

    @Test
    fun neighboursLieAllAround() {
        for (size in MeadowSize.entries) {
            assertEquals(listOf(1, 8, 9), size.around(0))
            assertEquals(listOf(0, 2, 8, 9, 10), size.around(1))
            assertEquals(listOf(0, 1, 2, 8, 10, 16, 17, 18), size.around(9))
            assertEquals(3, size.around(size.fields - 1).size)
            for (index in 0 until size.fields) {
                assertTrue(size.around(index).all { index in size.around(it) && it != index }, "$size $index")
            }
        }
    }

    // --- The first look ----------------------------------------------------------------------------------------------

    @Test
    fun theFirstLookAlwaysOpensAnArea() {
        for (size in MeadowSize.entries) for (first in 0 until size.fields) for (seed in 0L..4L) {
            val meadow = started(size, seed, first)
            assertEquals(size.piles, meadow.piles.size)
            assertEquals(0, meadow.pilesAround(first))
            assertTrue((size.around(first) + first).all { meadow.cover(it) == Cover.OPEN }, "$size $first $seed")
            assertEquals(0, meadow.steps)
            assertEquals(size.piles, meadow.left)
        }
    }

    @Test
    fun thePilesDependOnTheSeedAndOnTheFieldLookedAtFirst() {
        val size = MeadowSize.DOG_MEADOW
        assertEquals(started(size, 5), started(size, 5))
        assertEquals(50, (1L..50L).map { started(size, it).piles }.distinct().size)
        assertNotEquals(started(size, 5, first = 0).piles, started(size, 5, first = 95).piles)
    }

    @Test
    fun everyFieldCanHideAPile() {
        val hidden = (1L..400L).flatMap { started(MeadowSize.FRONT_GARDEN, it).piles }.toSet()
        assertEquals((0 until 64).toSet() - setOf(0, 1, 8, 9), hidden)
    }

    @Test
    fun exactlyTheConnectedAreaOpens() {
        for (size in MeadowSize.entries) for (seed in 1L..60L) {
            val meadow = started(size, seed, first = 20)
            val zeros = meadow.withCover(Cover.OPEN).filter { meadow.pilesAround(it) == 0 }
            for (index in zeros) assertTrue(size.around(index).all { meadow.cover(it) == Cover.OPEN })
            for (index in meadow.withCover(Cover.OPEN) - zeros.toSet()) assertTrue(size.around(index).any { it in zeros })
            // And the zeros hang together.
            val reached = mutableSetOf(20)
            do {
                val further = reached.addAll(reached.flatMap { size.around(it) }.filter { it in zeros })
            } while (further)
            assertEquals(zeros.toSet(), reached)
        }
    }

    @Test
    fun aLargeAreaOpensWithOneLook() {
        // All piles in the last rows: everything else is one single area.
        val size = MeadowSize.CITY_PARK
        val text = "1|" + "o" + "c".repeat(size.fields - size.piles - 1) + "C".repeat(size.piles)
        val meadow = assertNotNull(Meadow.decode(text, size))
        val opened = meadow.look(size.fields / 2, 0)
        assertEquals(size.fields - size.piles, opened.withCover(Cover.OPEN).size)
        assertTrue(opened.done)
    }

    // --- Bags --------------------------------------------------------------------------------------------------------

    @Test
    fun aBagProtectsItsField() {
        val meadow = started(MeadowSize.FRONT_GARDEN, 3)
        val pile = meadow.piles.first()
        val bagged = meadow.toggleBag(pile)
        assertEquals(Cover.BAG, bagged.cover(pile))
        assertEquals(meadow.left - 1, bagged.left)
        assertSame(bagged, bagged.look(pile, 3))
        assertEquals(meadow, bagged.toggleBag(pile))
    }

    @Test
    fun openFieldsTakeNoBag() {
        val meadow = started(MeadowSize.FRONT_GARDEN, 3)
        assertSame(meadow, meadow.toggleBag(0))
        assertSame(meadow, meadow.look(0, 3))
        val stepped = meadow.look(meadow.piles.first(), 3)
        assertSame(stepped, stepped.toggleBag(meadow.piles.first()))
        assertSame(stepped, stepped.look(meadow.piles.first(), 3))
    }

    @Test
    fun tooManyBagsGiveANegativeCount() {
        val size = MeadowSize.FRONT_GARDEN
        val meadow = (0 until 10).fold(Meadow.untouched(size)) { meadow, index -> meadow.toggleBag(index) }
        assertEquals(-2, meadow.left)
    }

    @Test
    fun bagsLyingBeforeTheFirstLookStay() {
        for (seed in 1L..200L) {
            val bags = listOf(1, 10, 30, 31, 32, 33)
            val before = bags.fold(Meadow.untouched(MeadowSize.FRONT_GARDEN)) { meadow, index -> meadow.toggleBag(index) }
            val after = before.look(0, seed)
            assertEquals(bags, after.withCover(Cover.BAG))
            assertEquals(Cover.OPEN, after.cover(0))
            // They change nothing about where the piles lie, and tell nothing about it either.
            assertEquals(started(MeadowSize.FRONT_GARDEN, seed).piles, after.piles)
        }
    }

    @Test
    fun theOpeningAreaLeavesBagsAlone() {
        val meadow = meadow(
            "occcCCCC",
            "cbcccccc",
            "cccccccc",
            "cccccccc",
            "cccccccc",
            "cccccccc",
            "cccccccc",
            "ccccCCCC",
        )
        val opened = meadow.look(field(8, 1), 0)
        assertEquals(Cover.BAG, opened.cover(field(2, 2)))
        assertEquals(64 - 8 - 1, opened.withCover(Cover.OPEN).size)
        assertFalse(opened.done, "the field under the bag is clean and still closed")
        // Without the bag it is a closed field like any other, even in the middle of the open area.
        val free = opened.toggleBag(field(2, 2))
        assertEquals(Cover.CLOSED, free.cover(field(2, 2)))
        assertTrue(free.look(field(2, 2), 0).done)
    }

    // --- Stepping in -------------------------------------------------------------------------------------------------

    @Test
    fun steppingInEndsNothing() {
        val meadow = started(MeadowSize.DOG_MEADOW, 11)
        val (first, second) = meadow.piles
        val stepped = meadow.look(first, 11).look(second, 11)
        assertEquals(2, stepped.steps)
        assertEquals(Cover.STEPPED_IN, stepped.cover(first))
        assertEquals(meadow.left - 2, stepped.left)
        assertFalse(stepped.done)
        assertEquals(meadow.withCover(Cover.OPEN), stepped.withCover(Cover.OPEN), "nothing else opens")
        val done = stepped.finished(11)
        assertTrue(done.done)
        assertEquals(2, done.steps)
    }

    // --- Looking around a number -------------------------------------------------------------------------------------

    /** The number 2 in the second row, second column, has a pile on both sides of it in the first row. */
    private val aroundTwo = arrayOf("CcCccccc", "cocccccc", "cccccccc", "cCCCCCCc", "cccccccc", "oooooooo")

    @Test
    fun enoughBagsAroundANumberOpenTheRest() {
        val two = field(2, 2)
        val none = meadow(*aroundTwo)
        assertEquals(2, none.pilesAround(two))
        assertFalse(none.canLookAround(two))
        assertSame(none, none.lookAround(two))
        val one = none.toggleBag(field(1, 1))
        assertFalse(one.canLookAround(two))
        val both = one.toggleBag(field(1, 3))
        assertTrue(both.canLookAround(two))
        val opened = both.lookAround(two)
        assertEquals(0, opened.steps)
        assertTrue(opened.size.around(two).all { opened.cover(it) == Cover.BAG || opened.cover(it) == Cover.OPEN })
        assertFalse(opened.canLookAround(two), "nothing left to look at")
    }

    @Test
    fun aPileSteppedInCountsLikeABag() {
        val two = field(2, 2)
        val meadow = meadow(*aroundTwo).look(field(1, 1), 0).toggleBag(field(1, 3))
        assertTrue(meadow.canLookAround(two))
        assertEquals(1, meadow.lookAround(two).steps)
    }

    @Test
    fun oneBagTooManyOpensNothing() {
        val two = field(2, 2)
        val meadow = listOf(field(1, 1), field(1, 2), field(1, 3)).fold(meadow(*aroundTwo)) { meadow, index -> meadow.toggleBag(index) }
        assertFalse(meadow.canLookAround(two))
        assertSame(meadow, meadow.lookAround(two))
    }

    @Test
    fun aBagInTheWrongPlaceLeadsIntoThePile() {
        val two = field(2, 2)
        val meadow = meadow(*aroundTwo).toggleBag(field(1, 1)).toggleBag(field(1, 2))
        val opened = meadow.lookAround(two)
        assertEquals(1, opened.steps)
        assertEquals(Cover.STEPPED_IN, opened.cover(field(1, 3)))
        assertEquals(Cover.BAG, opened.cover(field(1, 2)))
        assertEquals(Cover.OPEN, opened.cover(field(3, 1)))
        assertFalse(opened.done)
    }

    @Test
    fun onlyOpenNumbersLookAround() {
        val meadow = meadow(*aroundTwo).toggleBag(field(1, 1)).toggleBag(field(1, 3))
        val others = (0 until 64).filter { it != field(2, 2) }
        assertEquals(emptyList(), others.filter { meadow.canLookAround(it) })
        others.forEach { assertSame(meadow, meadow.lookAround(it)) }
        // A field without piles around it is no number, even if a bag was taken away next to it.
        val zero = meadow("obcccccc", "cccccccc", "cccccccc", "cccccccc", "CCCCCCCC", "cccccccc").toggleBag(field(1, 2))
        assertFalse(zero.canLookAround(field(1, 1)))
    }

    // --- The end -----------------------------------------------------------------------------------------------------

    @Test
    fun allCleanFieldsOpenIsTheEnd() {
        val meadow = started(MeadowSize.FRONT_GARDEN, 21)
        val (bagged, stepped) = meadow.piles
        val end = meadow.toggleBag(bagged).look(stepped, 21).finished(21)
        assertTrue(end.done)
        assertEquals(1, end.steps)
        assertEquals(0, end.left)
        assertEquals(meadow.piles - stepped, end.withCover(Cover.BAG), "the remaining bags come by themselves")
        assertEquals(64 - 8, end.withCover(Cover.OPEN).size)
        for (index in 0 until 64) {
            assertSame(end, end.look(index, 21))
            assertSame(end, end.toggleBag(index))
            assertSame(end, end.lookAround(index))
        }
    }

    @Test
    fun aCleanFieldUnderABagKeepsTheGameOpen() {
        val meadow = started(MeadowSize.FRONT_GARDEN, 21)
        val clean = meadow.withCover(Cover.CLOSED).first { it !in meadow.piles }
        var rest = meadow.toggleBag(clean)
        for (index in 0 until 64) if (index !in meadow.piles) rest = rest.look(index, 21)
        assertFalse(rest.done)
        assertTrue(rest.toggleBag(clean).look(clean, 21).done)
    }

    // --- Whole games and the stored text -----------------------------------------------------------------------------

    @Test
    fun randomGamesStayInOrder() {
        for (size in MeadowSize.entries) for (seed in 1L..100L) {
            val random = StableRandom(seed * 1_000)
            var meadow = Meadow.untouched(size)
            var moves = 0
            while (!meadow.done && moves++ < 60) {
                val index = random.nextInt(size.fields)
                val next = when (random.nextInt(4)) {
                    0, 1 -> meadow.toggleBag(index)
                    2 -> meadow.look(index, seed)
                    else -> meadow.withCover(Cover.OPEN).filter { meadow.canLookAround(it) }.randomOrNull(random)?.let(meadow::lookAround) ?: meadow
                }
                check(meadow, next)
                meadow = next
            }
            val end = meadow.finished(seed)
            check(meadow, end)
            assertTrue(end.done)
            assertEquals(0, end.left)
        }
    }

    private fun <T> List<T>.randomOrNull(random: StableRandom): T? = if (isEmpty()) null else this[random.nextInt(size)]

    private fun check(before: Meadow, after: Meadow) {
        val size = after.size
        assertEquals(after, Meadow.decode(after.encode(), size))
        val open = after.withCover(Cover.OPEN)
        val steppedIn = after.withCover(Cover.STEPPED_IN)
        val piles = after.piles
        assertTrue(piles.size == size.piles || piles.isEmpty() && open.isEmpty())
        val pilesBefore = before.piles
        if (pilesBefore.isNotEmpty()) assertEquals(pilesBefore, piles, "piles never move")
        assertEquals(steppedIn.size, after.steps)
        assertEquals(size.piles - after.steps - after.withCover(Cover.BAG).size, after.left)
        // What is open stays open.
        assertTrue(open.containsAll(before.withCover(Cover.OPEN)))
        assertTrue(steppedIn.containsAll(before.withCover(Cover.STEPPED_IN)))
    }

    /** Stored games outlive an update of the app: neither the letters nor where the piles of a seed lie may ever change. */
    @Test
    fun theStoredTextStaysTheSame() {
        val meadow = started(MeadowSize.FRONT_GARDEN, 7, first = 27).let { it.look(it.piles[0], 7).toggleBag(it.piles[1]) }
        assertEquals("1|cccOcccccBooooCccoooooooCooooooocooooooocCcCoooocCoooooCccoooooc", meadow.encode())
        for (size in MeadowSize.entries) assertEquals(2 + size.fields, Meadow.untouched(size).encode().length)
    }

    @Test
    fun whateverIsNoMeadowIsRefused() {
        val size = MeadowSize.FRONT_GARDEN
        val good = started(size, 4).encode()
        assertNotNull(Meadow.decode(good, size))
        val broken = listOf(
            "", "1", "1|", "|", "kaputt", good.drop(1), good.dropLast(1), good + "c", " $good", "$good ", "2" + good.drop(1), "01" + good.drop(1),
            good.replace('|', ','), good.replace('c', 'x'), good.replace('c', ' '), good.replace('c', 'ö'), good.uppercase(), good.lowercase(),
            "1|" + "\uD83D\uDCA9".repeat(32), "1|".repeat(33), "1|" + "c".repeat(100_000),
        )
        for (text in broken) assertNull(Meadow.decode(text, size), text.take(80))
        for (other in MeadowSize.entries - size) assertNull(Meadow.decode(good, other))
    }

    @Test
    fun aMeadowNoGameLeadsToIsRefused() {
        val size = MeadowSize.FRONT_GARDEN
        val area = "o".repeat(32)
        fun decode(rest: String) = Meadow.decode("1|" + area + rest.padEnd(32, 'c'), size)
        assertNotNull(decode("ccccccccCCCCCCCC"))
        assertNull(decode("ccccccccCCCCCCC"), "a pile is missing")
        assertNull(decode("ccccccccCCCCCCCCC"), "one pile too many")
        assertNull(decode(""), "open fields, but no piles")
        assertNotNull(Meadow.decode("1|" + "cb".repeat(32), size), "bags alone may lie there before the first look")
        // Nobody can have looked at the number first.
        assertNull(Meadow.decode("1|" + "CoCCCCCCC".padEnd(64, 'c'), size))
        // At the end no pile is left without a bag.
        assertNotNull(Meadow.decode("1|" + "BBBBBBBO".padEnd(64, 'o'), size))
        assertNull(Meadow.decode("1|" + "BBBBBBCO".padEnd(64, 'o'), size))
    }

    /** One letter changed: either refused, or a meadow that can be played to its end. */
    @Test
    fun aChangedLetterNeverBreaksAnything() {
        for (size in MeadowSize.entries) {
            val good = started(size, 9).let { it.look(it.piles.first(), 9) }.encode()
            for (position in good.indices) for (letter in "cboCBO1|x") {
                val text = good.replaceRange(position, position + 1, letter.toString())
                val meadow = Meadow.decode(text, size) ?: continue
                assertEquals(text, meadow.encode())
                assertTrue(meadow.finished(9).done, text)
            }
        }
    }
}
