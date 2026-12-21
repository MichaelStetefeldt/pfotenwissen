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
        repeat(10) { s = Leitner.next(s, correct = true, today = today) }
        val last = s!!
        assertEquals(Leitner.MAX_BOX, last.box)
        assertEquals(today + Leitner.intervalFor(Leitner.MAX_BOX), last.dueDay)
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
