package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** "Leinensalat" on all kinds of screens and with every font size, measured with real letters. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class LeashesLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private var play by mutableStateOf(LeashesPlay(newGame(6, 1)) {})
    private var size by mutableStateOf(DpSize.Zero)
    private var fontScale by mutableStateOf(1f)

    /** On many phones one can choose another font. This makes the letters about a tenth wider. */
    private var wideLetters by mutableStateOf(false)

    private fun TextStyle.widened() = if (wideLetters) copy(letterSpacing = 0.05.em) else this

    private fun start() = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            PfotenwissenTheme {
                val fonts = MaterialTheme.typography.run {
                    copy(
                        titleMedium = titleMedium.widened(),
                        titleSmall = titleSmall.widened(),
                        bodyMedium = bodyMedium.widened(),
                        labelLarge = labelLarge.widened(),
                    )
                }
                MaterialTheme(typography = fonts) {
                    Box(Modifier.requiredSize(size)) {
                        key(play) { LeashesScreen(RelaxSession(seed = 1, variant = null), GameSettings(reduceMotion = true, haptics = false), play) }
                    }
                }
            }
        }
    }

    private val meadow get() = compose.onNode(described("Wiese")).fetchSemanticsNode().boundsInRoot

    /** Shows the longest text there is. */
    private fun askInVain() {
        runBlocking { play.advise() }
        compose.waitForIdle()
        assertTrue("kein einzelner Zug" in compose.status)
    }

    /** Nothing of it is hidden: neither needs one to scroll, nor is a line cut in half. */
    private fun assertWhole(text: String, message: String = text) {
        val node = compose.onNodeWithText(text, substring = true).fetchSemanticsNode()
        assertEquals(node.size.height.toFloat(), node.boundsInRoot.height, 1f, "$message: $text")
    }

    /**
     * Where the text would need more room than is kept free for it, it lies over the meadow instead. It must not push the
     * buttons out of sight either.
     */
    @Test
    fun theMeadowAndTheButtonsKeepTheirPlaceWhateverThereIsToSay() {
        val (state) = stuckGame(10)
        start()
        for (next in UPRIGHT + SIDEWAYS) for ((i, percent) in FONT_SIZES.withIndex()) {
            // Both kinds of letters at every size would only take longer.
            val wide = i % 2 == 0
            compose.runOnIdle {
                size = next
                fontScale = percent / 100f
                wideLetters = wide
                play = LeashesPlay(state) {}
            }
            compose.waitForIdle()
            val before = meadow
            askInVain()
            val case = "$next at $percent %, wide letters: $wide"
            assertEquals(before, meadow, case)
            for (button in BUTTONS) assertWhole(button, case)
        }
    }

    /**
     * The status changes under the finger. If the meadow changed its size with it, the finger would lose the dog. And
     * "Züge" must not hop to and fro between the lines, or come and go.
     */
    @Test
    fun everythingKeepsItsPlaceWhateverTheStatusSays() {
        val nearly = (0L..100L).map { nearlySolved(15, it).first }.first { it.crossings == 1 && LeashesState(it.puzzle).crossings >= 100 }
        val states = listOf(
            nearly.copy(moves = 9),
            nearly.copy(moves = 10, spots = nearly.puzzle.solution),
            nearly.copy(moves = 128, spots = nearly.puzzle.start),
        )
        start()
        for (next in UPRIGHT + SIDEWAYS) for (percent in FONT_SIZES.filter { it > 115 }) {
            val places = states.map { state ->
                compose.runOnIdle {
                    size = next
                    fontScale = percent / 100f
                    play = LeashesPlay(state) {}
                }
                compose.waitForIdle()
                compose.status to (meadow to compose.onAllNodesWithText("Züge", substring = true).fetchSemanticsNodes().map { it.boundsInRoot.top })
            }
            assertEquals(1, places.distinctBy { it.second }.size, "$next at $percent %: $places")
        }
    }

    @Test
    fun theLastDogCanBeLedHomeWithALargeFont() {
        val (state, last) = nearlySolved(6, seed = 1)
        size = DpSize(360.dp, 640.dp)
        fontScale = 2f
        play = LeashesPlay(state) {}
        start()
        val home = compose.onScreen(state.puzzle.solution[last], state)
        val from = compose.dog(last + 1).center
        compose.onRoot().performTouchInput { down(from); moveTo((from + home) / 2f); moveTo(home) }
        compose.waitForIdle()
        assertEquals("Alle Leinen sind frei!", compose.status)
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertTrue(play.state.solved, "the finger has lost the dog")
    }

    /** What the top bar leaves of 320 by 480 dp, then the bars of Android as well, and a small phone held sideways. */
    @Test
    fun onASmallPhoneWithTheLargestFontNothingIsCutOff() {
        fontScale = 2f
        play = LeashesPlay(stuckGame(15).first) {}
        start()
        for ((next, room) in listOf(DpSize(320.dp, 416.dp) to true, DpSize(320.dp, 344.dp) to false, DpSize(640.dp, 232.dp) to false)) {
            compose.runOnIdle { size = next }
            askInVain()
            for (text in BUTTONS + "Kreuzungen") assertWhole(text, "$next")
            if (room) assertWhole("Züge", "$next") else compose.onNodeWithText("Züge", substring = true).assertDoesNotExist()
            for (button in BUTTONS) compose.onNodeWithText(button).assertHeightIsAtLeast(48.dp)
            val field = compose.onNode(described("Wiese")).getUnclippedBoundsInRoot()
            for (number in 1..15) {
                val dog = compose.dog(number).assertHeightIsAtLeast(36.dp).getUnclippedBoundsInRoot()
                val inside = dog.left >= field.left && dog.right <= field.right && dog.top >= field.top && dog.bottom <= field.bottom
                assertTrue(inside, "$next: dog $number at $dog")
            }
        }
    }

    /** There the help lies over most of the meadow. So it must not get in the way of whoever wants to go on playing. */
    @Test
    fun onASmallPhoneTheNextTouchClosesTheHelpWhereverItIs() {
        val state = stuckGame(10).first
        size = DpSize(320.dp, 416.dp)
        fontScale = 2f
        play = LeashesPlay(state) {}
        start()
        val (left, top, right, bottom) = meadow
        val dog = state.spots.indices.minBy { state.spots[it].y }
        for ((place, chosen) in listOf(
            "on it" to Offset((left + right) / 2, bottom - 60f) to null,
            "beside it" to Offset(left + 5f, top + 5f) to null,
            "on a dog" to compose.dog(dog + 1).center to dog,
        )) {
            askInVain()
            compose.onRoot().performTouchInput { down(place.second); up() }
            compose.waitForIdle()
            assertEquals(null, play.note, place.first)
            assertEquals(chosen, play.chosen, place.first)
            assertEquals(state, play.state, place.first)
        }
    }

    private companion object {
        /** In percent, what Android offers. */
        val FONT_SIZES = listOf(85, 100, 115, 130, 150, 180, 200)
        val BUTTONS = listOf("Tipp", "Zug zurück")
        val UPRIGHT = listOf(320.dp, 360.dp, 411.dp, 600.dp).map { DpSize(it, it * 1.6f) }
        val SIDEWAYS = listOf(DpSize(640.dp, 256.dp), DpSize(850.dp, 340.dp), DpSize(1280.dp, 736.dp))
    }
}
