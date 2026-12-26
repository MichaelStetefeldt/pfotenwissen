package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.SampleData
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The two buttons at the end of an article wrap onto three lines on a narrow phone with the largest font. Their shape
 * must not cut into the letters there; a fully rounded one took the corners of the first letters of the first and the
 * last line. Compared pixel by pixel with the same buttons without any rounding.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h711dp-420dpi", fontScale = 2.0f)
class ArticleFooterTest {

    @get:Rule
    val compose = createComposeRule()

    /** true: instead of the article, the same buttons without rounding, in a column as wide as the article's. */
    private var reference by mutableStateOf(false)

    private fun capture(label: String): Bitmap = compose.onNode(hasText(label) and hasClickAction()).captureToImage().asAndroidBitmap()

    private fun lines(label: String): Int {
        val node = compose.onNode(hasText(label), useUnmergedTree = true).fetchSemanticsNode()
        val layout = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layout)
        return layout.single().lineCount
    }

    private fun pixels(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }

    private fun isInk(pixel: Int, background: Int) =
        abs(Color.red(pixel) - Color.red(background)) + abs(Color.green(pixel) - Color.green(background)) + abs(Color.blue(pixel) - Color.blue(background)) > 60

    @Test
    fun theButtonsAtTheEndCutNoLetterOff() {
        compose.setContent {
            PfotenwissenTheme {
                if (!reference) {
                    ArticleScreen(
                        state = ArticleUiState(loading = false, article = SampleData.article, comments = 2),
                        deeperOpen = false,
                        onToggleDeeper = {},
                        readerState = ReaderState.Idle,
                        onRead = {},
                        onStopReading = {},
                        onReachedEnd = {},
                        onAddComment = {},
                        onComments = {},
                        onBack = {},
                        feedbackPrompt = FeedbackPrompt.Answered,
                    )
                } else {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 20.dp)) {
                        TextButton(onClick = {}, shape = RectangleShape) { Text(COMMENT) }
                        TextButton(onClick = {}, shape = RectangleShape) { Text(HINT) }
                    }
                }
            }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Artikel-ID", substring = true))
        for (label in listOf(COMMENT, HINT)) assertTrue(lines(label) >= 3, "\"$label\" wraps onto three lines here")
        val shown = listOf(COMMENT, HINT).map(::capture)

        reference = true
        compose.waitForIdle()
        val whole = listOf(COMMENT, HINT).map(::capture)

        for (i in shown.indices) {
            assertEquals(whole[i].width to whole[i].height, shown[i].width to shown[i].height, "laid out alike")
            val expected = pixels(whole[i])
            val actual = pixels(shown[i])
            val background = expected[0]
            val cut = expected.indices.count { isInk(expected[it], background) && !isInk(actual[it], background) }
            assertEquals(0, cut, "pixels of letters cut off in \"${listOf(COMMENT, HINT)[i]}\"")
        }
    }

    private companion object {
        const val COMMENT = "Kommentar oder andere Meinung zu diesem Artikel"
        const val HINT = "Deine 2 Kommentare hierzu: unter „Meine Kommentare“"
    }
}
