package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Undo and stored games. */
class PatienceRoundTest {

    private fun round(deal: Int = 1, drawCount: Int = 1, moves: String = ""): PatienceRound =
        Move.read(moves)!!.fold(PatienceRound.start(deal, drawCount)) { round, move -> round.play(move)!! }

    private fun assertSame(expected: PatienceRound, actual: PatienceRound?, message: String? = null) {
        assertNotNull(actual, message)
        assertEquals(expected.board, actual.board, message)
        assertEquals(expected.moves, actual.moves, message)
        assertEquals(expected.encode(), actual.encode(), message)
    }

    @Test
    fun `a stored game is its deal and its moves`() {
        assertEquals("1|1|1|", round().encode())
        assertEquals("1|1|1|2c6d7dss", round(moves = "2c6d7dss").encode())
        assertEquals("1|3|7|7as", round(deal = 7, drawCount = 3, moves = "7as").encode())
    }

    @Test
    fun `an impossible move changes nothing`() {
        assertNull(round().play(Move(column(1), column(2))))
    }

    @Test
    fun `every move can be taken back, up to the start`() {
        val moves = Move.read(solution(1).second)!!
        val rounds = moves.runningFold(round(deal = solution(1).first)) { round, move -> round.play(move)!! }
        assertTrue(rounds.last().board.isWon)
        var round = rounds.last()
        for ((nth, before) in rounds.dropLast(1).withIndex().reversed()) {
            assertEquals(moves[nth], round.lastMove)
            round = round.undo()!!
            assertSame(before, round)
        }
        assertEquals(0, round.moves)
        assertNull(round.lastMove)
        assertNull(round.undo())
    }

    private fun solution(drawCount: Int): Pair<Int, String> = solutions(drawCount).first()

    /** After every move of random games: what is stored gives the same game again, and it can be taken back as before. */
    @Test
    fun `a stored game is read as it was`() {
        for (seed in 1L..40L) {
            val random = StableRandom(seed)
            val drawCount = if (seed % 2 == 0L) 3 else 1
            var round = PatienceRound.start(DealBank.pick(seed, drawCount), drawCount)
            repeat(80) {
                val undone = round.undo()
                val moves = round.board.allMoves()
                round = if (undone != null && random.nextInt(8) == 0) undone else round.play(moves[random.nextInt(moves.size)])!!
                val read = PatienceRound.decode(round.encode(), drawCount)
                assertSame(round, read, "seed $seed")
                round.undo()?.let { assertSame(it, read!!.undo(), "seed $seed") }
            }
        }
    }

    @Test
    fun `texts that are no stored game`() {
        val broken = listOf(
            "", "|", "|||", "||||", "kaputt", "1", "1|", "1|1", "1|1|1", "1|1||", "1|||", "1|1|1||", "1|1|1|s|",
            " 1|1|1|", "1|1|1| ", "1|1|1|\n",
            // Other version, other variant, unknown variant.
            "2|1|1|", "0|1|1|", "1|3|1|", "1|2|1|", "1|-1|1|",
            // A deal that is not in the bank (2 has no solution), no number, a number written in another way.
            "1|1|2|", "1|1|0|", "1|1|-1|", "1|1|1.0|", "1|1|x|", "1|1|01|", "1|1|+1|", "1|1|99999999999999999999|", "1|1|2147483647|",
            // Signs that are no moves, half a move, moves the rules do not allow.
            "1|1|1|x", "1|1|1|6", "1|1|1|s6", "1|1|1|8d", "1|1|1|0d", "1|1|1|e1", "1|1|1|S",
            "1|1|1|12", "1|1|1|11", "1|1|1|1s", "1|1|1|1w", "1|1|1|ww",
            "1|1|1|w1", "1|1|1|a1", "1|1|1|6d6d", "1|1|1|7d",
            "{\"a\":1}", "1|1|1|" + "s".repeat(1_000_000), "1".repeat(1_000_000), "|".repeat(1_000_000),
        )
        for (text in broken) assertNull(PatienceRound.decode(text, drawCount = 1), text.take(40))
        assertNotNull(PatienceRound.decode("1|1|1|6d7d", drawCount = 1))
    }

    @Test
    fun `nothing goes on after the end`() {
        val (deal, moves) = solution(1)
        val end = round(deal = deal, moves = moves).encode()
        assertTrue(PatienceRound.decode(end, drawCount = 1)!!.board.isWon)
        // The rules alone would let the king of clubs come back into an empty column.
        assertTrue(round(deal = deal, moves = moves).board.allows(Move(clubs, column(1))))
        assertNull(PatienceRound.decode(end + "a1", drawCount = 1))
    }

    /** One character of a stored game changed, missing or added: it is no game or another one, but never a broken one. */
    @Test
    fun `falsified games are read only if every move is possible`() {
        val text = round(deal = solution(1).first, moves = solution(1).second.take(80).dropLastWhile { it != 's' }).encode()
        var read = 0
        for (i in text.indices) {
            for (sign in "0123456789abcdswx|- ") {
                val falsified = listOf(text.replaceRange(i, i + 1, "$sign"), text.replaceRange(i, i, "$sign"), text.removeRange(i, i + 1))
                for (changed in falsified) {
                    val round = PatienceRound.decode(changed, drawCount = 1) ?: continue
                    read++
                    assertEquals(changed, round.encode())
                    assertEquals(Card.deck.toSet(), round.board.allCards().toSet(), changed)
                }
            }
        }
        assertTrue(read > 0)
    }

    @Test(timeout = 5_000)
    fun `a very long game is still read quickly`() {
        val round = round(moves = "s".repeat(40_000))
        assertSame(round, PatienceRound.decode(round.encode(), drawCount = 1))
    }
}
