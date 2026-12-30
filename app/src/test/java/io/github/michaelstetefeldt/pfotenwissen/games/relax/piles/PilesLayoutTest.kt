package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostState
import io.github.michaelstetefeldt.pfotenwissen.ui.noop
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Small screens and large fonts: everything has its place, and nothing jumps away from the finger. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h480dp-xhdpi")
class PilesLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private var session by mutableStateOf(RelaxSession(seed = 1, variant = null))
    private var fontScale by mutableFloatStateOf(1f)

    @Before
    fun open() = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            PfotenwissenTheme {
                key(session) {
                    RelaxHostScreen(PilesGame, RelaxHostState.Playing(session), GameSettings(reduceMotion = true, haptics = false), {}, noop, noop, noop)
                }
            }
        }
    }

    private fun play(stored: String? = null, size: MeadowSize = MeadowSize.FRONT_GARDEN) {
        session = RelaxSession(seed = 1, PilesGame.variants.single { it.id == size.id }, stored)
        compose.waitForIdle()
    }

    private fun field(row: Int, column: Int) = compose.onNodeWithContentDescription("Reihe $row, Spalte $column")

    @OptIn(ExperimentalTestApi::class)
    private fun choose(row: Int, column: Int, action: String) = field(row, column).performCustomAccessibilityActionWithLabel(action)

    // --- Fields ------------------------------------------------------------------------------------------------------

    @Test
    fun fieldsOnASmallPhone() {
        play()
        assertEquals(36f, field(1, 1).getUnclippedBoundsInRoot().width.value, 0.5f)
        val sideways = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))
        assertEquals(0, sideways.fetchSemanticsNodes().size, "the meadow is no wider than the screen")
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun fieldsOnATablet() {
        play()
        assertEquals(56f, field(1, 1).getUnclippedBoundsInRoot().width.value, 0.5f)
    }

    // --- Texts -------------------------------------------------------------------------------------------------------

    @Test
    fun theLargestFontFitsOnASmallPhone() = theLargestFontFits()

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun theLargestFontFitsInLandscape() = theLargestFontFits()

    private fun theLargestFontFits() {
        fontScale = 2f
        play(size = MeadowSize.CITY_PARK)
        assertTextsFit("Noch 24 Häufchen", "Nachsehen", "Beutel", PilesTexts.FIRST_LOOK)
        play(storedMeadow("CCCCCCCC", "cccccccc"))
        assertTextsFit("Gedrückt halten: Beutel hinlegen")
        field(1, 1).performSemanticsAction(SemanticsActions.OnClick)
        assertTextsFit("Noch 7 Häufchen", "Reingetreten: 1", "Ups, reingetreten. Schuhe abwischen, weiter geht’s.")
        choose(1, 2, "Beutel hinlegen")
        field(1, 2).performSemanticsAction(SemanticsActions.OnClick)
        assertTextsFit("Hier liegt ein Beutel. Halten nimmt ihn weg.")
        compose.onNodeWithText("Beutel").performClick()
        assertTextsFit("Gedrückt halten: nachsehen")
        choose(1, 2, "Nachsehen")
        assertTextsFit("Hier liegt ein Beutel. Antippen nimmt ihn weg.")
        play(storedMeadow("BBBBBBBB", "cccccccc", "cccccccc"))
        assertTextsFit("Noch 0 Häufchen", "Öffne noch 16 saubere Felder, dann ist alles abgesucht.")
        for (label in listOf("Nachsehen", "Beutel")) compose.onNodeWithText(label).assertHeightIsAtLeast(48.dp)
    }

    /** Every letter has its place, nothing is scrolled out of sight, and what shrinks stays as large as with the normal font. */
    private fun assertTextsFit(vararg texts: String) {
        for (text in texts) {
            val interaction = compose.onNodeWithText(text, useUnmergedTree = true)
            val layouts = mutableListOf<TextLayoutResult>()
            interaction.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val layout = layouts.single()
            val node = interaction.fetchSemanticsNode()
            val last = layout.lineCount - 1
            assertEquals(text.length, layout.getLineEnd(last), text)
            assertTrue((0 until last).all { text[layout.getLineEnd(it) - 1].isWhitespace() }, "$text breaks inside a word")
            assertTrue((0..last).all { layout.getLineRight(it) - layout.getLineLeft(it) <= node.size.width + 1 }, "$text is too wide")
            assertTrue(layout.getLineBottom(last) <= node.size.height + 1, "$text is too high")
            assertTrue(fontSizeOf(layout) >= 15.dp.value * node.layoutInfo.density.density, "$text is too small: ${fontSizeOf(layout)} px")
            assertEquals(node.size.width.toFloat(), node.boundsInRoot.width, 1f, text)
            assertEquals(node.size.height.toFloat(), node.boundsInRoot.height, 1f, text)
        }
    }

    /** The style still names the size before the text shrank. Only the lines tell: they are 1.3 times as far apart as it is large. */
    private fun fontSizeOf(layout: TextLayoutResult): Float = when (layout.lineCount) {
        1 -> with(layout.layoutInput) { with(density) { style.fontSize.toPx() } }
        else -> (layout.getLineBaseline(1) - layout.getLineBaseline(0)) / 1.3f
    }

    // --- Nothing jumps -----------------------------------------------------------------------------------------------

    @Test
    fun nothingJumpsOnASmallPhone() = nothingJumps()

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun nothingJumpsInLandscape() = nothingJumps()

    /** The texts get longer and shorter from move to move, and with some font sizes that decides whether they need a second line. */
    private fun nothingJumps() {
        fun meadow(steps: Int, bags: Int) = "1|" + "O".repeat(steps).padEnd(15, 'C') + "b".repeat(bags).padEnd(33, 'c') + "o".repeat(48)
        val meadows = mapOf(
            PilesTexts.FIRST_LOOK to null,
            "Noch 9 Häufchen" to meadow(steps = 0, bags = 6),
            "1 Beutel zu viel" to meadow(steps = 0, bags = 16),
            "Reingetreten: 10" to meadow(steps = 10, bags = 0),
            "Öffne noch 33 saubere Felder, dann ist alles abgesucht." to meadow(steps = 10, bags = 5),
        )
        for (percent in 100..200 step 10) {
            fontScale = percent / 100f
            val places = meadows.map { (text, stored) ->
                play(stored, MeadowSize.DOG_MEADOW)
                compose.onNodeWithText(text).assertExists()
                listOf(field(1, 1), compose.onNodeWithText("Beutel")).map { it.fetchSemanticsNode().positionInRoot }
            }
            assertEquals(1, places.distinct().size, "$percent %: $places")
        }
    }
}
