package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.SamplePractice
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ReaderState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * The text buttons at the end of an exercise page on a narrow phone with a large font: their labels wrap to three
 * lines, and a fully rounded button would cut into the first letters of the first and the last one. Each button has
 * to look exactly like the same button without any rounding (the reference above the page, just as wide).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h1400dp-420dpi", fontScale = 2.0f)
class ExerciseFooterTest {

    @get:Rule
    val compose = createComposeRule()

    private val write = "Kommentar oder andere Meinung zu dieser Übung"
    private val hint = "Deine 2 Kommentare hierzu: unter „Meine Kommentare“"

    @Test
    fun withALargeFontTheFooterButtonsKeepEveryLetter() {
        compose.setContent {
            PfotenwissenTheme {
                Column(Modifier.fillMaxSize()) {
                    // As on the page: 20 dp to each side, the page's background.
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 20.dp)) {
                        TextButton(onClick = {}, shape = RectangleShape, modifier = Modifier.testTag("write")) { Text(write) }
                        TextButton(onClick = {}, shape = RectangleShape, modifier = Modifier.testTag("hint")) { Text(hint) }
                    }
                    Box(Modifier.weight(1f)) {
                        ExerciseScreen(
                            state = ExerciseUiState(loading = false, exercise = SamplePractice.platz, done = SamplePractice.platzDone, comments = 2),
                            readerState = ReaderState.Idle,
                            onRead = {},
                            onStopReading = {},
                            onStepDone = { _, _ -> },
                            onReset = {},
                            onAddComment = {},
                            onOpenArticle = {},
                            onComments = {},
                            onBack = {},
                            feedbackPrompt = FeedbackPrompt.Answered,
                        )
                    }
                }
            }
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Übungs-ID", substring = true))
        compose.waitForIdle()
        for ((tag, label) in listOf("write" to write, "hint" to hint)) {
            val reference = compose.onNode(hasTestTag(tag)).captureToImage().asAndroidBitmap()
            val shown = compose.onNode(hasText(label) and hasClickAction() and !hasTestTag(tag)).captureToImage().asAndroidBitmap()
            assertEquals(reference.width to reference.height, shown.width to shown.height, label)
            assertEquals(0, differentPixels(reference, shown), "„$label“: pixels missing on the page")
        }
    }

    private fun differentPixels(a: Bitmap, b: Bitmap): Int {
        val pa = IntArray(a.width * a.height).also { a.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
        val pb = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return pa.indices.count { pa[it] != pb[it] }
    }
}
