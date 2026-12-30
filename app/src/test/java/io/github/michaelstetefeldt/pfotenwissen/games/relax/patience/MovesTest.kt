package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a tap does, which moves are offered, and putting away the rest. */
class MovesTest {

    @Test
    fun `a tap puts a card away if it can, else into a column`() {
        val board = boardOf("Herz 5", "Pik 6", "Karo 9", waste = "Kreuz 4", away = mapOf(Suit.HEARTS to 4))
        assertEquals(Move(column(1), hearts), board.tap(column(1), card("Herz 5")))
        assertEquals(Move(Pile.Waste, column(1)), board.tap(Pile.Waste, card("Kreuz 4")))
        assertNull(board.tap(column(3), card("Karo 9")))
    }

    @Test
    fun `a tap moves the card with all that lies on it, and only if that card itself fits`() {
        val board = boardOf("Herz 9, Pik 8, Karo 7", "Karo 9", "Kreuz 8")
        assertEquals(Move(column(1), column(2)), board.tap(column(1), card("Pik 8")))
        assertEquals(Move(column(1), column(3)), board.tap(column(1), card("Karo 7")))
        assertNull(board.tap(column(1), card("Herz 9")))
    }

    @Test
    fun `of two columns the one with fewer hidden cards is chosen`() {
        val board = boardOf("Herz 5", "Kreuz 2, Karo 2 | Pik 6", "Kreuz 3 | Kreuz 6")
        assertEquals(Move(column(1), column(3)), board.tap(column(1), card("Herz 5")))
    }

    @Test
    fun `a tap on a foundation takes its topmost card back if a column takes it`() {
        val away = mapOf(Suit.HEARTS to 5, Suit.CLUBS to 5)
        val board = boardOf("Pik 6", away = away)
        assertEquals(Move(hearts, column(1)), board.tap(hearts, card("Herz 5")))
        assertNull(board.tap(clubs, card("Kreuz 5")))
    }

    @Test
    fun `a king that already has a column for himself stays there`() {
        val board = boardOf("Pik König, Herz Dame", "", "Kreuz 2 | Karo König", "", "Pik 2", "Pik 3", "Pik 4")
        assertNull(board.tap(column(1), card("Pik König")))
        // One empty column is as good as the other.
        assertEquals(listOf(Move(column(3), column(2))), board.movesFrom(column(3)))
        // Whoever wants to can still drag them there.
        assertEquals(listOf(column(2), column(4)), board.placesFor(column(1), card("Pik König")))
        assertEquals(listOf(column(2), column(4)), board.placesFor(column(3), card("Karo König")))
    }

    @Test
    fun `places for a dragged card`() {
        val board = boardOf("Herz 5", "Pik 6", "Kreuz 6", "Karo 6", away = mapOf(Suit.HEARTS to 4))
        assertEquals(listOf(hearts, column(2), column(3)), board.placesFor(column(1), card("Herz 5")))
        assertEquals(emptyList(), board.placesFor(column(2), card("Pik 6")))
    }

    @Test
    fun `a tap on a whole pile moves its topmost fitting card, side steps last`() {
        // The 7 could only change from one black 8 to the other; the 8 below it goes with it to a 9 and turns a card over.
        val board = boardOf("Kreuz 2 | Pik 8, Herz 7", "Kreuz 8", "Karo 9")
        assertEquals(Move(column(1), column(3)), board.tap(column(1)))
        assertEquals(Move(column(1), column(2)), boardOf("Kreuz 2 | Pik 8, Herz 7", "Kreuz 8").tap(column(1)))
        assertNull(board.tap(column(3)))
        assertNull(board.tap(column(7)))
    }

    @Test
    fun `a tap on the stock turns over cards as long as there are any`() {
        assertEquals(Move.DRAW, boardOf(stock = "Herz 2").tap(Pile.Stock))
        assertEquals(Move.DRAW, boardOf(waste = "Herz 2").tap(Pile.Stock))
        assertNull(boardOf("Herz 2").tap(Pile.Stock))
        assertEquals(emptyList(), boardOf("Herz 2").movesFrom(Pile.Stock))
        assertEquals(listOf(Move.DRAW), boardOf(stock = "Herz 2").movesFrom(Pile.Stock))
    }

    @Test
    fun `the rest can be put away once nothing is hidden and all cards can go straight there`() {
        val away = mapOf(Suit.CLUBS to 11, Suit.SPADES to 11, Suit.HEARTS to 12, Suit.DIAMONDS to 12)
        val board = boardOf("Karo König, Pik Dame", "Pik König", stock = "Herz König, Kreuz Dame, Kreuz König", away = away)
        val moves = assertNotNull(board.finishingMoves())
        assertTrue(moves.fold(board) { b, move -> b.play(move)!! }.isWon)
        assertEquals(6, moves.count { it.to is Pile.Foundation })
        assertNull(boardOf("Pik König | Karo König, Pik Dame", away = away).finishingMoves())
    }

    @Test
    fun `the rest cannot be put away if a card in the stock is out of reach`() {
        // Three at a time: only every third card comes to lie on top, and none of them fits.
        val away = mapOf(Suit.CLUBS to 10, Suit.SPADES to 13, Suit.HEARTS to 13, Suit.DIAMONDS to 13)
        assertNull(boardOf(stock = "Kreuz Bube, Kreuz Dame, Kreuz König", away = away, drawCount = 3).finishingMoves())
        assertNotNull(boardOf(stock = "Kreuz König, Kreuz Dame, Kreuz Bube", away = away, drawCount = 3).finishingMoves())
        assertNotNull(boardOf(stock = "Kreuz Bube, Kreuz Dame, Kreuz König", away = away, drawCount = 1).finishingMoves())
    }

    @Test
    fun `with one card at a time the rest can be put away as soon as nothing is hidden`() {
        for (deal in DealBank.deals(1).take(30)) {
            var board = Board.deal(deal, drawCount = 1)
            while (board.hiddenCards > 0) {
                assertNull(board.finishingMoves(), "deal $deal")
                board = board.play(board.hint()!!)!!
            }
            assertTrue(board.finishingMoves()!!.fold(board) { b, move -> b.play(move)!! }.isWon, "deal $deal")
        }
    }

    @Test
    fun `nothing is left to put away in the end`() {
        assertNull(boardOf(away = Suit.entries.associateWith { Card.KING }).finishingMoves())
    }

    /** The moves offered are allowed, and a tap never does anything that is not offered. */
    @Test
    fun `random games offer only allowed moves`() {
        for (deal in 1..60) {
            val random = StableRandom(deal.toLong())
            var board = Board.deal(deal, drawCount = if (deal % 2 == 0) 3 else 1)
            repeat(150) {
                for (pile in Pile.all) {
                    val moves = board.movesFrom(pile)
                    assertTrue(moves.all { it.from == pile && board.allows(it) }, "deal $deal: $moves")
                    assertEquals(moves.isEmpty(), board.tap(pile) == null, "deal $deal: $pile")
                    board.tap(pile)?.let { assertTrue(it in moves, "deal $deal: $it") }
                    for (card in board.loose(pile)) {
                        val places = board.placesFor(pile, card)
                        assertTrue(places.all { board.cardsOf(Move(pile, it)).first() == card }, "deal $deal: $card")
                        board.tap(pile, card)?.let { assertTrue(it.to in places, "deal $deal: $it") }
                    }
                }
                val moves = board.allMoves().ifEmpty { return@repeat }
                board = board.play(moves[random.nextInt(moves.size)])!!
            }
        }
    }
}
