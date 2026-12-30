package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher.Companion.expectValue
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.DOWN
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.LEFT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.RIGHT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.UP
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** "Leckerli 2048" the way it is played: with the actions TalkBack offers, with the arrows and by swiping. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class TreatsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val saves = mutableListOf<String>()
    private val outcomes = mutableListOf<RelaxOutcome>()
    private val vibrations = mutableListOf<HapticFeedbackType>()

    private fun play(saved: TreatsState, seed: Long = 1, reduceMotion: Boolean = true) = play(saved.encode(), seed, reduceMotion)

    private fun play(saved: String, seed: Long = 1, reduceMotion: Boolean = true) {
        val session = RelaxSession(seed, variant = null, saved, onSave = { saves += it }, onFinish = { outcomes += it })
        val haptic = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                vibrations += hapticFeedbackType
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptic) {
                PfotenwissenTheme {
                    RelaxHostScreen(TreatsGame, RelaxHostState.Playing(session), GameSettings(reduceMotion, haptics = true), {}, {}, {}, {})
                }
            }
        }
    }

    private val board get() = compose.onNode(hasContentDescription("Reihe 1: ", substring = true))
    private fun boardText() = board.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
    private fun boardActions() = board.fetchSemanticsNode().config.getOrElse(SemanticsActions.CustomActions) { emptyList() }
    private fun act(direction: Direction) = compose.runOnIdle { boardActions().single { it.label == direction.label }.action() }

    /** What TalkBack says after a move. */
    private fun spoken() =
        compose.onNode(keyIsDefined(SemanticsProperties.LiveRegion)).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()

    private fun rows(numbers: List<Int>) = numbers.chunked(4).withIndex().joinToString(" ") { (i, row) ->
        "Reihe ${i + 1}: ${row.joinToString(", ") { if (it > 0) "$it" else "leer" }}."
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    // ----- A whole game -----

    @Test
    fun aWholeGameIsPlayedWithActionsAlone() {
        play(saved = "", seed = SHORT_GAME)
        var expected = TreatsState.start(SHORT_GAME)
        assertEquals(rows(expected.numbers), boardText())
        while (!expected.stuck) {
            val direction = Direction.entries.first { expected.move(it) != null }
            expected = assertNotNull(expected.move(direction)).after
            act(direction)
            assertEquals(rows(expected.numbers), boardText())
            assertEquals(expected.encode(), saves.last())
        }
        assertEquals(expected.moves, saves.size)
        assertTrue(spoken().endsWith("Kein Zug mehr möglich."), spoken())
        assertTrue(boardActions().isEmpty())
        assertTrue(exists("Kein Zug mehr möglich."))
        // Nothing ends by itself.
        compose.mainClock.advanceTimeBy(10_000)
        assertEquals(emptyList(), outcomes)
        repeat(2) { compose.onNodeWithText("Zum Ergebnis").performSemanticsAction(SemanticsActions.OnClick) }
        val outcome = RelaxOutcome("${expected.points} Punkte", solved = false, "Größte Zahl: ${expected.highest}", expected.points)
        assertEquals(listOf(outcome), outcomes)
    }

    @Test
    fun aGameThatGotTo2048CountsAsSolved() {
        play(treats(listOf(2, 4, 2, 4, 4, 16, 32, 2, 2, 64, 128, 8, 4, 256, 512, 2048)))
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Zum Ergebnis").performClick()
        assertEquals(listOf(RelaxOutcome("27664 Punkte", solved = true, "Größte Zahl: 2048", 27664)), outcomes)
        assertEquals(emptyList(), saves)
    }

    // ----- Going on -----

    @Test
    fun whatCannotBeReadIsANewGame() {
        play(saved = "1|12|kaputt", seed = 9)
        assertEquals(rows(TreatsState.start(9).numbers), boardText())
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        assertEquals(emptyList(), saves)
    }

    @Test
    fun onlyAMoveReplacesTheStoredGame() {
        val saved = assertNotNull(treats(listOf(2, 4, 8, 16) + List(12) { 0 }).move(DOWN)).after.undo()!!
        play(saved)
        assertEquals(rows(saved.numbers), boardText())
        act(LEFT)
        assertEquals(emptyList(), saves)
        act(DOWN)
        assertEquals(listOf(saved.move(DOWN)!!.after.encode()), saves)
    }

    @Test
    fun aMoveIsTakenBack() {
        val before = treats(listOf(2, 2, 0, 0) + List(8) { 0 } + listOf(0, 0, 16, 32))
        val after = before.move(LEFT)!!.after
        play(after)
        compose.onNodeWithText("Zug zurück").assertIsEnabled().performClick()
        assertEquals(rows(before.numbers), boardText())
        assertEquals("Zug zurückgenommen. Punkte: ${before.points}.", spoken())
        assertEquals(listOf(before.encode()), saves)
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        // The same move brings the same number again.
        compose.onNodeWithContentDescription("Nach links").performClick()
        assertEquals(after.encode(), saves.last())
    }

    @Test
    fun aStuckGameComesBackWithTheChoiceAndDoesNotEnd() {
        val (seed, state) = almostStuck()
        play(state.move(RIGHT)!!.after, seed)
        compose.mainClock.advanceTimeBy(10_000)
        assertEquals(emptyList(), outcomes)
        assertTrue(exists("Kein Zug mehr möglich.") && exists("Zum Ergebnis"))
        assertFalse(hasArrows())
        val undo = compose.onNodeWithText("Zug zurück")
        val place = undo.fetchSemanticsNode().boundsInRoot
        undo.performClick()
        assertEquals(rows(state.numbers), boardText())
        assertFalse(exists("Kein Zug mehr möglich.") || exists("Zum Ergebnis"))
        assertTrue(hasArrows())
        assertEquals(place, undo.fetchSemanticsNode().boundsInRoot, "a second tap must not land on an arrow")
        assertEquals(emptyList(), outcomes)
    }

    private fun hasArrows() = compose.onAllNodes(hasContentDescription("Nach links")).fetchSemanticsNodes().isNotEmpty()

    /** Whoever taps the arrows quickly goes on for a moment before seeing that something else stands there now. */
    @Test
    fun hastyTapsDoNotEndTheGame() {
        val (seed, state) = almostStuck()
        play(state, seed)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Nach rechts").performClick()
        repeat(5) {
            compose.mainClock.advanceTimeBy(300)
            compose.onNodeWithText("Zum Ergebnis").performClick()
        }
        compose.mainClock.advanceTimeBy(700)
        assertEquals(emptyList(), outcomes)
        compose.onNodeWithText("Zum Ergebnis").performClick()
        assertEquals(1, outcomes.size)
    }

    /** "Zum Ergebnis" is still on the screen until the next frame, but the game has just gone on. */
    @Test
    fun aMoveTakenBackWithTheOtherThumbKeepsTheGameFromEnding() {
        val before = treats(listOf(2, 2, 8, 16, 8, 16, 32, 64, 4, 32, 64, 128, 8, 16, 32, 1024))
        play(before.move(LEFT)!!.after)
        compose.mainClock.advanceTimeBy(1_000)
        val (undo, end) = listOf("Zug zurück", "Zum Ergebnis").map { compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.center }
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput {
            down(0, undo)
            down(1, end)
            up(0)
            up(1)
        }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(emptyList(), outcomes)
        assertEquals(listOf(before.encode()), saves)
        assertTrue(hasArrows())
    }

    // ----- What it tells -----

    @Test
    fun theStatusTellsWhatAMoveDid() {
        play(treats(listOf(2, 2, 4, 8) + List(12) { 0 }))
        assertTrue(exists("Punkte: 20") && exists("Größte Zahl: 8"))
        act(LEFT)
        assertEquals(
            "Reihe 1: 4, 4, 8, leer. Reihe 2: leer, leer, leer, leer. Reihe 3: leer, leer, leer, leer. Reihe 4: leer, 2, leer, leer.",
            boardText(),
        )
        assertEquals("4 Punkte dazu. Neue 2 in Reihe 4, Spalte 2.", spoken())
        assertTrue(exists("+4 Punkte") && exists("Punkte: 24"))
        act(LEFT)
        assertTrue(spoken().startsWith("8 Punkte dazu. Neue "), spoken())
    }

    @Test
    fun whereNothingMovesItSaysSoEveryTime() {
        play(treats(listOf(2, 4, 8, 16) + List(12) { 0 }))
        act(RIGHT)
        val first = spoken()
        assertEquals("Nach rechts rutscht nichts.", first)
        assertTrue(exists("Nach rechts rutscht nichts."))
        act(RIGHT)
        // TalkBack keeps quiet if the text stays the same, so there is a character in it that nobody hears.
        assertNotEquals(first, spoken())
        assertEquals(first, spoken().trimEnd('\u200B'))
        act(RIGHT)
        assertEquals(first, spoken())
    }

    @Test
    fun theFirst2048IsAJoyAndTheGameGoesOn() {
        play(treats(listOf(1024, 1024, 0, 0) + List(8) { 0 } + listOf(1024, 1024, 0, 2)))
        act(LEFT)
        assertTrue(spoken().startsWith("2048! Spiel ruhig weiter. 4096 Punkte dazu. Neue "), spoken())
        assertTrue(exists("2048! Spiel ruhig weiter."))
        assertEquals(listOf(HapticFeedbackType.Confirm), vibrations)
        act(DOWN)
        assertFalse(exists("2048! Spiel ruhig weiter."))
        assertTrue(exists("Größte Zahl: 4096"))
        assertEquals(1, vibrations.size)
        assertEquals(emptyList(), outcomes)
    }

    @Test
    fun theFirst2048CanBeTheLastMove() {
        val (seed, state) = (1L..200L).firstNotNullOf { seed ->
            val state = treats(listOf(4, 8, 1024, 1024, 8, 16, 32, 64, 2, 64, 128, 16, 4, 256, 512, 8), seed = seed)
            state.takeIf { it.move(LEFT)!!.after.stuck }?.let { seed to it }
        }
        play(state, seed)
        act(LEFT)
        assertTrue(spoken().startsWith("2048! 2048 Punkte dazu. Neue ") && spoken().endsWith("Kein Zug mehr möglich."), spoken())
        assertTrue(exists("2048!") && exists("Kein Zug mehr möglich."))
    }

    /** The line above the choice is only to look at: right before, TalkBack has read the same in the status. */
    @Test
    fun talkBackReadsOnlyOnceThatNoMoveIsLeft() {
        val (seed, state) = almostStuck()
        play(state.move(RIGHT)!!.after, seed)
        val line = "Kein Zug mehr möglich."
        assertTrue(exists(line))
        assertEquals(line, spoken())
        compose.onAllNodes(hasText(line) or hasContentDescription(line)).assertCountEquals(1)
    }

    /** "Zug zurück" stands beside the upper arrow here. Without the group it would be read right after that one. */
    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun theArrowsAreOneGroupForTalkBack() {
        play(saved = "")
        val group = compose.onNode(expectValue(SemanticsProperties.IsTraversalGroup, true) and hasAnyChild(hasContentDescription("Nach oben")))
        val names = group.onChildren().fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.ContentDescription)?.single() }
        assertEquals(listOf("Nach oben", "Nach links", "Nach unten", "Nach rechts"), names)
    }

    // ----- Arrows, swipes and speed -----

    @Test
    fun oneSwipeIsOneMoveAlsoBesideTheBoard() {
        val start = treats(listOf(2, 0, 0, 0) + List(11) { 0 } + 4)
        play(start)
        val field = board.fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput { swipe(Offset(field.left + 20, field.top - 40), Offset(field.right - 20, field.top - 30)) }
        val right = start.move(RIGHT)!!.after
        assertEquals(listOf(right.encode()), saves)
        compose.onRoot().performTouchInput { swipe(Offset(field.center.x, field.bottom + 40), Offset(field.center.x + 30, field.top)) }
        assertEquals(right.move(UP)!!.after.encode(), saves.last())
        assertEquals(2, saves.size)
    }

    @Test
    fun fastMovesAreNotLost() {
        val start = treats(listOf(2, 0, 4, 0) + List(8) { 0 } + listOf(0, 8, 0, 2))
        play(start, reduceMotion = false)
        compose.mainClock.autoAdvance = false
        val moves = listOf(LEFT, DOWN, RIGHT, UP, LEFT)
        for (direction in moves) {
            compose.onNodeWithContentDescription(direction.label).performClick()
            compose.mainClock.advanceTimeByFrame()
        }
        val expected = moves.fold(start) { state, direction -> state.move(direction)?.after ?: state }
        assertTrue(expected.moves - start.moves >= 4)
        assertEquals(expected.encode(), saves.last())
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(rows(expected.numbers), boardText())
    }

    @Test
    fun withReducedMotionEverythingStandsAtOnce() {
        var motion by mutableStateOf<Motion?>(null)
        val progress = mutableMapOf<Boolean, State<Float>>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            for (reduced in listOf(true, false)) progress[reduced] = rememberProgress(motion, reduced)
        }
        assertEquals(listOf(1f, 1f), progress.values.map { it.value }, "nothing moves at the start")
        repeat(2) {
            motion = Motion(treats(listOf(2, 0, 0, 0) + List(11) { 0 } + 4).move(RIGHT)!!)
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
            assertEquals(1f, progress.getValue(true).value)
            // A new move starts from the beginning, however far the one before had come.
            assertEquals(0f, progress.getValue(false).value)
            compose.mainClock.advanceTimeBy(150)
            assertTrue(progress.getValue(false).value in 0.2f..0.8f)
        }
        compose.mainClock.advanceTimeBy(400)
        assertEquals(1f, progress.getValue(false).value)
    }

    @Test
    fun theSettingDecidesWhetherTheBoardMoves() {
        var reduced by mutableStateOf(true)
        val session = RelaxSession(seed = 1, variant = null, saved = treats(listOf(2, 0, 0, 0) + List(11) { 0 } + 4).encode())
        compose.setContent { PfotenwissenTheme { TreatsGame.Play(session, GameSettings(reduced, haptics = false)) } }

        /** How long the clock runs until nothing on the screen changes any more. */
        fun timeOf(direction: Direction): Long {
            val before = compose.mainClock.currentTime
            act(direction)
            compose.waitForIdle()
            return compose.mainClock.currentTime - before
        }
        assertTrue(timeOf(RIGHT) < 100)
        reduced = false
        compose.waitForIdle()
        assertTrue(timeOf(LEFT) >= 260)
    }

    private companion object {
        /** A seed that leads into a dead end quickly if the first possible direction is always taken. */
        const val SHORT_GAME = 1L
    }
}
