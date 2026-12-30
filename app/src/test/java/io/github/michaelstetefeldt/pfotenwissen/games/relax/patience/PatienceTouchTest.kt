package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** What a finger does: tapping, dragging, and what it does not mean. */
internal class PatienceTouchTest : PatienceOnScreen() {

    /** By following the tips, tapping and dragging in turn. */
    @Test
    fun `a whole game with the finger on a small phone`() {
        size = DpSize(320.dp, 416.dp)
        val drawCount = 3
        var round = after(0, drawCount)
        start(drawCount, saved = round.encode())
        val (layout, table) = onTable(round.board)
        var taps = 0
        var drags = 0
        while (!round.board.isWon) {
            val board = round.board
            val move = board.hint()!!
            val card = board.cardsOf(move).firstOrNull()
            val places = layout.places(board)
            val at = places.firstOrNull { it.card == card }?.topLeft ?: layout.slot(Pile.Stock).topLeft
            // On the upper edge, which always shows.
            val from = table + at + Offset(layout.card.width * 0.3f, 3 * layout.dp)
            if (card == null || (round.moves % 2 == 0 && board.tap(move.from, card) == move)) {
                compose.onRoot().performTouchInput { click(from) }
                taps++
            } else {
                // Onto the topmost card there.
                drag(from, from + (places.lastOrNull { it.pile == move.to }?.topLeft ?: layout.slot(move.to).topLeft) - at)
                drags++
            }
            // Or the next tap in the same place would count as the second half of a double tap.
            compose.mainClock.advanceTimeBy(400)
            compose.waitForIdle()
            round = round.play(move)!!
            assertEquals(round.encode(), saves.lastOrNull(), "$move in\n${Pile.all.joinToString("\n", transform = board::describe)}")
        }
        assertTrue(taps > 30 && drags > 30, "$taps taps, $drags drags")
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1, outcomes.size)
    }

    @Test
    fun `a tap moves a card or says why not`() {
        val board = Board.deal(1, 1)
        start(saved = "1|1|1|")
        val nowhere = openCard(board, column(4))
        compose.onRoot().performTouchInput { click(nowhere) }
        compose.onNodeWithContentDescription("Für Herz 4 ist gerade kein Platz.").assertIsDisplayed()
        assertTrue(noteShows())
        assertEquals(emptyList(), saves)
        // Beside the cards nothing happens, but the note goes.
        val beside = node(board, column(4)).boundsInRoot.run { Offset(center.x, bottom - 5) }
        compose.onRoot().performTouchInput { click(beside) }
        assertEquals(false, noteShows())
        assertEquals(emptyList(), saves)
        val ace = openCard(board, column(6))
        compose.onRoot().performTouchInput { click(ace) }
        assertEquals("1|1|1|6d", saves.single())
    }

    @Test
    fun `a swipe across the buttons does nothing, but a trembling tap still counts`() {
        val round = beforeTheRest()
        start(saved = round.encode())
        val (rest, tip, undo) = listOf("Rest ablegen", "Tipp", "Zug zurück").map { compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }
        val mat = Offset(node(round.board, column(1)).boundsInRoot.left, rest.center.y)
        drag(mat, rest.center)
        drag(mat, mat + Offset(rest.right, 0f))
        drag(rest.center, node(round.board, hearts).boundsInRoot.center)
        drag(tip.center, undo.center)
        drag(undo.center, rest.center)
        assertEquals(emptyList(), saves)
        // A tip would take a moment to turn up.
        Thread.sleep(200)
        compose.waitForIdle()
        assertEquals(false, noteShows())
        val pile = Pile.columns.first { round.board.loose(it).lastOrNull()?.let { card -> round.board.tap(it, card) } != null }
        compose.onRoot().performTouchInput {
            down(openCard(round.board, pile))
            repeat(4) { moveBy(Offset(2.dp.toPx(), 0f)) }
            up()
        }
        compose.waitForIdle()
        assertEquals(1, saves.size)
    }

    @Test
    fun `a tap on a card without a place moves none of its neighbours`() {
        // Such boards come up all the time: a card in the middle of a column fits nowhere, but the one on top of it does.
        fun Board.stuckBelowLoose(): Pair<Card, Card>? = Pile.columns.firstNotNullOfOrNull { pile ->
            loose(pile).zipWithNext().firstOrNull { (below, above) -> tap(pile, below) == null && tap(pile, above) != null }
        }
        val round = generateSequence(0) { it + 1 }.map { after(it) }.first { it.board.stuckBelowLoose() != null }
        val (stuck, loose) = round.board.stuckBelowLoose()!!
        start(saved = round.encode())
        val (layout, table) = onTable(round.board)
        val edge = table + layout.places(round.board).single { it.card == loose }.topLeft + Offset(layout.card.width / 2, 0f)
        compose.onRoot().performTouchInput { click(edge - Offset(0f, 3 * layout.dp)) }
        compose.onNodeWithContentDescription("Für ${stuck.label} ist gerade kein Platz.").assertIsDisplayed()
        assertEquals(emptyList(), saves)
    }

    @Test
    fun `a tap on the place where a card has just gone does not take it back`() {
        // A card that lies on another open one: that one would take it again.
        fun PatienceRound.wouldComeBack(): Move? = Pile.columns.firstNotNullOfOrNull { pile ->
            val top = board.loose(pile).lastOrNull() ?: return@firstNotNullOfOrNull null
            board.tap(pile, top)?.takeIf { it.to is Pile.Foundation && board.loose(pile).size > 1 }
        }
        val round = generateSequence(0) { it + 1 }.map { after(it) }.first { it.wouldComeBack() != null }
        val move = round.wouldComeBack()!!
        val next = round.play(move)!!
        start(saved = round.encode())
        val (layout, table) = onTable(round.board)
        val card = openCard(round.board, move.from as Pile.Column)
        compose.onRoot().performTouchInput { click(card) }
        compose.mainClock.advanceTimeBy(400)
        compose.onRoot().performTouchInput { click(table + layout.slot(move.to).center) }
        compose.onNodeWithContentDescription(HOW_TO_TAKE_BACK).assertIsDisplayed()
        assertEquals(listOf(next.encode()), saves)
        // Dragging says clearly what is meant.
        drag(table + layout.slot(move.to).center, openCard(next.board, move.from))
        assertEquals(next.play(Move(move.to, move.from))!!.encode(), saves.last())
    }

    @Test
    fun `a move taken back with another finger while a card hangs on the first one`() {
        val round = after(40)
        val move = Pile.columns.flatMap { round.board.movesFrom(it) }.first()
        start(saved = round.encode())
        val (layout, table) = onTable(round.board)
        val from = table + layout.places(round.board).single { it.card == round.board.cardsOf(move).first() }.topLeft + Offset(20f, 8f)
        compose.onRoot().performTouchInput {
            down(from)
            repeat(5) { moveBy(Offset(0f, 30f)) }
        }
        repeat(3) { compose.onNodeWithText("Zug zurück").performSemanticsAction(SemanticsActions.OnClick) }
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        val before = round.undo()!!.undo()!!.undo()!!
        for (pile in Pile.all) node(before.board, pile)
        assertEquals(before.encode(), saves.last())
    }

    @Test
    fun `a double tap moves only one card, but takes two from the stock`() {
        start(saved = "1|1|1|")
        val ace = openCard(Board.deal(1, 1), column(6))
        // Below it lies Pik 9, which fits on Herz 10.
        compose.onRoot().performTouchInput { doubleClick(ace) }
        compose.waitForIdle()
        assertEquals(listOf("1|1|1|6d"), saves)
        compose.mainClock.advanceTimeBy(400)
        compose.onRoot().performTouchInput { click(ace) }
        compose.waitForIdle()
        assertEquals("1|1|1|6d61", saves.last())
        val stock = compose.onNodeWithContentDescription("Stapel: 24 Karten").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { doubleClick(stock) }
        compose.waitForIdle()
        assertEquals("1|1|1|6d61ss", saves.last())
    }

    private fun dragCards(still: Boolean) {
        val round = after(0).play(Move(column(6), diamonds))!!
        val board = round.board
        start(saved = round.encode(), still = still)
        val card = node(board, Pile.Stock).size
        // Pik 9 does not fit on Pik Bube.
        drag(openCard(board, column(6)), openCard(board, column(3)))
        assertEquals(emptyList(), saves)
        // Too far from anything.
        drag(openCard(board, column(6)), node(board, column(6)).boundsInRoot.bottomCenter)
        assertEquals(emptyList(), saves)
        // The system takes the finger away.
        compose.onRoot().performTouchInput {
            down(openCard(board, column(6)))
            moveTo(openCard(board, column(1)))
            cancel()
        }
        compose.waitForIdle()
        assertEquals(emptyList(), saves)
        // On Herz 10 it does, even if it is let go a little beside and much lower.
        drag(openCard(board, column(6)), openCard(board, column(1)) + Offset(card.width * 0.3f, card.height * 2f))
        assertEquals(listOf(round.play(Move(column(6), column(1)))!!.encode()), saves)
    }

    @Test
    fun `dragging a card`() = dragCards(still = true)

    @Test
    fun `dragging a card, with motion`() = dragCards(still = false)

    /** One glide may begin just when another one ends: it must not get stuck halfway, and all later ones with it. */
    @Test
    fun `a card let go while another one arrives glides home`() {
        compose.mainClock.autoAdvance = false
        val board = Board.deal(1, 1)
        start(saved = "1|1|1|", still = false)
        val ace = openCard(board, column(6))
        val home = openCard(board, column(4))
        // Over the mat, too far from any place that would take the card.
        val nowhere = home + Offset(0f, node(board, Pile.Stock).size.height * 2f)
        fun shows(): List<Color> {
            val pile = compose.onNodeWithContentDescription(board.describe(column(4)))
            val corner = pile.fetchSemanticsNode().positionInRoot
            val picture = pile.captureToImage().toPixelMap()
            return listOf(home - corner, nowhere - corner).map { picture[it.x.toInt(), it.y.toInt()] }
        }
        fun frames(count: Int) = repeat(count) {
            // As on a phone, every touch is noticed before the next picture.
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
        }
        val before = shows()
        assertNotEquals(before.first(), before.last())
        val glide = (CardMotion.GLIDE_MS / 16).toInt()
        // The ace arrives a few frames later than that.
        for (count in glide..glide + 6) {
            compose.onRoot().performTouchInput { click(ace) }
            compose.onRoot().performTouchInput {
                down(home)
                moveTo(nowhere)
            }
            frames(count)
            compose.onRoot().performTouchInput { up() }
            frames(glide + 6)
            assertEquals("1|1|1|6d", saves.last())
            assertEquals(before, shows(), "let go after $count frames")
            compose.onNodeWithText("Zug zurück").performClick()
            frames(glide + 6)
        }
    }
}
