package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.ui.SamplePractice
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ReaderState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The read buttons of the exercise page: the whole exercise in the top bar, each step next to its line (M6, K17). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ExerciseScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var reader by mutableStateOf<ReaderState>(ReaderState.Idle)
    private val read = mutableListOf<ReadAloud>()
    private var stopped = 0
    private var retried = 0

    private fun show() = compose.setContent {
        PfotenwissenTheme {
            ExerciseScreen(
                state = ExerciseUiState(loading = false, exercise = SamplePractice.platz, done = SamplePractice.platzDone),
                readerState = reader,
                onRead = { read += it },
                onStopReading = { stopped++ },
                onStepDone = { _, _ -> },
                onReset = {},
                onAddComment = {},
                onOpenArticle = {},
                onComments = {},
                onBack = {},
                feedbackPrompt = FeedbackPrompt.Answered,
                onRetryReader = { retried++ },
                // From the safety notes on: the first steps are in view, so their buttons are there.
                listState = rememberLazyListState(initialFirstVisibleItemIndex = 4),
            )
        }
    }

    @Test
    fun theTopBarReadsTheWholeExerciseAndAStepButtonItsStep() {
        show()
        compose.onNodeWithContentDescription("Vorlesen").performClick()
        compose.onNodeWithContentDescription("Schritt 2 vorlesen").performClick()
        assertEquals(listOf(ReadAloud.Whole, ReadAloud.Step("s2")), read)
    }

    /** One reading at a time: a second one started on top of the first would get mixed up with its end. */
    @Test
    fun whileSomethingIsReadEveryReadButtonStopsIt() {
        reader = ReaderState.Speaking
        show()
        val stops = compose.onAllNodes(hasContentDescription("Vorlesen stoppen")).fetchSemanticsNodes().size
        assertTrue(stops >= 3, "top bar and the steps in view: $stops")
        assertEquals(0, compose.onAllNodesWithContentDescription("Schritt 2 vorlesen").fetchSemanticsNodes().size)
        compose.onAllNodesWithContentDescription("Vorlesen stoppen")[2].performClick()
        assertEquals(1, stopped)
        assertTrue(read.isEmpty())

        reader = ReaderState.Idle
        compose.onNodeWithContentDescription("Schritt 2 vorlesen").performClick()
        assertEquals(listOf<ReadAloud>(ReadAloud.Step("s2")), read)
    }

    @Test
    fun withoutAVoiceATapExplainsWhyAndTriesAgain() {
        reader = ReaderState.Unavailable("Auf diesem Gerät ist keine deutsche Stimme installiert.")
        show()
        compose.onAllNodesWithContentDescription("Vorlesen nicht verfügbar")[1].performClick()
        assertEquals(1, retried)
        compose.onNodeWithText("Vorlesen geht gerade nicht").assertExists()
        compose.onNodeWithText("Auf diesem Gerät ist keine deutsche Stimme installiert.").assertExists()
        assertTrue(read.isEmpty())
    }
}
