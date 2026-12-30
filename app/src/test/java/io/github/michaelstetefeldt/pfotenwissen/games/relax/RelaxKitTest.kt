package io.github.michaelstetefeldt.pfotenwissen.games.relax

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.DOWN
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.LEFT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.RIGHT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.UP
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The parts several games "Zum Abschalten" share. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
class RelaxKitTest {

    @get:Rule
    val compose = createComposeRule()

    private val seen = mutableListOf<Direction>()

    /** The numbers of the reference implementation. A change here would break every stored seed. */
    @Test
    fun theRandomNumbersNeverChange() {
        val random = StableRandom(1234567)
        val expected = listOf("6457827717110365317", "3203168211198807973", "9817491932198370423", "4593380528125082431", "16408922859458223821")
        assertEquals(expected, List(5) { random.nextLong().toULong().toString() })
        assertEquals(listOf(6, 0, 1, 9, 5, 4, 8, 7, 3, 2), StableRandom(1).shuffled((0..9).toList()))
    }

    @Test
    fun everyNumberIsEquallyLikely() {
        val random = StableRandom(42)
        for (bound in listOf(1, 2, 3, 7, 52)) {
            val counts = IntArray(bound)
            repeat(20_000) { counts[random.nextInt(bound)]++ }
            val expected = 20_000.0 / bound
            assertTrue(counts.all { it > expected * 0.8 && it < expected * 1.2 }, "$bound: ${counts.toList()}")
        }
        assertFailsWith<IllegalArgumentException> { random.nextInt(0) }
    }

    @Test
    fun directionsFollowTheScreen() {
        assertEquals(listOf(DOWN, LEFT, UP, RIGHT), Direction.entries.map { it.opposite })
        assertEquals(RIGHT, Direction.of(Offset(5f, -4f)))
        assertEquals(LEFT, Direction.of(Offset(-5f, 4f)))
        assertEquals(DOWN, Direction.of(Offset(4f, 5f)))
        assertEquals(UP, Direction.of(Offset(4f, -5f)))
    }

    private fun swipeField(repeating: Boolean) = compose.setContent {
        Box(Modifier.fillMaxSize().testTag("field").onSwipe(repeating) { seen += it })
    }

    @Test
    fun oneGestureIsOneSwipe() {
        swipeField(repeating = false)
        val field = compose.onNodeWithTag("field")
        field.performTouchInput { swipeLeft() }
        field.performTouchInput { swipeUp() }
        field.performTouchInput { down(Offset(100f, 100f)); moveTo(Offset(120f, 100f)); up() }
        compose.waitForIdle()
        assertEquals(listOf(LEFT, UP), seen, "a short twitch is no swipe")
    }

    @Test
    fun aRepeatingSwipeLeadsAroundCorners() {
        swipeField(repeating = true)
        compose.onNodeWithTag("field").performTouchInput {
            down(Offset(100f, 100f))
            listOf(Offset(140f, 100f), Offset(180f, 100f), Offset(180f, 140f), Offset(150f, 140f), Offset(140f, 140f)).forEach { moveTo(it) }
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf(RIGHT, RIGHT, DOWN, LEFT), seen)
    }

    private fun pad(repeating: Boolean) = compose.setContent {
        PfotenwissenTheme { DirectionPad(onPress = { seen += it }, repeating = repeating) }
    }

    @Test
    fun theArrowsLieLikeOnAKeyboard() {
        pad(repeating = false)
        Direction.entries.forEach { compose.onNodeWithContentDescription(it.label).performClick() }
        assertEquals(Direction.entries.toList(), seen)
        val bounds = Direction.entries.associateWith { compose.onNodeWithContentDescription(it.label).getUnclippedBoundsInRoot() }
        assertTrue(bounds.getValue(LEFT).right <= bounds.getValue(DOWN).left && bounds.getValue(DOWN).right <= bounds.getValue(RIGHT).left)
        assertTrue(bounds.getValue(UP).bottom <= bounds.getValue(DOWN).top)
    }

    @Test
    fun aHeldArrowKeepsFiringAndEndsWithTheFinger() {
        pad(repeating = true)
        compose.mainClock.autoAdvance = false
        val button = compose.onNodeWithContentDescription(RIGHT.label)
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        val steps = seen.size
        assertTrue(steps in 2..4, "$steps steps in a second")
        button.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(steps, seen.size, "letting go is no step")
        button.performTouchInput { down(center); up() }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(steps + 1, seen.size, "a tap is one step again")
    }

