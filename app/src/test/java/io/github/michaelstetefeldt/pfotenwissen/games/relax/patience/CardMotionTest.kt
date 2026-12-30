package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What shows of the cards while they glide, turn over, or hang on a finger. */
class CardMotionTest {

    private val table = TableLayout(width = 800f, height = 1300f, dp = 2f, drawCount = 3)

    private fun motion(board: Board, still: Boolean = false) = CardMotion(table, table.places(board), still)

    /** Lets the display run for [ms]. */
    private fun CardMotion.run(ms: Long) {
        val frames = BroadcastFrameClock()
        val job = CoroutineScope(Dispatchers.Unconfined + frames).launch { run() }
        for (time in 0..ms step 10) frames.sendFrame(time * 1_000_000)
        job.cancel()
    }

    private fun CardMotion.shown(card: String): CardMotion.Shown = (lying() + above()).single { it.card == card(card) }

    private val board = boardOf(
        "Kreuz 4 | Herz Dame, Pik Bube, Herz 10",
        "Pik König",
        waste = "Karo 2, Karo 3, Karo 4",
        stock = "Kreuz 6, Kreuz 7, Kreuz 8, Kreuz 9",
        drawCount = 3,
    )
    private val moved = board.play(Move(column(1), column(2)))!!

    @Test
    fun `cards glide to their new place and turn over on the way`() {
        val motion = motion(board)
        assertFalse(motion.moving)
        val from = motion.shown("Herz Dame").at
        val to = table.places(moved).single { it.card == card("Herz Dame") }.topLeft
        motion.show(table.places(moved))
        assertTrue(motion.moving)
        assertEquals(from, motion.shown("Herz Dame").at)
        assertEquals(0f, motion.shown("Kreuz 4").turn)
        motion.run(100)
        assertTrue(motion.shown("Herz Dame").at.x > from.x && motion.shown("Herz Dame").at.x < to.x)
        assertTrue(motion.shown("Kreuz 4").turn > 0f && motion.shown("Kreuz 4").turn < 1f)
        motion.run(CardMotion.GLIDE_MS)
        assertFalse(motion.moving)
        assertEquals(to, motion.shown("Herz Dame").at)
        assertEquals(1f, motion.shown("Kreuz 4").turn)
        assertEquals(emptyList(), motion.above())
    }

    @Test
    fun `without motion everything is there at once`() {
        val motion = motion(board, still = true)
        motion.show(table.places(moved))
        assertFalse(motion.moving)
        val places = table.places(moved).associate { it.card to it.topLeft }
        for (shown in motion.lying()) assertEquals(places[shown.card], shown.at, shown.card.label)
        assertEquals(1f, motion.shown("Kreuz 4").turn)
        assertEquals(emptyList(), motion.above())
    }

    /** Otherwise the pictures of covered cards would flash up whenever they move. */
    @Test
    fun `covered cards stay covered while they move together`() {
        val motion = motion(board)
        fun check(top: String, vararg covered: String) {
            for (card in covered) assertNotNull(motion.shown(card).free, card)
            assertNull(motion.shown(top).free, top)
        }
        check("Herz 10", "Herz Dame", "Pik Bube")
        // On a finger. The hidden card below comes to light, and the king waits.
        motion.lift(cards("Herz Dame, Pik Bube, Herz 10"))
        motion.drag(Offset(90f, 200f))
        check("Herz 10", "Herz Dame", "Pik Bube")
        check("Kreuz 4")
        assertEquals(cards("Herz Dame, Pik Bube, Herz 10"), motion.above().map { it.card })
        // On the way to the other column. Only once they arrive, the king is covered, too.
        motion.letGo()
        motion.show(table.places(moved))
        motion.run(100)
        check("Herz 10", "Herz Dame", "Pik Bube")
        check("Pik König")
        motion.run(CardMotion.GLIDE_MS)
        check("Herz 10", "Pik König", "Herz Dame", "Pik Bube")
        // A column moves together to make room.
        motion.show(table.places(moved, reserved = 870f))
        motion.run(100)
        check("Herz 10", "Pik König", "Herz Dame", "Pik Bube")
        assertTrue(motion.shown("Herz Dame").free!!.y < table.card.width * 0.7f)
    }

    @Test
    fun `the fan of the waste moves together under the next cards`() {
        val motion = motion(board)
        val step = motion.shown("Karo 3").at.x - motion.shown("Karo 2").at.x
        assertEquals(Offset(step, 0f), motion.shown("Karo 2").free)
        motion.show(table.places(board.play(Move.DRAW)!!))
        motion.run(100)
        for (card in listOf("Karo 2", "Karo 3")) assertTrue(motion.shown(card).free!!.x > 0f && motion.shown(card).free!!.x < step, card)
        motion.run(CardMotion.GLIDE_MS)
        // They lie below the three new cards now, where nobody can see them.
        assertEquals(cards("Kreuz 6, Kreuz 7, Kreuz 8"), motion.lying().map { it.card }.filter { it.suit == Suit.CLUBS && it.rank in 6..8 })
        assertTrue(motion.lying().none { it.card in cards("Karo 2, Karo 3, Karo 4") })
    }

    /** The stock comes back with its first card on top, which lay lowest on the waste. */
    @Test
    fun `a stack that turns over shows the card that was on top until it is half round`() {
        val all = generateSequence(board) { it.play(Move.DRAW) }.first { it.stockSize == 0 }
        val motion = motion(all)
        motion.show(table.places(all.play(Move.DRAW)!!))
        motion.run(20)
        assertEquals(card("Kreuz 9"), motion.above().last().card)
        assertNull(motion.above().last().free)
        assertTrue(motion.above().last().turn > 0.5f)
        motion.run(CardMotion.GLIDE_MS - 40)
        assertEquals(card("Karo 2"), motion.above().last().card)
        assertTrue(motion.above().last().turn < 0.5f)
        motion.run(CardMotion.GLIDE_MS)
        assertEquals(cards("Karo 2"), motion.lying().filter { it.turn == 0f && it.at == table.slot(Pile.Stock).topLeft }.map { it.card })
    }

    /** A note that goes away lets a long column spread again, while a card of it already hangs on the finger. */
    @Test
    fun `lifted cards follow only the finger`() {
        val motion = CardMotion(table, table.places(board, reserved = 870f), still = false)
        val before = motion.shown("Pik Bube").at
        motion.lift(cards("Pik Bube, Herz 10"))
        motion.drag(Offset(5f, 30f))
        motion.show(table.places(board))
        assertTrue(table.places(board).single { it.card == card("Pik Bube") }.topLeft.y > before.y)
        assertEquals(before + Offset(5f, 30f), motion.shown("Pik Bube").at)
        assertEquals(motion.shown("Pik Bube").at, motion.position(card("Pik Bube")))
        motion.run(CardMotion.GLIDE_MS + 20)
        assertEquals(before + Offset(5f, 30f), motion.shown("Pik Bube").at)
    }

    @Test
    fun `a card let go over nothing glides back`() {
        val motion = motion(board)
        val home = motion.shown("Karo 4").at
        motion.lift(cards("Karo 4"))
        motion.drag(Offset(30f, 500f))
        assertEquals(home + Offset(30f, 500f), motion.shown("Karo 4").at)
        motion.letGo()
        assertEquals(home + Offset(30f, 500f), motion.shown("Karo 4").at)
        assertEquals(emptyList(), motion.lifted)
        motion.run(CardMotion.GLIDE_MS + 20)
        assertEquals(home, motion.shown("Karo 4").at)
    }
}
