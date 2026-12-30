package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HintsTest {

    /** The first [count] tips for someone who follows them. */
    private fun tips(start: Board, count: Int): List<Move> {
        var board = start
        return List(count) { board.hint()!!.also { move -> board = board.play(move)!! } }
    }

    @Test
    fun `turning over a hidden card comes first`() {
        // The 9 from the waste would fit as well.
        val board = boardOf("Kreuz 2 | Herz 7", "Kreuz 8", "Karo 10", waste = "Pik 9", stock = "Karo 2")
        assertEquals(Move(column(1), column(2)), board.hint())
    }

    @Test
    fun `the column with more hidden cards comes first`() {
        val board = boardOf("Kreuz 2 | Herz 7", "Kreuz 3, Kreuz 4 | Karo 7", "Pik 8")
        assertEquals(Move(column(2), column(3)), board.hint())
    }

    @Test
    fun `shifting cards is worth it if it leads to something`() {
        // The 5 can go away and turn over a card, but first the 4 on it has to go.
        val five = boardOf("Kreuz 2 | Herz 5, Pik 4", "Karo 5", away = mapOf(Suit.HEARTS to 4))
        assertEquals(listOf(Move(column(1), column(2)), Move(column(1), hearts)), tips(five, 2))
        // The king needs an empty column.
        val king = boardOf("Herz 8", "Pik 9", "Kreuz 2 | Karo König", "Pik 2", "Pik 3", "Pik 4", "Pik 5")
        assertEquals(listOf(Move(column(1), column(2)), Move(column(3), column(1))), tips(king, 2))
    }

    @Test
    fun `an ace or a two goes away at once`() {
        assertEquals(Move(column(1), hearts), boardOf("Pik 9, Herz Ass", "Karo 3").hint())
        assertEquals(Move(column(1), hearts), boardOf("Pik 9, Herz 2", "Pik 3", away = mapOf(Suit.HEARTS to 1)).hint())
    }

    @Test
    fun `the stock helps if one of its cards fits`() {
        assertEquals(Move.DRAW, boardOf("Karo 2 | Herz 8", stock = "Karo Dame, Pik 7").hint())
        // It lies on the waste already, but below another one: turn over.
        assertEquals(Move.DRAW, boardOf("Karo 2 | Herz 8", waste = "Pik 7, Karo Dame").hint())
        assertNull(boardOf("Karo 2 | Herz 8", stock = "Karo Dame, Pik 9").hint())
    }

    @Test
    fun `three at a time, a card below the topmost one is no help`() {
        assertNull(boardOf("Karo 2 | Herz 8", stock = "Karo Dame, Pik 7, Herz Dame", drawCount = 3).hint())
        assertEquals(Move.DRAW, boardOf("Karo 2 | Herz 8", stock = "Karo Dame, Herz Dame, Pik 7", drawCount = 3).hint())
    }

    @Test
    fun `a card comes back from its foundation if another one needs it`() {
        // The 4 turns over a hidden card, but no red 5 is left in a column.
        val board = boardOf("Karo 2 | Pik 4", "Kreuz 6", away = mapOf(Suit.HEARTS to 5))
        assertEquals(listOf(Move(hearts, column(2)), Move(column(1), column(2))), tips(board, 2))
    }

    /** Almost won, but with the empty columns there are hundreds of ways to shift the cards about before one helps. */
    @Test
    fun `a tangled board is no dead end`() {
        var board = boardOf(
            "Pik 7, Herz 6, Pik 5, Karo 4, Pik 3",
            "Karo König, Kreuz Dame, Karo Bube, Pik 10, Karo 9, Pik 8, Karo 7, Kreuz 6, Karo 5",
            "Herz König, Pik Dame, Herz Bube, Kreuz 10, Herz 9, Kreuz 8, Herz 7, Pik 6, Herz 5, Pik 4",
            "",
            "Pik 2, Kreuz König | Kreuz Bube, Karo 10, Pik 9, Herz 8",
            "Pik König, Karo Dame, Pik Bube, Herz 10, Kreuz 9, Karo 8, Kreuz 7, Karo 6",
            "",
            stock = "Herz Dame",
            away = mapOf(Suit.CLUBS to 5, Suit.SPADES to 1, Suit.HEARTS to 4, Suit.DIAMONDS to 3),
        )
        assertEquals(Card.deck.toSet(), board.allCards().toSet())
        var tips = 0
        while (!board.isWon) {
            board = board.play(assertNotNull(board.hint(), "after $tips tips"))!!
            assertTrue(++tips < 100)
        }
    }

    @Test
    fun `nothing useful in sight`() {
        assertNull(boardOf("Karo 2 | Herz 8", "Karo 4 | Pik 5").hint())
        // From one 8 to the other and back: no use.
        assertNull(boardOf("Karo 2 | Kreuz 8, Herz 7", "Karo 4 | Pik 8").hint())
        // A king with a column for himself has no reason to move to another one.
        assertNull(boardOf("Pik König", "", "Karo 4 | Pik 5").hint())
        assertNull(boardOf(away = Suit.entries.associateWith { Card.KING }).hint())
    }

    @Test
    fun `in the end it tells what putting away the rest would do`() {
        val board = boardOf(
            "Karo König, Pik Dame",
            "Pik König",
            "Herz König",
            away = mapOf(Suit.CLUBS to 13, Suit.SPADES to 11, Suit.HEARTS to 12, Suit.DIAMONDS to 12),
        )
        assertEquals(board.finishingMoves()!!.first(), board.hint())
    }

    /** Whoever follows the tips never comes back to a board seen before, whether the game is won or gets stuck. */
    @Test
    fun `tips never lead round in circles`() {
        for (drawCount in listOf(1, 3)) {
            for (deal in 1..60) {
                var board = Board.deal(deal, drawCount)
                val seen = mutableSetOf(board)
                while (true) {
                    val move = board.hint() ?: break
                    board = checkNotNull(board.play(move)) { "deal $deal: $move" }
                    assertTrue(seen.add(board), "deal $deal, draw $drawCount, after ${seen.size} moves")
                }
            }
        }
    }
}
