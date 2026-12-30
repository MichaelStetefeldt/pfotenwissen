package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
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
import kotlin.test.assertTrue

/** "Leckerli 2048" on small, turned and divided screens and with a large font: everything fits, and nothing jumps. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class TreatsLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private var session by mutableStateOf<RelaxSession?>(null)
    private var fontScale by mutableFloatStateOf(1f)
    private var typeface: FontFamily? = null

    /** The first call builds the screen, the next ones put another game on it. */
    private fun show(state: TreatsState, seed: Long = 1) {
        val first = session == null
        session = RelaxSession(seed, variant = null, saved = state.encode())
        if (first) {
            compose.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    PfotenwissenTheme {
                        MaterialTheme(typography = MaterialTheme.typography.with(typeface)) {
                            val playing = RelaxHostState.Playing(session!!)
                            RelaxHostScreen(TreatsGame, playing, GameSettings(reduceMotion = true, haptics = false), {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun Typography.with(typeface: FontFamily?): Typography = if (typeface == null) this else copy(
        titleMedium = titleMedium.copy(fontFamily = typeface),
        bodyMedium = bodyMedium.copy(fontFamily = typeface),
        labelLarge = labelLarge.copy(fontFamily = typeface),
    )

    private val arrows = Direction.entries.map { it.label }

    private fun board(): SemanticsNode = compose.onNode(hasContentDescription("Reihe 1: ", substring = true)).fetchSemanticsNode()

    private fun button(label: String): Rect =
        compose.onNode(hasClickAction() and (hasText(label) or hasContentDescription(label))).fetchSemanticsNode().boundsInRoot

    /** The text or the icon with this name. */
    private fun part(label: String): SemanticsNode =
        compose.onNode(hasText(label) or hasContentDescription(label), useUnmergedTree = true).fetchSemanticsNode()

    /** A text to look at: some are not there for TalkBack, or in other words. */
    private fun text(text: String): SemanticsNode = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()

    private fun SemanticsNode.texts(): List<TextLayoutResult> =
        mutableListOf<TextLayoutResult>().also { config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }

    private fun px(size: Dp): Float = with(compose.density) { size.toPx() }

    // ----- Everything fits -----

    /** Nothing is cut off, neither the board or a button by the edge of its area nor a text by its button. */
    private fun assertAllInSight(vararg labels: String) {
        for ((label, node) in labels.associateWith { part(it) } + ("board" to board())) {
            assertEquals(node.size.width.toFloat() to node.size.height.toFloat(), node.boundsInRoot.width to node.boundsInRoot.height, label)
            assertTrue(node.texts().all { it.isWhole() }, label)
        }
    }

    /** Every button is large enough for a finger and does not lie on another part. */
    private fun assertNothingOverlaps(buttons: List<String>, vararg others: String) {
        val places = buttons.associateWith { button(it) }
        for ((label, place) in places) assertTrue(place.width >= px(48.dp) && place.height >= px(48.dp), "$label: $place")
        val all = places + others.associateWith { part(it).boundsInRoot }
        for ((label, place) in all) for ((other, otherPlace) in all) {
            assertFalse(label != other && place.overlaps(otherPlace), "$label $place, $other $otherPlace")
        }
    }

    /** Whoever sets a large font never gets a smaller one than normal on a button. */
    private fun assertNotSmall(vararg buttons: String) {
        for (label in buttons) for (text in part(label).texts()) {
            val size = text.multiParagraph.getLineHeight(0) / 1.2f
            assertTrue(size >= px(14.5.dp), "$label is only ${size / px(1.dp)} dp high")
        }
    }

    private fun assertItAllFits(scale: Float) {
        val (seed, state) = almostStuck()
        fontScale = scale
        show(state, seed)
        val status = arrayOf("Punkte: ${state.points}", "Größte Zahl: 1024")
        assertAllInSight(*status, "Wisch oder tipp auf die Pfeile.", "Zug zurück", *arrows.toTypedArray())
        assertNothingOverlaps(arrows + "Zug zurück", *status)
        show(state.move(Direction.RIGHT)!!.after, seed)
        assertAllInSight(*status, "Zug zurück", "Zum Ergebnis")
        assertNothingOverlaps(listOf("Zug zurück", "Zum Ergebnis"), *status)
        assertNotSmall("Zug zurück", "Zum Ergebnis")
        val line = text("Kein Zug mehr möglich.")
        assertTrue(line.texts().single().isWhole())
        for (label in listOf("Zug zurück", "Zum Ergebnis")) assertFalse(line.boundsInRoot.overlaps(button(label)), label)
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun itFitsOnTheSmallestPhone() = assertItAllFits(1f)

    @Test
    @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun itFitsOnTheSmallestPhoneWithTheLargestFont() = assertItAllFits(2f)

    @Test
    @Config(qualifiers = "w480dp-h320dp-land-xhdpi")
    fun itFitsOnTheSmallestPhoneTurnedWithTheLargestFont() = assertItAllFits(2f)

    /** A bit narrower, and "Zug zurück" would be an icon beside the upper arrow. */
    @Test
    @Config(qualifiers = "w544dp-h320dp-land-xhdpi")
    fun itFitsWhereTheWordsHaveTheLeastRoom() = assertItAllFits(2f)

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun itFitsInLandscapeWithTheLargestFont() = assertItAllFits(2f)

    /** As low as a small phone turned is once the system bars have taken their part. */
    @Test
    @Config(qualifiers = "w640dp-h272dp-land-xhdpi")
    fun itFitsInAVeryLowWindowWithTheLargestFont() = assertItAllFits(2f)

    @Test
    @Config(qualifiers = "w740dp-h312dp-land-xhdpi")
    fun itFitsInAWideAndLowWindowWithTheLargestFont() = assertItAllFits(2f)

    @Test
    fun itFitsWithTheLargestFont() = assertItAllFits(2f)

    // ----- Nothing jumps -----

    /**
     * Whoever plays by touch finds the board and the buttons where they always were: from the first move to the highest
     * numbers there are, and whatever the line below the points says.
     */
    private fun assertNothingJumps(vararg scales: Float) {
        fun row(vararg numbers: Int) = treats(numbers.toList() + List(16 - numbers.size) { 0 })
        val slides = mapOf("+4 Punkte" to row(2, 2), "Nach links rutscht nichts." to row(2, 4), "2048! Spiel ruhig weiter." to row(1024, 1024, 2))
        val highest = treats(listOf(4, 4, 8, 16, 32, 64, 128, 256, 512, 1024, 2048, 4096, 8192, 16384, 32768, 131072))
        for (scale in scales) {
            fontScale = scale
            show(row(2, 2))
            val places = arrows.associateWith { button(it) }
            val (field, undo) = board().boundsInRoot to button("Zug zurück")
            fun assertAllInPlace(what: String, arrows: Map<String, Rect> = places) {
                assertEquals(field, board().boundsInRoot, "board, $what, font scale $scale")
                assertEquals(undo, button("Zug zurück"), "$what, font scale $scale")
                assertEquals(arrows, arrows.mapValues { button(it.key) }, "$what, font scale $scale")
            }
            for ((news, state) in slides) {
                show(state)
                compose.runOnIdle { board().config[SemanticsActions.CustomActions].single { it.label == "Nach links" }.action() }
                text(news)
                assertAllInPlace(news)
            }
            show(highest)
            assertAllInPlace("the highest numbers")
            val (seed, state) = almostStuck()
            show(state.move(Direction.RIGHT)!!.after, seed)
            assertAllInPlace("no move left", arrows = emptyMap())
        }
    }

    @Test
    fun nothingJumps() = assertNothingJumps(1f, 1.5f, 2f)

    @Test
    @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun nothingJumpsOnTheSmallestPhone() = assertNothingJumps(1f, 1.3f, 2f)

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun nothingJumpsInLandscape() = assertNothingJumps(1f, 1.3f, 2f)

    @Test
    @Config(qualifiers = "w480dp-h320dp-land-xhdpi")
    fun nothingJumpsOnTheSmallestPhoneTurned() = assertNothingJumps(1f, 2f)

    /** The letters are a fifth wider: like those some choose for their phone to read more easily. */
    @Test
    @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun nothingJumpsWithAWideFont() {
        typeface = FontFamily.Monospace
        assertNothingJumps(1f, 2f)
    }

    @Test
    fun thatNoMoveIsLeftStandsAboveTheMiddleOfBothButtons() {
        val (seed, state) = almostStuck()
        show(state.move(Direction.RIGHT)!!.after, seed)
        val line = text("Kein Zug mehr möglich.").boundsInRoot
        assertEquals((button("Zum Ergebnis").left + button("Zug zurück").right) / 2, line.center.x, absoluteTolerance = 1f)
        assertTrue(line.bottom < button("Zum Ergebnis").top)
    }
}
