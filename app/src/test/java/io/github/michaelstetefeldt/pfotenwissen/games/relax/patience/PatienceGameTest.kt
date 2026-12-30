package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The game on the screen, from the first move to the result, and what TalkBack finds there. */
internal class PatienceGameTest : PatienceOnScreen() {

    private fun seedFor(deal: Int, drawCount: Int): Long = generateSequence(0L) { it + 1 }.first { DealBank.pick(it, drawCount) == deal }

    private val SemanticsNode.namedActions get() = config.getOrNull(SemanticsActions.CustomActions).orEmpty()

    /** Makes [move] like TalkBack: with an action of the pile the cards come from, found by its name. */
    private fun act(board: Board, move: Move) {
        val node = node(board, move.from)
        val label = board.nameOf(move)
        val action = node.namedActions.firstOrNull { it.label == label }?.action
            ?: node.config.getOrNull(SemanticsActions.OnClick)?.takeIf { it.label == label }?.action
        compose.runOnUiThread { assertTrue(assertNotNull(action, "$label: ${board.describe(move.from)}")()) }
        compose.waitForIdle()
    }

    private fun waitFor(said: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription(said).fetchSemanticsNodes().isNotEmpty() }

    /** From the first card to the result, only with the actions TalkBack offers. */
    private fun playWithActions(drawCount: Int) {
        val (deal, codes) = solutions(drawCount).first()
        start(drawCount, seed = seedFor(deal, drawCount))
        var round = PatienceRound.start(deal, drawCount)
        for (move in Move.read(codes)!!) {
            assertEquals(round.moves, saves.size)
            act(round.board, move)
            round = round.play(move)!!
            assertEquals(round.encode(), saves.last())
        }
        assertTrue(round.board.isWon)
        // The finished table stays for a moment, and nobody can change it any more.
        compose.onNodeWithText("Abgelegt: 52 von 52").assertExists()
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        compose.onNodeWithText("Tipp").assertIsNotEnabled()
        for (pile in Pile.all) {
            assertEquals(null, node(round.board, pile).config.getOrNull(SemanticsActions.OnClick), "$pile")
            assertEquals(emptyList(), node(round.board, pile).namedActions, "$pile")
        }
        val king = node(round.board, hearts).boundsInRoot.center
        compose.onRoot().performTouchInput { click(king) }
        drag(king, node(round.board, column(3)).boundsInRoot.center)
        assertEquals(round.moves, saves.size)

        compose.mainClock.advanceTimeBy(600)
        assertEquals(emptyList(), outcomes)
        compose.mainClock.advanceTimeBy(400)
        val expected = RelaxOutcome("Die Patience ist aufgegangen!", solved = true, detail = "Mit ${round.moves} Zügen")
        assertEquals(listOf(expected), outcomes)
        compose.mainClock.advanceTimeBy(5_000)
        assertEquals(1, outcomes.size)
    }

    @Test
    fun `a whole game with nothing but accessibility actions, one card at a time`() = playWithActions(drawCount = 1)

    @Test
    fun `a whole game with nothing but accessibility actions, three cards at a time`() = playWithActions(drawCount = 3)

