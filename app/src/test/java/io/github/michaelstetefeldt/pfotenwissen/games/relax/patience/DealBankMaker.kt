package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.concurrent.thread

/**
 * Chooses the deals for [DealBank], in the order of their numbers: the solver has to find a way ([DealSolver]), and the
 * tips alone have to lead to the end as well. In a simulation, a player without any plan won such deals about four times
 * as often as those only the solver gets through, and this is a game to relax.
 *
 * It takes about a minute with two cores and is only needed for a new bank, so it runs on request only: with the system
 * property "patience.bank" set to an existing folder. Gradle hands it on with
 * JAVA_TOOL_OPTIONS=-Dpatience.bank=/tmp/bank ./gradlew :app:testDebugUnitTest --tests '*.DealBankMaker'
 * The folder then holds, for either variant, the solutions for the test resources and the numbers for [DealBank]. The
 * same rules and tips always give the same bank. The one in use was chosen when the tips still looked at fewer boards:
 * a new run would take in a few more deals, but the tips lead to the end of all those chosen then.
 */
class DealBankMaker {

    @Test
    fun make() {
        val folder = System.getProperty("patience.bank")?.let(::File)
        assumeTrue("only on request", folder != null)
        listOf(1, 3).map { drawCount -> thread { make(drawCount, folder!!) } }.forEach { it.join() }
    }

    private fun make(drawCount: Int, folder: File) {
        val solutions = generateSequence(1) { it + 1 }
            .filter { tipsLeadToTheEnd(it, drawCount) }
            .mapNotNull { deal -> DealSolver(MAX_BOARDS).solve(Board.deal(deal, drawCount))?.let { deal to it } }
            .take(SIZE)
            .toList()
        val written = solutions.map { (deal, moves) -> "$deal ${moves.joinToString("") { it.code }}\n" }
        folder.resolve("solutions_$drawCount.txt").writeText(written.joinToString(""))
        val lines = solutions.map { "${it.first}" }.chunked(24).joinToString("\n") { "        \"${it.joinToString(" ")}\"," }
        folder.resolve("deals_$drawCount.txt").writeText(lines + "\n")
    }

    companion object {
        const val SIZE = 500
        private const val MAX_BOARDS = 20_000

        internal fun tipsLeadToTheEnd(deal: Int, drawCount: Int): Boolean {
            var board = Board.deal(deal, drawCount)
            while (!board.isWon) board = board.hint()?.let(board::play) ?: return false
            return true
        }
    }
}
