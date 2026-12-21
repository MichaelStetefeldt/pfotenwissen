package io.github.michaelstetefeldt.pfotenwissen.games

import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeSet
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.PairItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.ScenarioItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.SequenceItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.games.baskets.BasketsState
import io.github.michaelstetefeldt.pfotenwissen.games.blitz.BlitzState
import io.github.michaelstetefeldt.pfotenwissen.games.blocks.BlocksState
import io.github.michaelstetefeldt.pfotenwissen.games.conveyor.ConveyorState
import io.github.michaelstetefeldt.pfotenwissen.games.memory.MemoryBoard
import io.github.michaelstetefeldt.pfotenwissen.games.scenario.ScenarioSession
import io.github.michaelstetefeldt.pfotenwissen.games.sequence.SequenceRound
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.Ball
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.BallKind
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.SnookerState
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.SnookerTable
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.Vec
import kotlin.random.Random
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameLogicTest {

    private fun set(n: Int = 10, categories: Int = 2) = CategorizeSet(
        id = "t-ka-001",
        category = "lernen",
        title = "Test",
        categories = List(categories) { "K$it" },
        items = List(n) { CategorizeEntry("Eintrag $it", it % categories, "weil $it") },
        explanation = "Merksatz",
    )

    @Test
    fun memoryMatchMismatchAndScore() {
        val pairs = List(6) { PairItem("p$it", "lernen", "Begriff $it", "Bedeutung Nummer $it") }
        val board = MemoryBoard(pairs, Random(1))
        assertEquals(12, board.cards.size)

        fun indexOf(pair: Int, term: Boolean) = board.cards.indexOfFirst { it.pairIndex == pair && it.isTerm == term }

        // Mismatch: term 0 with meaning 1.
        assertEquals(MemoryBoard.TapResult.OPENED, board.tap(indexOf(0, true)))
        assertEquals(MemoryBoard.TapResult.MISMATCH, board.tap(indexOf(1, false)))
        assertTrue(board.showingMismatch)
        // Tapping one of the shown cards again keeps it open as the start of the next move.
        assertEquals(MemoryBoard.TapResult.OPENED, board.tap(indexOf(1, false)))
        assertEquals(listOf(indexOf(1, false)), board.open)
        assertEquals(MemoryBoard.TapResult.IGNORED, board.tap(indexOf(1, false)), "an open card cannot be paired with itself")
        assertEquals(MemoryBoard.TapResult.MISMATCH, board.tap(indexOf(0, true)))
        // The next tap closes the mismatch and opens the new card.
        assertEquals(MemoryBoard.TapResult.OPENED, board.tap(indexOf(2, true)))
        assertEquals(listOf(indexOf(2, true)), board.open)

        assertEquals(MemoryBoard.TapResult.MATCH, board.tap(indexOf(2, false)))
        assertEquals(MemoryBoard.TapResult.IGNORED, board.tap(indexOf(2, false)), "matched cards ignore taps")

        for (p in listOf(0, 1, 3, 4, 5)) {
            board.tap(indexOf(p, true))
            assertEquals(MemoryBoard.TapResult.MATCH, board.tap(indexOf(p, false)))
        }
        assertTrue(board.finished)
        assertEquals(8, board.moves)
        assertEquals(88, board.score(), "each extra move costs 6 points")
        assertEquals(100, board.outcome(1000).maxScore)
    }

    @Test
    fun memoryScoreHasFloor() {
        val board = MemoryBoard(List(6) { PairItem("p$it", "c", "T$it", "Definition $it") }, Random(2))
        val a = board.cards.indexOfFirst { it.pairIndex == 0 && it.isTerm }
        val b = board.cards.indexOfFirst { it.pairIndex == 1 && !it.isTerm }
        repeat(40) {
            board.tap(a)
            board.tap(b)
        }
        assertEquals(MemoryBoard.MIN_SCORE, board.score())
    }

    @Test
    fun sequenceCountsFirstTryStepsAndAutoPlacesLast() {
        val item = SequenceItem("s1", "lernen", "Ablauf", steps = listOf("A", "B", "C", "D"))
        val round = SequenceRound(item, Random(3))
        assertNotEquals(listOf(0, 1, 2, 3), round.offered, "never offered in the solved order")

        assertFalse(round.tap(2))
        assertEquals(1, round.mistakes)
        assertTrue(round.tap(0)) // not first try
        assertTrue(round.tap(1))
        assertTrue(round.tap(2))
        assertTrue(round.done, "last step is placed automatically")
        assertEquals(listOf(0, 1, 2, 3), round.placed.toList())
        assertEquals(2, round.firstTryCorrect)
        assertEquals(3, round.maxScore)
    }

    @Test
    fun blitzEndsByTimeOrDeck() {
        val deck = List(3) { TrueFalseItem("tf$it", "c", "Aussage $it", isTrue = it % 2 == 0, explanation = "Erklärung") }
        val state = BlitzState(deck, durationMs = 1000)
        assertTrue(state.answer(true)!!.correct)
        assertNull(state.answer(true), "a double tap must not answer the next statement unseen")
        state.tick(BlitzState.READ_DELAY_MS)
        assertFalse(state.answer(true)!!.correct)
        state.tick(1000 - BlitzState.READ_DELAY_MS - 1)
        assertFalse(state.finished)
        state.tick(5)
        assertTrue(state.finished)
        assertNull(state.answer(true), "no answers after time is up")
        val outcome = state.outcome(1000)
        assertEquals(1, outcome.score)
        assertEquals(3, outcome.maxScore)
        assertTrue(outcome.headline.contains("nicht mehr geschafft"))
    }

    @Test
    fun sortDeckOutcomeExplainsMistakes() {
        val deck = SortDeck(set(4), Random(4), limit = 4)
        val first = deck.current!!
        deck.sort(first.category)
        deck.sort(null)
        deck.abandonRest()
        assertTrue(deck.finished)
        val outcome = deck.outcome(10)
        assertEquals(1, outcome.score)
        assertEquals(4, outcome.maxScore)
        assertTrue(outcome.review.any { it.answer.contains("nicht einsortiert") })
        assertEquals("Merksatz", outcome.review.last().explanation)
    }

    @Test
    fun conveyorMissesAfterTravelTimeAndSpeedsUp() {
        val state = ConveyorState(SortDeck(set(), Random(5)))
        val first = state.travelMs()
        var ticks = 0
        while (state.deck.results.isEmpty() && ticks < 1000) {
            state.tick(50)
            ticks++
        }
        assertTrue(ticks in 139..141, "card leaves the belt after the travel time ($ticks ticks)")
        val missed = state.deck.results.single()
        assertNull(missed.chosen)
        assertFalse(missed.correct)
        assertNull(state.choose(0), "no answer during the feedback pause")

        // After the feedback pause the next card starts at the beginning and the belt is faster.
        while (state.feedback != null && ticks < 2000) {
            state.tick(50)
            ticks++
        }
        assertEquals(0f, state.progress)
        assertTrue(state.travelMs() < first)
        assertTrue(state.travelMs() >= ConveyorState.MIN_TRAVEL_MS)

        val target = state.deck.current!!.category
        assertTrue(state.choose(target)!!.correct)
        assertNull(state.choose(target), "no second answer during feedback")
    }

    @Test
    fun blocksStackWrongAnswersAndEndWhenColumnIsFull() {
        // Everything goes into column 0: half of the entries belong there, the other half piles up.
        val state = BlocksState(SortDeck(set(n = 10, categories = 2), Random(6)), Random(7))
        var guard = 0
        while (!state.over && guard++ < 100) {
            if (state.landing == null && state.deck.current != null) {
                state.tapColumn(0)
                if (state.landing == null) state.drop()
            }
            repeat(40) { state.tick(50) }
        }
        assertTrue(state.columnFull)
        assertTrue(state.deck.finished)
        assertEquals(BlocksState.MAX_STACK, state.stacks[0].size)
        assertTrue(state.outcome(1).headline.startsWith("Spalte voll"))
    }

    @Test
    fun blocksLandOnTheirOwn() {
        val state = BlocksState(SortDeck(set(), Random(8)), Random(9))
        repeat(400) { state.tick(50) } // 20 s: the first block must have landed by itself
        assertTrue(state.deck.results.isNotEmpty())
    }

    @Test
    fun basketsWaitForNext() {
        val state = BasketsState(SortDeck(set(2), Random(10), limit = 2))
        val e = state.deck.current!!
        val wrong = (e.category + 1) % 2
        assertFalse(state.choose(wrong)!!.correct)
        assertNull(state.choose(e.category), "locked until next()")
        state.next()
        state.choose(state.deck.current!!.category)
        assertFalse(state.over)
        state.next()
        assertTrue(state.over)
        assertEquals(1, state.deck.correctCount)
    }

    @Test
    fun scenarioUsesShuffledDisplayIndices() {
        val items = List(3) {
            ScenarioItem("si$it", "c", "Titel $it", "Situation ".repeat(5), "Frage?", listOf("a", "b", "c", "d"), correct = 2, explanation = "x")
        }
        val game = ScenarioSession(items, Random(11))
        assertEquals("c", game.options[game.correctDisplay])
        assertEquals(true, game.choose(game.correctDisplay))
        assertNull(game.choose(0), "only one answer per situation")
        game.next()
        val wrong = (game.correctDisplay + 1) % 4
        assertEquals(false, game.choose(wrong))
        game.next()
        game.choose(game.correctDisplay)
        assertTrue(game.isLast)
        assertEquals(2, game.outcome(1).score)
    }

    @Test
    fun interludeRotatesThroughPlayableGames() {
        val available = mapOf(GameContentKind.TRUE_FALSE to 50, GameContentKind.CATEGORIZE to 5)
        val playable = MiniGames.playable(available).map { it.id }
        assertEquals(listOf("blitz", "conveyor", "blocks", "baskets", "snooker"), playable)
        assertEquals("blitz", MiniGames.nextInterlude(available, null)?.id)
        assertEquals("conveyor", MiniGames.nextInterlude(available, "blitz")?.id)
        assertEquals("snooker", MiniGames.nextInterlude(available, "baskets")?.id)
        assertEquals("blitz", MiniGames.nextInterlude(available, "snooker")?.id)
        assertEquals("blitz", MiniGames.nextInterlude(available, "memory")?.id, "unknown last game starts at the beginning")
        assertNull(MiniGames.nextInterlude(emptyMap(), null))
    }

    @Test
    fun gameIdsAreUniqueAndStable() {
        val ids = MiniGames.all.map { it.id }
        assertEquals(ids.toSet().size, ids.size)
        assertEquals(listOf("blitz", "memory", "sequence", "scenario", "conveyor", "blocks", "baskets", "snooker"), ids)
    }

    private fun statements(n: Int) =
        List(n) { TrueFalseItem("tf$it", "c", "Aussage $it", isTrue = it % 2 == 0, explanation = "Erklärung $it") }

    private fun layout(cue: Vec, yes: Vec, no: Vec): (Int) -> List<Ball> = {
        listOf(Ball(BallKind.CUE, cue), Ball(BallKind.SAYS_TRUE, yes), Ball(BallKind.SAYS_FALSE, no))
    }

    @Test
    fun snookerPotsTheAimedBallAndRecordsTheAnswer() {
        // White ball, "stimmt" ball and the top-left corner pocket lie on one diagonal.
        val state = SnookerState(statements(2), layout(Vec(0.5f, 0.5f), Vec(0.2f, 0.2f), Vec(0.8f, 1.2f)))
        assertFalse(state.shoot(Vec(-1f, -1f), 0.01f), "a tiny pull is not a shot")
        assertTrue(state.shoot(Vec(-1f, -1f), 0.6f))
        assertFalse(state.shoot(Vec(-1f, -1f), 0.6f), "no second shot while the balls roll")
        var answered: SnookerState.Result? = null
        var frames = 0
        while (state.phase == SnookerState.Phase.ROLLING && frames++ < 2000) {
            state.tick(16)?.let { answered = it }
        }
        assertEquals(SnookerState.Phase.FEEDBACK, state.phase)
        assertEquals(true, answered?.saidTrue)
        assertTrue(state.results.single().correct, "statement 0 is true")
        assertTrue(state.balls.first { it.kind == BallKind.SAYS_TRUE }.potted)
        assertFalse(state.balls.first { it.kind == BallKind.CUE }.potted, "a full hit stops the white ball")
        assertTrue(frames < 400, "the shot settles within a few seconds ($frames frames)")

        state.next()
        assertEquals(1, state.index)
        assertEquals(SnookerState.Phase.AIMING, state.phase)
        assertEquals(SnookerState.SHOTS_PER_STATEMENT, state.shotsLeft)
        assertTrue(state.isLastStatement, "the second of two statements is the last one")
    }

    @Test
    fun snookerGivesThreeShotsThenRevealsTheAnswer() {
        val state = SnookerState(statements(1), layout(Vec(0.5f, 1.4f), Vec(0.3f, 0.5f), Vec(0.7f, 0.5f)))
        repeat(SnookerState.SHOTS_PER_STATEMENT) { shot ->
            assertEquals(SnookerState.SHOTS_PER_STATEMENT - shot, state.shotsLeft)
            assertTrue(state.shoot(Vec(1f, 0f), 0.08f), "soft push sideways")
            assertNull(state.finishShotInstantly())
        }
        assertEquals(SnookerState.Phase.FEEDBACK, state.phase)
        assertNull(state.results.single().saidTrue)
        assertFalse(state.results.single().correct)
        val outcome = state.outcome(1_000)
        assertEquals(0, outcome.score)
        assertEquals(1, outcome.maxScore)
        assertTrue(outcome.review.single().answer.contains("nicht eingelocht"))
        state.next()
        assertEquals(SnookerState.Phase.FINISHED, state.phase)
    }

    @Test
    fun snookerRespotsAPottedWhiteBall() {
        val start = Vec(0.5f, 1.4f)
        val state = SnookerState(statements(1), layout(start, Vec(0.3f, 0.5f), Vec(0.7f, 0.5f)))
        // Straight into the bottom-right corner pocket.
        assertTrue(state.shoot(Vec(0.5f, 0.35f), 0.5f))
        assertNull(state.finishShotInstantly())
        assertEquals(SnookerState.Phase.AIMING, state.phase)
        assertEquals(SnookerState.SHOTS_PER_STATEMENT - 1, state.shotsLeft)
        val cue = state.balls.first { it.kind == BallKind.CUE }
        assertFalse(cue.potted)
        assertEquals(start, cue.pos)
        assertNotNull(state.notice)
    }

    @Test
    fun snookerAccessibilityAnswerWorksWithoutAShot() {
        val state = SnookerState(statements(1), layout(Vec(0.5f, 1.4f), Vec(0.3f, 0.5f), Vec(0.7f, 0.5f)))
        assertTrue(state.answerDirectly(saysTrue = false)?.correct == false)
        assertNull(state.answerDirectly(saysTrue = true), "only one answer per statement")
        assertEquals(1, state.results.size)
    }

    @Test
    fun snookerAimGuideFindsTheFirstBallOrTheCushion() {
        val r = SnookerTable.BALL_RADIUS
        val table = SnookerTable(
            listOf(
                Ball(BallKind.CUE, Vec(0.5f, 1.2f)),
                Ball(BallKind.SAYS_TRUE, Vec(0.5f, 0.6f)),
                Ball(BallKind.SAYS_FALSE, Vec(0.5f, 0.3f)),
            ),
        )
        val guide = assertNotNull(table.aimGuide(Vec(0f, -1f)))
        assertEquals(BallKind.SAYS_TRUE, guide.target?.kind)
        assertEquals(0.6f + 2 * r, guide.contact.y, 1e-4f)
        assertEquals(-1f, assertNotNull(guide.targetDirection).y, 1e-4f)
        val wall = assertNotNull(table.aimGuide(Vec(1f, 0f)))
        assertNull(wall.target)
        assertEquals(SnookerTable.WIDTH - r, wall.contact.x, 1e-4f)
    }

    @Test
    fun snookerBallsStayOnTheTableAndComeToRest() {
        val r = SnookerTable.BALL_RADIUS
        repeat(60) { seed ->
            val random = Random(seed)
            val table = SnookerTable(SnookerTable.randomLayout(random))
            table.shoot(Vec(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f), 1f)
            table.runToRest()
            assertFalse(table.moving)
            for (ball in table.balls.filterNot { it.potted }) {
                assertTrue(ball.pos.x in r - 1e-4f..SnookerTable.WIDTH - r + 1e-4f, "seed $seed: $ball")
                assertTrue(ball.pos.y in r - 1e-4f..SnookerTable.HEIGHT - r + 1e-4f, "seed $seed: $ball")
            }
        }
    }

    @Test
    fun snookerRandomLayoutsAreFair() {
        repeat(300) { seed ->
            val (cue, yes, no) = SnookerTable.randomLayout(Random(seed))
            assertEquals(BallKind.CUE, cue.kind)
            assertTrue((yes.pos - no.pos).length > 0.2f, "answer balls apart (seed $seed)")
            assertTrue((yes.pos - cue.pos).length > 0.4f && (no.pos - cue.pos).length > 0.4f, "seed $seed")
            for (ball in listOf(yes, no)) {
                assertTrue(SnookerTable.POCKETS.all { (ball.pos - it).length > 0.2f }, "not on a pocket (seed $seed)")
            }
        }
    }

}
