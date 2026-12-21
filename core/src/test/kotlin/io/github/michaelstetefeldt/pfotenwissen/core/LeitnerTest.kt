package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.learn.Leitner
import io.github.michaelstetefeldt.pfotenwissen.core.learn.ReviewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LeitnerTest {
    private val today = 20_000L

    @Test
    fun `new question answered correctly goes to compartment 2`() {
        val s = Leitner.next(null, correct = true, today = today)
        assertEquals(2, s.box)
        assertEquals(today + 2, s.dueDay)
        assertEquals(1, s.seen)
        assertEquals(1, s.correct)
        assertEquals(0, s.wrong)
    }

    @Test
    fun `wrong answer goes back to compartment 1 and is due today`() {
        val before = ReviewState(box = 4, dueDay = today, seen = 5, correct = 4, wrong = 1)
        val s = Leitner.next(before, correct = false, today = today)
        assertEquals(1, s.box)
        assertEquals(today, s.dueDay)
        assertEquals(2, s.wrong)
        assertTrue(Leitner.isDue(s, today))
    }

    @Test
    fun `compartment never exceeds the maximum`() {
        var s: ReviewState? = null
        var day = today
        repeat(10) {
            s = Leitner.next(s, correct = true, today = day)
            day = s!!.dueDay // answer each time it is due again
        }
        val last = s!!
        assertEquals(Leitner.MAX_BOX, last.box)
        assertEquals(10, last.correct)
    }

    @Test
    fun `correct answer before the due day counts but does not move the card`() {
        val first = Leitner.next(null, correct = true, today = today) // compartment 2, due in 2 days
        val again = Leitner.next(first, correct = true, today = today) // same sitting
        assertEquals(first.box, again.box)
        assertEquals(first.dueDay, again.dueDay)
        assertEquals(2, again.seen)
        assertEquals(2, again.correct)

        // Many extra rounds on the same day never reach "sicher".
        var s = again
        repeat(10) { s = Leitner.next(s, correct = true, today = today) }
        assertTrue(s.box < Leitner.SAFE_BOX)

        // On the due day the card moves on as usual.
        val due = Leitner.next(s, correct = true, today = first.dueDay)
        assertEquals(3, due.box)
        assertEquals(first.dueDay + Leitner.intervalFor(3), due.dueDay)
    }

    @Test
    fun `wrong answer before the due day still sends the card back`() {
        val first = Leitner.next(null, correct = true, today = today)
        val wrong = Leitner.next(first, correct = false, today = today)
        assertEquals(1, wrong.box)
        assertTrue(Leitner.isDue(wrong, today))
        // Compartment 1 is due today, so the next correct answer moves it up right away.
        assertEquals(2, Leitner.next(wrong, correct = true, today = today).box)
    }

    @Test
    fun `intervals grow with the compartment`() {
        val intervals = (1..Leitner.MAX_BOX).map { Leitner.intervalFor(it) }
        assertEquals(intervals.sorted(), intervals)
        assertTrue(intervals.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun `unanswered question is never due`() {
        assertFalse(Leitner.isDue(null, today))
    }
}
