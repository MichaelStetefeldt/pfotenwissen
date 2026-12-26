package io.github.michaelstetefeldt.pfotenwissen.ui.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Six tabs on a narrow phone (320 dp) stay readable, also with large system fonts (M1): every label stays whole on one
 * line, without being cut off, and gets smaller instead - but never smaller than [MIN_TAB_LABEL].
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w320dp-h711dp-420dpi")
class TabBarTest {

    @get:Rule
    val compose = createComposeRule()

    private val labels = listOf("Lernen", "Wissen", "Üben", "Spiele", "Fortschritt", "Bibliothek")

    /** How wide each label is at the smallest size, measured in the same setting. */
    private var widthAtSmallest: Map<String, Int> = emptyMap()
    private var fontScale = 0f

    private fun show(selected: String? = Routes.PRACTICE, onSelect: (String) -> Unit = {}) {
        compose.setContent {
            PfotenwissenTheme {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val smallest = tabLabelStyle(MaterialTheme.typography.labelMedium).copy(fontSize = with(density) { MIN_TAB_LABEL.toSp() })
                fontScale = density.fontScale
                widthAtSmallest = labels.associateWith { measurer.measure(it, smallest, softWrap = false, maxLines = 1).size.width }
                AppTabBar(currentRoute = selected, onSelect = onSelect)
            }
        }
    }

    private fun layoutOf(label: String): TextLayoutResult {
        val node = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    private fun assertEveryLabelFits() {
        show()
        labels.forEach { label ->
            val layout = layoutOf(label)
            val shown = "„$label“ at font scale $fontScale: ${layout.multiParagraph.width} of ${layout.size.width} px"
            assertEquals(1, layout.lineCount, "$shown, one line")
            assertFalse(layout.hasVisualOverflow, "$shown, cut off")
            assertTrue(layout.multiParagraph.width >= widthAtSmallest.getValue(label) - 1, "$shown, smaller than $MIN_TAB_LABEL")
        }
    }

    @Test
    fun everyLabelFitsAtTheNormalFontSize() = assertEveryLabelFits()

    @Test
    @Config(fontScale = 0.85f)
    fun everyLabelFitsWithASmallFont() = assertEveryLabelFits()

    @Test
    @Config(fontScale = 1.3f)
    fun everyLabelFitsWithALargeFont() = assertEveryLabelFits()

    @Test
    @Config(fontScale = 2.0f)
    fun everyLabelFitsWithTheLargestFont() = assertEveryLabelFits()

    @Test
    fun practiceComesAfterKnowledgeAndATapNamesItsRoute() {
        val selected = mutableListOf<String>()
        show(selected = Routes.KNOWLEDGE, onSelect = { selected += it })
        val tabs = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).fetchSemanticsNodes()
        assertEquals(labels, tabs.map { node -> node.config[SemanticsProperties.Text].joinToString { it.text } })
        compose.onNodeWithText("Wissen").assertIsSelected()
        compose.onNodeWithText("Üben").assertIsNotSelected()
        compose.onNodeWithText("Üben").performClick()
        assertEquals(listOf(Routes.PRACTICE), selected)
    }
}
