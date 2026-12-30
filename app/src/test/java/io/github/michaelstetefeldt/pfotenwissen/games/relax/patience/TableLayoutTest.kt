package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.math.min
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Where the cards lie, what a finger hits, and where a card lands. */
class TableLayoutTest {

    /** Width and height in dp as RelaxLayout leaves them, from a tiny phone with the largest font to a tablet. */
    private val tables = listOf(
        296 to 210, 296 to 290, 296 to 350, 336 to 400, 388 to 675, 776 to 1100, // upright
        310 to 300, 354 to 304, 500 to 300, 560 to 280, 920 to 720, // wide
    )

    private fun table(width: Int, height: Int, drawCount: Int = 1, dp: Float = 2f) = TableLayout(width * dp, height * dp, dp, drawCount)

    /** The longest columns there can be: six hidden cards and a run from the king to the ace, and all 24 cards on the waste. */
    private val crowded = boardOf(
        "Kreuz 2, Kreuz 3, Kreuz 4, Kreuz 5, Kreuz 6, Kreuz 7 | " +
            "Kreuz König, Herz Dame, Kreuz Bube, Herz 10, Kreuz 9, Herz 8, Pik 7, Herz 6, Pik 5, Herz 4, Pik 3, Herz 2, Pik Ass",
        "Pik König",
        waste = "Karo 2, Karo 3, Karo 4, Karo 5",
        stock = "Karo 6, Karo 7",
        away = mapOf(Suit.CLUBS to 1),
        drawCount = 3,
    )

    @Test
    fun `cards are large enough, in shape and not too large on a tablet`() {
        for ((width, height) in tables) {
            val table = table(width, height)
            val cardWidth = table.card.width / table.dp
            assertTrue(cardWidth in 35.5f..96f, "$width x $height: $cardWidth dp")
            assertTrue(table.card.height / table.card.width in 1.24f..1.41f, "$width x $height: ${table.card}")
        }
        assertEquals(96f, table(776, 1100).card.width / 2f)
        assertTrue(table(296, 350).card.width / 2f > 39f)
    }

    @Test
    fun `on a wide table the stock lies left and the foundations right of the columns`() {
        val wide = table(354, 304)
        assertTrue(wide.wide)
        assertTrue(wide.slot(Pile.Waste).right < wide.slot(column(1)).left)
        assertTrue(wide.slot(column(7)).right < wide.slot(clubs).left)
        assertEquals(0f, wide.slot(column(4)).top)
        // In one line with the second foundation.
        assertEquals(wide.slot(spades).top, wide.slot(Pile.Waste).top)
        val upright = table(388, 675)
        assertFalse(upright.wide)
        assertTrue(Pile.columns.all { upright.slot(it).top > upright.slot(Pile.Stock).bottom })
        assertEquals(upright.slot(column(7)).left, upright.slot(diamonds).left)
        // Wide, but too narrow for nine cards side by side.
        assertFalse(table(310, 300).wide)
    }

    @Test
    fun `everything lies on the table, and no pile on another one`() {
        for ((width, height) in tables) {
            for (drawCount in listOf(1, 3)) {
                val table = table(width, height, drawCount)
                val places = table.places(crowded)
                val all = Rect(0f, 0f, table.width, table.height).inflate(0.5f)
                for (place in places) {
                    val rect = Rect(place.topLeft, table.card)
                    assertEquals(rect, all.intersect(rect), "$width x $height: $place")
                }
                val bounds = Pile.all.map { it to table.bounds(it, places) }
                for ((pile, a) in bounds) {
                    for ((other, b) in bounds) assertFalse(pile != other && a.overlaps(b), "$width x $height: $pile, $other")
                }
            }
        }
    }

    /** So much of the cards of [pile] the next one leaves free. */
    private fun strips(places: List<Place>, pile: Pile): List<Float> =
        places.filter { it.pile == pile }.zipWithNext { below, above -> above.topLeft.y - below.topLeft.y }

    @Test
    fun `covered cards show their index, in full size where there is room`() {
        fun strips(table: TableLayout, board: Board) = strips(table.places(board).filter { it.faceUp }, column(1))
        val long = boardOf("Kreuz 2, Kreuz 3, Kreuz 4 | Herz Bube, Kreuz 10, Herz 9, Kreuz 8, Herz 7, Kreuz 6, Herz 5, Pik 4")
        for ((width, height) in tables) {
            val table = table(width, height)
            assertTrue(strips(table, crowded).all { it >= 5.5f * table.dp }, "$width x $height: ${strips(table, crowded)}")
            val least = if (height < 250) 0.7f else 1f
            assertTrue(strips(table, long).all { it >= least * table.indexHeight }, "$width x $height: ${strips(table, long)}")
        }
        val phone = table(388, 675)
        assertTrue(strips(phone, crowded).all { it >= phone.indexHeight })
    }

