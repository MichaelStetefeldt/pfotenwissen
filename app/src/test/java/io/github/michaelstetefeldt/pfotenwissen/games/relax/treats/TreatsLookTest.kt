package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every number from 2 to 131072 can be read, in the light and in the dark theme. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TreatsLookTest {

    @get:Rule
    val compose = createComposeRule()

    private val numbers = generateSequence(2) { it * 2 }.takeWhile { it <= TreatsState.HIGHEST }.toList()

    private fun contrast(a: Color, b: Color): Float {
        val (dark, bright) = listOf(a.luminance(), b.luminance()).sorted()
        return (bright + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun everyStepHasAColourOfItsOwnWithEnoughContrast() {
        val themes = mutableMapOf<Boolean, TreatsColors>()
        compose.setContent {
            for (dark in listOf(false, true)) PfotenwissenTheme(darkTheme = dark) { themes[dark] = TreatsColors.of(MaterialTheme.colorScheme) }
        }
        compose.waitForIdle()
        assertEquals(2, themes.size)
        for ((dark, colors) in themes) {
            assertEquals(numbers.size, colors.icings.toSet().size)
            for ((number, icing) in numbers.zip(colors.icings)) {
                assertTrue(contrast(icing, colors.number(icing)) >= 4.5f, "$number, dark: $dark")
                assertTrue(contrast(icing, colors.treat(icing)) >= 3f, "treat of $number, dark: $dark")
            }
            assertTrue(contrast(colors.rim, colors.tray) >= 3f, "biscuits on the tray, dark: $dark")
        }
    }

    @Test
    fun everyNumberFitsOnItsBiscuit() {
        lateinit var measurer: TextMeasurer
        compose.setContent { measurer = rememberTextMeasurer(cacheSize = 0) }
        compose.waitForIdle()
        for (number in numbers) {
            val style = TextStyle(fontSize = (1000 * numberSize(number)).sp, fontWeight = FontWeight.Bold)
            val size = measurer.measure("$number", style, softWrap = false, density = Density(1f)).size
            // The icing of a biscuit 1000 wide is 900 wide.
            assertTrue(size.width in 200..840, "$number is ${size.width} wide")
        }
    }

    @Test
    fun everyStepHasATreatOfItsOwn() {
        assertEquals(numbers.size, TREATS.toSet().size)
        for (treat in TREATS) {
            val bounds = PathParser().parsePathString(treat).toPath().getBounds()
            assertTrue(Rect(-5f, -5f, 105f, 105f).contains(bounds.topLeft) && Rect(-5f, -5f, 105f, 105f).contains(bounds.bottomRight), "$bounds")
            assertTrue(maxOf(bounds.width, bounds.height) > 75f, "$bounds is small")
        }
    }
}