    /** The finger may leave the button between two frames, just when the next step is due. */
    @Test
    fun lettingGoNeverAddsAStepNorLosesTheNextTap() {
        pad(repeating = true)
        compose.mainClock.autoAdvance = false
        val button = compose.onNodeWithContentDescription(RIGHT.label)
        fun advance(ms: Long) = compose.mainClock.advanceTimeBy(ms, ignoreFrameDuration = true)
        for (hold in 380L..700L step 5) {
            seen.clear()
            button.performTouchInput { down(center) }
            advance(hold)
            val steps = maxOf(seen.size, 1)
            button.performTouchInput { up() }
            advance(50)
            assertEquals(steps, seen.size, "steps after holding for $hold ms")
            button.performTouchInput { down(center) }
            advance(40)
            button.performTouchInput { up() }
            advance(1_000)
            assertEquals(steps + 1, seen.size, "steps after holding for $hold ms and a tap")
        }
    }

    @Test
    fun aHeldArrowForgivesATremblingFinger() {
        compose.setContent {
            PfotenwissenTheme {
                RelaxLayout(status = {}, controls = { DirectionPad(onPress = { seen += it }, repeating = true) }) { Box(Modifier.fillMaxSize()) }
            }
        }
        compose.mainClock.autoAdvance = false
        val button = compose.onNodeWithContentDescription(DOWN.label)
        button.performTouchInput { down(center - Offset(0f, 12f)) }
        compose.mainClock.advanceTimeBy(700)
        val steps = seen.size
        button.performTouchInput { repeat(8) { moveBy(Offset(0f, 3f)) } }
        compose.mainClock.advanceTimeBy(1_100)
        button.performTouchInput { up() }
        assertTrue(seen.size >= steps + 4, "$steps steps before the finger moved, ${seen.size} in the end")
    }

    /** Two apps side by side: the play area gets wider than high. */
    @Test
    @Config(qualifiers = "w360dp-h260dp-land-mdpi")
    fun everyArrowFitsBesideTheBoardInASmallWindow() {
        compose.setContent {
            PfotenwissenTheme { RelaxLayout(status = {}, controls = { DirectionPad(onPress = {}) }) { Box(Modifier.fillMaxSize()) } }
        }
        for (direction in Direction.entries) {
            val button = compose.onNodeWithContentDescription(direction.label).getUnclippedBoundsInRoot()
            assertEquals(56.dp, button.width, "$direction")
            assertTrue(button.right <= 360.dp, "$direction ends at ${button.right}")
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h360dp-mdpi")
    fun theArrowsFitBelowTheBoardOnTheSmallestScreen() {
        compose.setContent {
            PfotenwissenTheme { RelaxLayout(status = {}, controls = { DirectionPad(onPress = {}) }) { Box(Modifier.fillMaxSize()) } }
        }
        Direction.entries.forEach { compose.onNodeWithContentDescription(it.label).assertIsDisplayed() }
        assertEquals(56.dp, compose.onNodeWithContentDescription(DOWN.label).fetchSemanticsNode().boundsInRoot.height.dp)
    }

    private fun layout() = compose.setContent {
        PfotenwissenTheme {
            RelaxLayout(
                status = { Text("Stand") },
                controls = { repeat(20) { Text("Taste $it", Modifier.fillMaxWidth().height(48.dp)) } },
            ) { Box(Modifier.fillMaxSize().testTag("board")) }
        }
    }

    private fun bounds(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()

    @Test
    fun theBoardStandsBetweenStatusAndControls() {
        layout()
        val board = compose.onNodeWithTag("board").getUnclippedBoundsInRoot()
        assertTrue(bounds("Stand").bottom <= board.top)
        assertTrue(bounds("Taste 0").top >= board.bottom)
        assertTrue(board.height > 400.dp, "many controls scroll instead of taking the board's place (${board.height})")
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-mdpi")
    fun onAWideScreenBothStandBesideIt() {
        layout()
        val board = compose.onNodeWithTag("board").getUnclippedBoundsInRoot()
        assertTrue(bounds("Stand").left >= board.right)
        assertTrue(bounds("Taste 0").left >= board.right)
        assertTrue(board.height > 320.dp)
    }
}
