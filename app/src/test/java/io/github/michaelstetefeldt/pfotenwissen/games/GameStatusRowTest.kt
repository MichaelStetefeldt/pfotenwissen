package io.github.michaelstetefeldt.pfotenwissen.games

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
class GameStatusRowTest {

    @get:Rule
    val compose = createComposeRule()

    private fun bounds(fontScale: Float): Pair<DpRect, DpRect> {
        compose.setContent {
            PfotenwissenTheme {
                CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                    Box(Modifier.width(288.dp)) { GameStatusRow(left = "Situation 1 von 5", right = "Noch 3 Stöße") }
                }
            }
        }
        return compose.onNodeWithText("Situation 1 von 5").getUnclippedBoundsInRoot() to
            compose.onNodeWithText("Noch 3 Stöße").getUnclippedBoundsInRoot()
    }

    @Test
    fun bothStandInOneLineIfThereIsRoom() {
        val (left, right) = bounds(fontScale = 1f)
        assertEquals(left.top, right.top)
        assertEquals(288.dp, right.right)
    }

    /** The second one used to get only what the first had left, and was squeezed into a column of single letters. */
    @Test
    fun aLargeFontWrapsInsteadOfSqueezing() {
        val (left, right) = bounds(fontScale = 2f)
        assertTrue(right.top >= left.bottom, "$left / $right")
        assertEquals(left.height, right.height)
        assertTrue(right.right <= 288.dp, "$right")
    }
}
