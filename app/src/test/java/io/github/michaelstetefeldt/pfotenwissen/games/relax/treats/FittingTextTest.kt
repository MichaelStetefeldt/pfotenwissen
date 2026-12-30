package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w800dp-h800dp-mdpi")
class FittingTextTest {

    @get:Rule
    val compose = createComposeRule()

    /** With this density and font a size that is a pixel too large for the width comes up most often. */
    @Test
    fun noLetterIsLostWhateverTheWidth() {
        val texts = mapOf("Zug zurück" to 2, "Zum Ergebnis" to 1, "Kein Zug mehr möglich." to 2)
        val widths = 62..120
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 2f)) {
                PfotenwissenTheme {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        for ((text, lines) in texts) for (width in widths) {
                            Box(Modifier.width(width.dp)) { FittingText(text, lines, style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                }
            }
        }
        val cut = texts.keys.flatMap { text ->
            val nodes = compose.onAllNodes(hasText(text)).fetchSemanticsNodes()
            assertEquals(widths.count(), nodes.size)
            widths.zip(nodes).filterNot { (_, node) ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
                layouts.single().isWhole()
            }.map { (width, _) -> "$text: $width dp" }
        }
        assertEquals(emptyList(), cut)
    }
}

/** No line is missing or larger than the space for the text, and no word is broken (hasVisualOverflow compares other widths). */
internal fun TextLayoutResult.isWhole(): Boolean = !multiParagraph.didExceedMaxLines && multiParagraph.height <= size.height + 1 &&
    (0 until lineCount).all { getLineRight(it) - getLineLeft(it) <= size.width + 0.5f } &&
    (0 until lineCount - 1).all { layoutInput.text[getLineEnd(it) - 1].isWhitespace() }
