package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BoardTest {

    @Test
    fun `a new deal has seven columns with the topmost card open, and the rest is stock`() {
        val board = Board.deal(1, drawCount = 1)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), board.columns.map { it.hidden.size })
        assertTrue(board.columns.all { it.open.size == 1 })
        assertEquals(24, board.stockSize)
        assertEquals(emptyList(), board.waste)
        assertEquals(0, board.cardsAway)
        assertEquals(Card.deck.toSet(), board.allCards().toSet())
        assertEquals(52, board.allCards().size)
        assertFalse(board.isWon)
    }

    @Test
    fun `columns go down in alternating colours`() {
        val board = boardOf("Herz 8", "Pik 7", "Kreuz 9", "Karo 7", "Pik 9", "Karo 9")
        assertEquals(cards("Herz 8, Pik 7"), board.play(Move(column(2), column(1)))!!.columns[0].open)
        assertEquals(cards("Kreuz 9, Herz 8"), board.play(Move(column(1), column(3)))!!.columns[2].open)
        // Same colour, same rank, two ranks apart, upwards.
        assertNull(board.play(Move(column(4), column(1))))
        assertNull(board.play(Move(column(5), column(3))))
        assertNull(board.play(Move(column(2), column(3))))
        assertNull(board.play(Move(column(6), column(1))))
        assertNull(board.play(Move(column(1), column(2))))
    }

    @Test
    fun `cards lying on a card go along, and those below it stay`() {
        val board = boardOf("Kreuz 2 | Karo 9, Pik 8, Herz 7, Pik 6", "Karo 9 | Herz 9")
        val after = board.play(Move(column(1), column(2)))!!
        assertEquals(Column(cards("Kreuz 2"), cards("Karo 9")), after.columns[0])
        assertEquals(Column(cards("Karo 9"), cards("Herz 9, Pik 8, Herz 7, Pik 6")), after.columns[1])
        assertEquals(cards("Pik 8, Herz 7, Pik 6"), board.cardsOf(Move(column(1), column(2))))
    }

    @Test
    fun `the hidden card turns over once it lies on top`() {
        val board = boardOf("Kreuz 2, Karo 5 | Pik 8, Herz 7", "Herz 9")
        assertEquals(Column(cards("Kreuz 2"), cards("Karo 5")), board.play(Move(column(1), column(2)))!!.columns[0])
    }

    @Test
    fun `hidden cards never move`() {
        val board = boardOf("Kreuz 7 | Herz 2", "Herz 8")
        assertNull(board.play(Move(column(1), column(2))))
    }

    @Test
    fun `only a king goes to an empty column, alone or with what lies on him`() {
        val board = boardOf("Kreuz 2 | Karo König, Pik Dame, Herz Bube", "", "Kreuz 3 | Herz Dame", waste = "Pik König")
        assertEquals(cards("Karo König, Pik Dame, Herz Bube"), board.play(Move(column(1), column(2)))!!.columns[1].open)
        assertEquals(cards("Pik König"), board.play(Move(Pile.Waste, column(2)))!!.columns[1].open)
        assertNull(board.play(Move(column(3), column(2))))
    }

    @Test
    fun `foundations grow by suit from the ace`() {
        val board = boardOf("Herz Ass", "Pik Ass", "Herz 2", "Pik 5, Herz 3")
        assertNull(board.play(Move(column(3), hearts)))
        assertNull(board.play(Move(column(1), spades)))
        val one = board.play(Move(column(1), hearts))!!
        assertEquals(1, one.height(Suit.HEARTS))
        assertNull(one.play(Move(column(2), hearts)))
        val two = one.play(Move(column(3), hearts))!!
        assertEquals(2, two.height(Suit.HEARTS))
        assertEquals(3, two.play(Move(column(4), hearts))!!.height(Suit.HEARTS))
        assertEquals(0, two.height(Suit.SPADES))
    }

    @Test
    fun `only the topmost card of a column goes onto a foundation`() {
        val board = boardOf("Herz 2, Pik Ass", away = mapOf(Suit.HEARTS to 1))
        assertNull(board.play(Move(column(1), hearts)))
        assertNotNull(board.play(Move(column(1), spades)))
    }

    @Test
    fun `a card comes back from a foundation into a column, but goes onto no other foundation`() {
        val board = boardOf("Pik 6", "Kreuz 5", "", away = mapOf(Suit.HEARTS to 5, Suit.SPADES to 13))
        val back = board.play(Move(hearts, column(1)))!!
        assertEquals(4, back.height(Suit.HEARTS))
        assertEquals(cards("Pik 6, Herz 5"), back.columns[0].open)
        assertNull(board.play(Move(hearts, column(2))))
        assertNull(board.play(Move(hearts, diamonds)))
        assertEquals(cards("Pik König"), board.play(Move(spades, column(3)))!!.columns[2].open)
        assertNull(board.play(Move(clubs, column(3))))
    }

    @Test
    fun `the stock turns over one card at a time, and the waste without shuffling`() {
        val start = boardOf(stock = "Herz 2, Pik 9, Karo König")
        val turned = generateSequence(start) { it.play(Move.DRAW) }.take(5).toList()
        assertEquals(listOf(0, 1, 2, 3, 0), turned.map { it.waste.size })
        assertEquals(listOf("Herz 2", "Pik 9", "Karo König"), turned.slice(1..3).map { it.loose(Pile.Waste).single().label })
        assertEquals(start, turned.last())
    }

    @Test
    fun `three cards at a time, fewer if fewer are left, and only the topmost can be played`() {
        val start = boardOf("Karo 10", "Karo 3", stock = "Herz 2, Kreuz 2, Pik 9, Karo König, Pik 4", drawCount = 3)
        val once = start.play(Move.DRAW)!!
        assertEquals(cards("Herz 2, Kreuz 2, Pik 9"), once.waste)
        assertNull(once.play(Move(Pile.Waste, column(2))))
        val played = once.play(Move(Pile.Waste, column(1)))!!
        assertEquals(cards("Herz 2, Kreuz 2"), played.waste)
        assertEquals(cards("Karo 3, Kreuz 2"), played.play(Move(Pile.Waste, column(2)))!!.columns[1].open)
        val rest = played.play(Move.DRAW)!!
        assertEquals(0, rest.stockSize)
        assertEquals(cards("Pik 4"), rest.loose(Pile.Waste))
        assertEquals(cards("Herz 2, Kreuz 2, Karo König, Pik 4"), rest.play(Move.DRAW)!!.talon)
        assertEquals(0, rest.play(Move.DRAW)!!.turned)
    }

    @Test
    fun `without cards there is nothing to turn over, and nothing goes back to the stock`() {
        assertNull(boardOf("Herz 2").play(Move.DRAW))
        val board = boardOf("Herz 2", "Pik Ass", waste = "Pik 9", stock = "Karo 3")
        for (from in Pile.all - Pile.Stock) for (to in listOf(Pile.Stock, Pile.Waste)) assertNull(board.play(Move(from, to)), "$from")
        for (to in Pile.all - Pile.Waste) assertNull(board.play(Move(Pile.Stock, to)), "$to")
        for (pile in Pile.all) assertNull(board.play(Move(pile, pile)), "$pile")
    }

    @Test
    fun `it is won when all four kings are away`() {
        val board = boardOf("Karo König", away = mapOf(Suit.CLUBS to 13, Suit.SPADES to 13, Suit.HEARTS to 13, Suit.DIAMONDS to 12))
        assertFalse(board.isWon)
        val won = board.play(Move(column(1), diamonds))!!
        assertTrue(won.isWon)
        assertEquals(52, won.cardsAway)
    }

    /** Whatever is played: no card gets lost or doubled, and every column stays as [Column] promises. */
    @Test
    fun `random games keep all cards in order`() {
        for (deal in 1..60) {
            val random = StableRandom(deal.toLong())
            var board = Board.deal(deal, drawCount = if (deal % 2 == 0) 3 else 1)
            repeat(200) {
                val moves = board.allMoves().ifEmpty { return@repeat }
                board = board.play(moves[random.nextInt(moves.size)])!!
                assertEquals(Card.deck.toSet(), board.allCards().toSet(), "deal $deal")
                assertEquals(52, board.allCards().size, "deal $deal")
                for (column in board.columns) {
                    assertTrue(column.hidden.isEmpty() || column.open.isNotEmpty(), "deal $deal: $column")
                    column.open.zipWithNext { below, above -> assertTrue(Column(open = listOf(below)).takes(above), "deal $deal: $column") }
                }
            }
        }
    }
}