    /** What has a fixed place in the order of the table, one after the other. */
    private fun elements(): List<SemanticsNode> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.TraversalIndex)).fetchSemanticsNodes()
            .sortedBy { it.config[SemanticsProperties.TraversalIndex] }

    @Test
    fun `every pile is one element, in the order of the table`() {
        val board = after(60).board
        start(saved = after(60).encode())
        val piles = elements().take(Pile.all.size)
        assertEquals(Pile.all.map(board::describe), piles.map { it.config[SemanticsProperties.ContentDescription].single() })
        for ((pile, node) in Pile.all.zip(piles)) {
            assertEquals(board.tap(pile)?.let(board::nameOf), node.config.getOrNull(SemanticsActions.OnClick)?.label, "$pile")
            val expected = if (pile == Pile.Stock) emptyList() else board.movesFrom(pile).map(board::nameOf)
            assertEquals(expected, node.namedActions.map { it.label }, "$pile")
        }
    }

    @Test
    fun `after the piles follow the note and the button, all in one group`() {
        val round = beforeTheRest()
        start(saved = round.encode())
        compose.onNodeWithText("Tipp").performClick()
        val tip = round.board.spokenTip(round.board.hint()!!)
        waitFor(tip)
        val elements = elements()
        assertEquals(Pile.all.size + 2, elements.size)
        val (note, button) = elements.drop(Pile.all.size)
        assertEquals(tip, note.config[SemanticsProperties.ContentDescription].single())
        assertEquals("Rest ablegen", button.config[SemanticsProperties.Text].single().text)
        val table = elements.map { assertNotNull(it.parent) }.distinctBy { it.id }.single()
        assertEquals(true, table.config.getOrNull(SemanticsProperties.IsTraversalGroup))
    }

    @Test
    fun `a new game is stored with its first move`() {
        start(seed = seedFor(1, 1))
        compose.onNodeWithText("Abgelegt: 0 von 52").assertExists()
        compose.onNodeWithText("Züge: 0").assertExists()
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        assertEquals(emptyList(), saves)
        act(Board.deal(1, 1), Move.DRAW)
        assertEquals(listOf("1|1|1|s"), saves)
        compose.onNodeWithText("Züge: 1").assertExists()
        compose.onNodeWithContentDescription("Aufgedeckt: Pik 8.").assertExists()
        compose.onNodeWithText("Zug zurück").assertIsEnabled().performClick()
        compose.onNodeWithText("Züge: 0").assertExists()
        assertEquals("1|1|1|", saves.last())
        compose.onNodeWithContentDescription("Zurückgenommen: 1 Karte aufdecken.").assertExists()
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
    }

    @Test
    fun `a game goes on where it was left, back to its first move`() {
        val round = after(25)
        start(saved = round.encode())
        compose.onNodeWithText("Züge: 25").assertExists()
        for (pile in Pile.all) node(round.board, pile)
        assertEquals(emptyList(), saves)
        repeat(25) { compose.onNodeWithText("Zug zurück").performClick() }
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        for (pile in Pile.all) node(after(0).board, pile)
        assertEquals((24 downTo 0).map { after(it).encode() }, saves)
    }

    @Test
    fun `a text that is no game gives a new one`() {
        val board = Board.deal(DealBank.pick(7, 3), 3)
        // A game of the other variant is none here, either.
        start(drawCount = 3, saved = after(40).encode(), seed = 7)
        for (pile in Pile.all) node(board, pile)
        assertEquals(emptyList(), saves)
    }

    @Test
    fun `a stored game that is over ends at once`() {
        compose.mainClock.autoAdvance = false
        val end = after(Int.MAX_VALUE)
        assertTrue(end.board.isWon)
        start(saved = end.encode())
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf("Mit ${end.moves} Zügen"), outcomes.map { it.detail })
        assertEquals(emptyList(), saves)
    }

    @Test
    fun `a tip says what to do, until the next move`() {
        val board = Board.deal(1, 1)
        val tip = board.hint()!!
        start(saved = "1|1|1|")
        compose.onNodeWithText("Tipp").performClick()
        waitFor("Tipp: Karo Ass aus Spalte 6 ablegen.")
        assertTrue(noteShows())
        assertEquals(emptyList(), saves)
        act(board, tip)
        compose.onNodeWithContentDescription("Karo Ass abgelegt. Aufgedeckt: Pik 9.").assertExists()
        assertEquals(false, noteShows())
    }

    @Test
    fun `the rest goes away by itself, and the game ends once`() {
        val round = beforeTheRest()
        val rest = round.board.finishingMoves()!!
        start(saved = round.undo()!!.encode(), still = false)
        compose.onNodeWithText("Rest ablegen").assertDoesNotExist()
        val before = round.undo()!!.board
        act(before, round.lastMove!!)
        compose.onNodeWithText("Rest ablegen").assertIsEnabled()
        compose.onNodeWithContentDescription(before.report(round.lastMove!!) + " Jetzt geht auch „Rest ablegen“.").assertExists()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Rest ablegen").performClick()
        compose.mainClock.advanceTimeBy(300)
        // On the way: every card is stored, and nothing gets in between.
        assertTrue(saves.size in 3..6, "${saves.size}")
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        // Turning the phone does not stop it.
        size = DpSize(700.dp, 380.dp)
        compose.mainClock.advanceTimeBy(rest.size * 90L)
        assertEquals(1 + rest.size, saves.size)
        assertEquals(rest.fold(round) { r, move -> r.play(move)!! }.encode(), saves.last())
        assertEquals(emptyList(), outcomes)
        compose.mainClock.advanceTimeBy(1_200)
        assertEquals(listOf("Mit ${round.moves + rest.size} Zügen"), outcomes.map { it.detail })
        compose.mainClock.advanceTimeBy(5_000)
        assertEquals(1, outcomes.size)
    }

    @Test
    fun `with less motion the rest is away at once`() {
        start(saved = beforeTheRest().encode())
        compose.onNodeWithText("Rest ablegen").performClick()
        compose.onNodeWithText("Abgelegt: 52 von 52").assertExists()
        assertEquals(emptyList(), outcomes)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1, outcomes.size)
    }

    /** Whoever plays by the tips taps „Tipp“ again and again: nothing else may turn up in that place. */
    @Test
    fun `the button for the rest turns up on the table and leaves all others where they are`() {
        val round = beforeTheRest()
        start(saved = round.undo()!!.encode())
        fun bounds(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().run { Rect(positionInRoot, size.toSize()) }
        for (screen in listOf(DpSize(400.dp, 760.dp), DpSize(320.dp, 416.dp), DpSize(640.dp, 256.dp))) {
            for (scale in listOf(1f, 2f)) {
                size = screen
                fontScale = scale
                compose.waitForIdle()
                val others = listOf("Tipp", "Zug zurück", "Abgelegt: ${round.undo()!!.board.cardsAway} von 52").map(::bounds)
                act(round.undo()!!.board, round.lastMove!!)
                assertEquals(others, listOf("Tipp", "Zug zurück", "Abgelegt: ${round.board.cardsAway} von 52").map(::bounds), "$screen, $scale")
                val table = node(round.board, Pile.Stock).parent!!.run { Rect(positionInRoot, size.toSize()) }
                val rest = bounds("Rest ablegen")
                assertEquals(rest, table.intersect(rest), "$screen, $scale")
                assertTrue(rest.height >= 48 * compose.density.density, "$screen, $scale")
                compose.onNodeWithText("Zug zurück").performClick()
                compose.waitForIdle()
            }
        }
    }

    /** On a small phone, upright and turned. */
    @Test
    fun `the status stays on one line, whatever the font size`() {
        val round = after(100)
        start(saved = round.encode())
        for (turned in listOf(DpSize(320.dp, 416.dp), DpSize(411.dp, 216.dp))) {
            for (scale in listOf(1.3f, 2f)) {
                size = turned
                fontScale = scale
                compose.waitForIdle()
                val (away, moves) = listOf("Abgelegt: ${round.board.cardsAway} von 52", "Züge: 100").map { text ->
                    compose.onNodeWithText(text).fetchSemanticsNode().run { Rect(positionInRoot, size.toSize()) }
                }
                assertEquals(away.top..away.bottom, moves.top..moves.bottom, "$turned, font size $scale")
                assertTrue(moves.left - away.right > 8 * compose.density.density, "$turned, font size $scale: $away $moves")
            }
        }
    }

    @Test
    fun `turning the phone keeps the game`() {
        val round = after(50)
        val tip = round.board.spokenTip(round.board.hint()!!)
        start(saved = round.encode())
        compose.onNodeWithText("Tipp").performClick()
        waitFor(tip)
        size = DpSize(700.dp, 380.dp)
        compose.onNodeWithContentDescription(tip).assertIsDisplayed()
        for (pile in Pile.all) compose.onNodeWithContentDescription(round.board.describe(pile)).assertIsDisplayed()
        compose.onNodeWithText("Zug zurück").performClick()
        assertEquals(listOf(round.undo()!!.encode()), saves)
        assertEquals(emptyList(), outcomes)
    }
}