    @Test
    fun `only columns that are too long make room for a note`() {
        val table = table(296, 350)
        val board = crowded.play(Move(column(1), spades))!!
        val usual = table.places(board)
        val squeezed = table.places(board, reserved = 120f)
        assertEquals(usual.filter { it.pile != column(1) }, squeezed.filter { it.pile != column(1) })
        assertTrue(usual.maxOf { it.topLeft.y } + table.card.height > table.height - 120f)
        assertTrue(squeezed.maxOf { it.topLeft.y } + table.card.height <= table.height - 120f + 0.5f)
    }

    @Test
    fun `what the columns leave free`() {
        val table = table(296, 350)
        val top = table.slot(column(1)).top
        assertEquals(table.height - top, table.freeBelow(table.places(boardOf(waste = "Karo 2"))))
        assertEquals(table.height - top - table.card.height, table.freeBelow(table.places(boardOf("Pik König", waste = "Karo 2"))))
        val reserved = 120f
        assertEquals(reserved, table.freeBelow(table.places(crowded.play(Move(column(1), spades))!!, reserved)), absoluteTolerance = 0.5f)
    }

    /** With a large font on a small phone: the note may hide the picture of the topmost card, but no rank and no suit. */
    @Test
    fun `a note leaves all cards readable`() {
        val long = boardOf("Kreuz 2, Kreuz 3 | Kreuz König, Herz Dame, Kreuz Bube, Herz 10, Kreuz 9, Herz 8, Pik 7")
        for ((width, height) in tables) {
            val table = table(width, height)
            val note = min(table.height * 0.25f, 96 * table.dp) + 4 * table.dp
            val open = table.places(long, reserved = note).filter { it.pile == column(1) && it.faceUp }
            assertTrue(strips(open, column(1)).all { it >= 9 * table.dp }, "$width x $height: ${strips(open, column(1))}")
            assertTrue(open.last().topLeft.y + table.indexHeight <= table.height - note, "$width x $height")
        }
    }

    /** „Rest ablegen“ is 48 dp high, and no card may lie below it. */
    @Test
    fun `the longest open column ends above the button`() {
        val run = boardOf("Kreuz König, Herz Dame, Kreuz Bube, Herz 10, Kreuz 9, Herz 8, Pik 7, Herz 6, Pik 5, Herz 4, Pik 3, Herz 2, Pik Ass")
        // The first one is smaller than what a phone leaves.
        for ((width, height) in tables.drop(1) + (354 to 228)) {
            val table = table(width, height)
            val free = table.freeBelow(table.places(run, reserved = 52 * table.dp))
            assertTrue(free >= 48 * table.dp, "$width x $height: $free")
        }
    }

    @Test
    fun `the waste shows as many cards as are turned over at once`() {
        fun lefts(table: TableLayout) = table.places(crowded).filter { it.pile == Pile.Waste }.map { it.topLeft.x }.distinct().size
        assertEquals(1, lefts(table(388, 675, drawCount = 1)))
        assertEquals(3, lefts(table(388, 675, drawCount = 3)))
        val fan = table(388, 675, drawCount = 3).places(crowded).filter { it.pile == Pile.Waste }
        assertEquals(listOf(false, true, true), fan.zipWithNext { below, above -> above.topLeft.x > below.topLeft.x })
        assertEquals(cards("Karo 2, Karo 3, Karo 4, Karo 5"), fan.map { it.card })
    }

    /** Where a drag must not count as going back: along the cards at both edges of the screen. */
    @Test
    fun `the open cards at the edges of the table`() {
        val phone = table(388, 675, drawCount = 3)
        val board = crowded.copy(columns = crowded.columns.dropLast(1) + Column(cards("Kreuz 8"), cards("Karo König, Pik Dame")))
        val places = phone.places(board)
        fun around(table: TableLayout, places: List<Place>, first: String, last: String): Rect {
            fun at(label: String) = places.single { it.card == card(label) }.topLeft
            return Rect(at(first), at(last) + Offset(table.card.width, table.card.height))
        }
        val columns = listOf(around(phone, places, "Kreuz König", "Pik Ass"), around(phone, places, "Karo König", "Pik Dame"))
        assertEquals(columns, phone.edges(places))
        // An empty column has nothing to drag.
        assertEquals(1, phone.edges(phone.places(crowded)).size)
        val wide = table(560, 280, drawCount = 3)
        val widePlaces = wide.places(board)
        val waste = around(wide, widePlaces, "Karo 2", "Karo 5")
        assertEquals(listOf(waste, Rect(wide.slot(clubs).topLeft, wide.card)), wide.edges(widePlaces))
    }

