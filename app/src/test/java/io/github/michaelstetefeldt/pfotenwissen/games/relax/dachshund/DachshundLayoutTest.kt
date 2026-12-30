package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The buttons where there is little room. Sizes are without the title bar. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class DachshundLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private var variant by mutableStateOf(DachshundGame.variants.first())
    private var fontScale by mutableStateOf(1f)

    /** Both variants with every font size that Android offers. */
    private fun everywhere(size: DpSize, check: () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PfotenwissenTheme {
                    Box(Modifier.requiredSize(size)) {
                        key(variant) { DachshundGame.Play(RelaxSession(seed = 7, variant, "1|55|LL|00"), GameSettings(reduceMotion = false, haptics = false)) }
                    }
                }
            }
        }
        for (next in DachshundGame.variants) for (scale in listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f)) {
            variant = next
            fontScale = scale
            compose.waitForIdle()
            check()
        }
    }

    private val where get() = "${variant.label}, font $fontScale"
    private val arrows get() = Direction.entries.map { compose.onNodeWithContentDescription(it.label) }
    private val labels get() = if (variant.id == "schritt") listOf("Feierabend") else listOf("Feierabend", "Weiter")
    private val buttons get() = labels.map { compose.onNodeWithText(it) }

    private fun assertSize(button: SemanticsNodeInteraction, least: Dp) = with(compose.density) {
        val size = button.fetchSemanticsNode().touchBoundsInRoot.size
        assertTrue(minOf(size.width, size.height) >= least.toPx() - 1, "$where: only ${size.width.toDp()} x ${size.height.toDp()}")
    }

    /** How much of a button lies beyond the edge of what is in sight. */
    private fun hidden(button: SemanticsNodeInteraction): Dp = with(compose.density) {
        val node = button.fetchSemanticsNode()
        (node.size.height - node.boundsInRoot.height).toDp()
    }

    private fun assertInSight(button: SemanticsNodeInteraction, allowed: Dp = 1.dp) =
        assertTrue(hidden(button) <= allowed, "$where: ${hidden(button)} out of sight")

    /** Scrolls there if it takes that. */
    private fun reach(button: SemanticsNodeInteraction): SemanticsNodeInteraction {
        if (hidden(button) > 1.dp) button.performScrollTo()
        assertInSight(button)
        return button
    }

    /** In one line, and clear of the round ends of the button. */
    private fun assertWhole(label: String) {
        val button = compose.onNodeWithText(label).fetchSemanticsNode()
        val text = mutableListOf<TextLayoutResult>().also { button.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
        assertEquals(1, text.lineCount, "$where: $label")
        with(compose.density) {
            val free = button.size.width - text.multiParagraph.maxIntrinsicWidth
            assertTrue(free >= 16.dp.toPx(), "$where: only ${free.toDp()} around $label")
        }
    }

    /** Below the edge nobody would look for them, and nothing would show that one can scroll there. */
    @Test
    fun onASmallPhoneAllButtonsAreInSight() = everywhere(DpSize(320.dp, 416.dp)) {
        for (button in arrows + buttons) {
            assertSize(button, 48.dp)
            assertInSight(button)
        }
        labels.forEach(::assertWhole)
    }

    @Test
    fun onItsSideAsWell() = everywhere(DpSize(640.dp, 256.dp)) {
        for (button in arrows + buttons) {
            assertSize(button, 48.dp)
            // The margin that only the touch area of a button needs.
            assertInSight(button, allowed = 4.dp)
        }
        labels.forEach(::assertWhole)
    }

    /** Wider than high: the arrows stand beside the garden, where the column can be narrower than they are. */
    @Test
    fun onHalfAScreenNothingIsSqueezedOrBroken() = everywhere(DpSize(411.dp, 340.dp)) {
        for (button in arrows + buttons) assertSize(reach(button), 46.dp)
        labels.forEach(::assertWhole)
    }

    /** The narrowest column beside the garden, on an old, small phone. */
    @Test
    fun onHalfASmallScreenEverythingCanBeReached() = everywhere(DpSize(320.dp, 240.dp)) {
        (arrows + buttons).forEach(::reach)
        labels.forEach(::assertWhole)
    }
}
