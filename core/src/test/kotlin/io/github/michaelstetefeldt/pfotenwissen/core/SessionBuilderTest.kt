package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.learn.AnswerCheck
import io.github.michaelstetefeldt.pfotenwissen.core.learn.AnswerOrder
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Candidate
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.ReviewState
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionBuilder
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionBuilderTest {
    private val today = 20_000L

    private fun fresh(id: String, difficulty: Int = 1) = Candidate(id, difficulty, null)
    private fun reviewed(id: String, box: Int, dueDay: Long, wrong: Int = 0) =
        Candidate(id, 1, ReviewState(box, dueDay, seen = 1, correct = 1, wrong = wrong))

    @Test
    fun `learn round has requested size and no duplicates`() {
        val candidates = (1..30).map { fresh("q$it") }
        val ids = SessionBuilder.build(candidates, SessionMode.LEARN, 10, today, Random(1))
        assertEquals(10, ids.size)
        assertEquals(10, ids.toSet().size)
    }

    @Test
    fun `learn round mixes in due repetitions`() {
        val candidates = (1..20).map { fresh("new$it") } + (1..5).map { reviewed("due$it", 1, today - 1) }
        val ids = SessionBuilder.build(candidates, SessionMode.LEARN, 10, today, Random(2))
        val dueCount = ids.count { it.startsWith("due") }
        assertEquals(3, dueCount) // 30 % of 10
    }

    @Test
    fun `learn round prefers new questions over not yet due ones`() {
        val candidates = (1..3).map { fresh("new$it") } + (1..10).map { reviewed("later$it", 3, today + 5) }
        val ids = SessionBuilder.build(candidates, SessionMode.LEARN, 5, today, Random(3))
        assertTrue(ids.containsAll(listOf("new1", "new2", "new3")))
        assertEquals(5, ids.size)
    }

    @Test
    fun `learn round prefers easier new questions`() {
        val candidates = (1..10).map { fresh("hard$it", 3) } + (1..10).map { fresh("easy$it", 1) }
        val ids = SessionBuilder.build(candidates, SessionMode.LEARN, 5, today, Random(4))
        assertTrue(ids.all { it.startsWith("easy") })
    }

    @Test
    fun `review round contains only due questions, lowest compartment first`() {
        val candidates = listOf(
            reviewed("box3", 3, today - 2),
            reviewed("box1", 1, today),
            reviewed("notDue", 1, today + 1),
            fresh("new"),
        )
        val ids = SessionBuilder.build(candidates, SessionMode.REVIEW, 10, today, Random(5))
        assertEquals(listOf("box1", "box3"), ids)
    }

    @Test
    fun `weakest returns answered questions only`() {
        val candidates = listOf(reviewed("a", 4, today + 3), reviewed("b", 1, today + 1, wrong = 3), fresh("c"))
        assertEquals(listOf("b", "a"), SessionBuilder.weakest(candidates, 5, Random(6)))
    }

    @Test
    fun `empty input gives empty round`() {
        assertTrue(SessionBuilder.build(emptyList(), SessionMode.LEARN, 5, today, Random(7)).isEmpty())
    }

    @Test
    fun `focus combines tags and categories with or and restricts difficulty`() {
        val focus = Focus(tags = setOf("rueckruf"), categories = setOf("welpen"), difficulties = setOf(1))
        assertTrue(focus.matches(listOf("rueckruf"), "signale", 1))
        assertTrue(focus.matches(listOf("leine"), "welpen", 1))
        assertFalse(focus.matches(listOf("leine"), "signale", 1))
        assertFalse(focus.matches(listOf("rueckruf"), "signale", 3))
        assertTrue(Focus().matches(listOf("x"), "y", 2))
        assertTrue(Focus(difficulties = setOf(2)).matches(listOf("x"), "y", 2))
    }

    @Test
    fun `answer order maps between display and original indices`() {
        val order = AnswerOrder.shuffled(4, Random(8))
        assertEquals(setOf(0, 1, 2, 3), order.order.toSet())
        for (d in 0 until 4) assertEquals(d, order.toDisplay(order.toOriginal(d)))
    }

    @Test
    fun `multiple choice is all or nothing`() {
        assertTrue(AnswerCheck.isCorrect(setOf(1, 3), setOf(3, 1)))
        assertFalse(AnswerCheck.isCorrect(setOf(1), setOf(1, 3)))
        assertFalse(AnswerCheck.isCorrect(setOf(1, 2, 3), setOf(1, 3)))
        assertFalse(AnswerCheck.isCorrect(emptySet(), setOf(0)))
    }
}