    @Test
    fun `a finger hits the card it touches`() {
        val table = table(388, 675, drawCount = 3)
        val places = table.places(crowded)
        val strip = strips(places.filter { it.faceUp }, column(1)).min()
        for (place in places.filter { it.pile is Pile.Column && it.faceUp }) {
            val middle = place.topLeft + Offset(table.card.width / 2, strip / 2)
            assertEquals(place.card, table.touched(middle, places)?.cards?.first(), "$place")
            assertEquals(place.pile, table.touched(middle, places)?.pile)
        }
        // On the waste the cards beside the topmost one are covered. A finger just beside it still means it.
        val (_, covered, topmost) = places.filter { it.pile == Pile.Waste }.takeLast(3).map { it.topLeft + Offset(1f, 50f) }
        assertEquals(Touched(Pile.Waste, emptyList()), table.touched(covered, places))
        for (x in listOf(-5f, 0f, table.card.width / table.dp, table.card.width / table.dp + 5)) {
            assertEquals(Touched(Pile.Waste, cards("Karo 5")), table.touched(topmost + Offset(x * table.dp, 0f), places), "$x")
        }
        assertEquals(Touched(Pile.Stock, emptyList()), table.touched(table.slot(Pile.Stock).center, places))
        assertEquals(Touched(hearts, emptyList()), table.touched(table.slot(hearts).center, places))
        assertEquals(Touched(column(4), emptyList()), table.touched(table.slot(column(4)).center, places))
        // Hidden cards far from the open ones mean none of them.
        assertEquals(Touched(column(1), emptyList()), table.touched(table.slot(column(1)).topCenter, places))
        assertNull(table.touched(table.slot(column(4)).bottomCenter + Offset(0f, 13 * table.dp), places))
    }

    @Test
    fun `a finger just beside a card still hits it, but on a card it means no other one`() {
        val table = table(388, 675)
        val places = table.places(crowded)
        val alone = table.slot(column(2))
        assertEquals(cards("Pik König"), table.touched(alone.bottomCenter + Offset(0f, 11 * table.dp), places)?.cards)
        val second = places.first { it.card == card("Herz Dame") }
        assertEquals(cards("Herz Dame"), table.touched(second.topLeft + Offset(10f, 1f), places)?.cards)
        assertEquals(cards("Kreuz König"), table.touched(second.topLeft + Offset(10f, -1f), places)?.cards)
    }

    /** Nobody can aim at a strip that is much lower than a finger. */
    @Test
    fun `where the cards lie very close together the neighbour is in question as well`() {
        val table = table(296, 290)
        val places = table.places(crowded)
        assertTrue(strips(places.filter { it.faceUp }, column(1)).all { it < 16 * table.dp })
        val second = places.first { it.card == card("Herz Dame") }
        assertEquals(cards("Herz Dame, Kreuz König"), table.touched(second.topLeft + Offset(10f, 1f), places)?.cards)
        assertEquals(cards("Kreuz König, Herz Dame"), table.touched(second.topLeft + Offset(10f, -1f), places)?.cards)
    }

    @Test
    fun `a card lands where it covers most, but only on a possible target`() {
        val table = table(388, 675)
        val from = column(3)
        fun dropped(pile: Pile, dx: Float = 0f, dy: Float = 0f) =
            table.slot(pile).translate(Offset(dx * table.card.width, dy * table.card.height))
        val targets = listOf(hearts, column(2), column(5))
        assertEquals(column(5), table.landing(dropped(column(5)), targets, from))
        assertEquals(column(5), table.landing(dropped(column(5), dx = 0.4f, dy = 3f), targets, from))
        assertEquals(hearts, table.landing(dropped(hearts, dx = -0.3f, dy = 0.3f), targets, from))
        // Let go halfway to the neighbour: the nearer one counts.
        assertEquals(column(2), table.landing(dropped(column(2), dx = 0.45f), targets, from))
        assertNull(table.landing(dropped(column(3), dx = -0.4f), targets, from))
        // Clearly on a column that does not take it, although it touches one that does.
        assertNull(table.landing(dropped(column(6), dx = -0.25f), targets, from))
        assertNull(table.landing(dropped(column(7)), targets, from))
        assertNull(table.landing(dropped(column(5)), emptyList(), from))
    }

    /** Many boards as they really come up: nothing outside the table, and the cards of a column lie in order. */
    @Test
    fun `random games fit on every table`() {
        for (deal in 1..40) {
            val random = StableRandom(deal.toLong())
            val drawCount = if (deal % 2 == 0) 3 else 1
            var board = Board.deal(deal, drawCount)
            repeat(120) {
                val moves = board.allMoves().ifEmpty { return@repeat }
                board = board.play(moves[random.nextInt(moves.size)])!!
            }
            for ((width, height) in tables) {
                val table = table(width, height, drawCount, dp = 2.625f)
                val places = table.places(board)
                assertEquals(Card.deck.toSet(), places.map { it.card }.toSet())
                assertEquals(52, places.size)
                val all = Rect(0f, 0f, table.width, table.height).inflate(0.5f)
                assertTrue(places.map { Rect(it.topLeft, table.card) }.all { it == all.intersect(it) }, "deal $deal, $width x $height")
                for (pile in Pile.columns) {
                    assertTrue(strips(places, pile).all { it > 0f && table.covers(Offset(0f, it)) }, "deal $deal, $width x $height: $pile")
                }
            }
        }
    }
}
