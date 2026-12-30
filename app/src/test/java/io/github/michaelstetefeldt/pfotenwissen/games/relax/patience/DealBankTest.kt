package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The complete solutions of all deals in the bank, as deal and moves, in the order of the bank. */
internal fun solutions(drawCount: Int): List<Pair<Int, String>> =
    checkNotNull(DealBankTest::class.java.getResource("/relax/patience/solutions_$drawCount.txt")).readText().lines()
        .filter { it.isNotEmpty() }
        .map { line -> line.substringBefore(' ').toInt() to line.substringAfter(' ') }

class DealBankTest {

    /** The proof that every deal can be solved: a complete solution for each, played by the rules of the game. */
    @Test
    fun `every deal in the bank can be solved`() {
        for (drawCount in listOf(1, 3)) {
            val solutions = solutions(drawCount)
            assertEquals(DealBank.deals(drawCount), solutions.map { it.first })
            for ((deal, moves) in solutions) {
                val end = Move.read(moves)!!.fold(PatienceRound.start(deal, drawCount)) { round, move ->
                    checkNotNull(round.play(move)) { "deal $deal, draw $drawCount: ${move.code} after ${round.moves} moves" }
                }
                assertTrue(end.board.isWon, "deal $deal, draw $drawCount")
            }
        }
    }

    @Test
    fun `there are 500 different deals for each variant`() {
        for (drawCount in listOf(1, 3)) {
            assertEquals(DealBankMaker.SIZE, DealBank.deals(drawCount).size)
            assertEquals(DealBankMaker.SIZE, DealBank.deals(drawCount).toSet().size)
        }
    }

    /** If this fails, stored games and the whole bank are worthless: the numbers would stand for other cards. */
    @Test
    fun `a number always stands for the same cards`() {
        assertEquals(EXPECTED_1, described(1))
        assertEquals(EXPECTED_1075, described(1075))
        assertEquals(1, DealBank.deals(1).first())
        assertEquals(1075, DealBank.deals(1).last())
    }

    /** Column by column from the lowest card to the topmost one, then the stock from the first card to the last one. */
    private fun described(deal: Int): String {
        val board = Board.deal(deal, drawCount = 1)
        return (board.columns.map { it.hidden + it.open } + listOf(board.talon)).joinToString(" / ") { cards ->
            cards.joinToString(" ") { it.suit.label.take(2) + it.sign }
        }
    }

    @Test
    fun `the seed decides which deal comes`() {
        for (drawCount in listOf(1, 3)) {
            val picked = (0L until 5_000L).map { DealBank.pick(it, drawCount) }
            assertEquals(picked, (0L until 5_000L).map { DealBank.pick(it, drawCount) })
            assertEquals(DealBank.deals(drawCount).toSet(), picked.toSet())
        }
    }

    /** What the bank promises besides; DealBankMaker checked it for all of them. */
    @Test
    fun `the tips alone lead to the end`() {
        for (drawCount in listOf(1, 3)) {
            for (deal in DealBank.deals(drawCount).filterIndexed { i, _ -> i % 20 == 0 }) {
                assertTrue(DealBankMaker.tipsLeadToTheEnd(deal, drawCount), "deal $deal, draw $drawCount")
            }
        }
    }

    private companion object {
        const val EXPECTED_1 = "He10 / Kr9 HeA / Ka3 He8 PiB / Kr5 Ka5 Kr10 He4 / Kr3 Pi5 Ka6 Pi4 HeD / He9 Pi2 Kr8 PiK Pi9 KaA / " +
            "Kr7 KrD Ka8 Kr6 KrB PiD Ka2 / " +
            "Pi8 Pi10 Pi6 Kr4 KrK Pi7 He5 PiA Pi3 KaB KaK He7 He6 Ka9 KaD KrA Kr2 HeB He2 He3 HeK Ka7 Ka4 Ka10"
        const val EXPECTED_1075 = "Pi6 / Pi8 He3 / Ka6 Ka2 KrD / Pi5 PiD Kr9 KrB / He4 Ka3 Ka10 He7 HeK / KaB HeA He2 KrA Ka4 Kr4 / " +
            "HeD Pi10 He8 Kr2 PiA KaA Kr10 / " +
            "Pi7 Ka5 Ka9 PiB He6 Ka8 He10 Kr6 Kr3 PiK Kr5 He9 Kr7 Pi2 KaD Kr8 HeB Pi9 He5 Pi4 KaK Ka7 KrK Pi3"
    }
}
