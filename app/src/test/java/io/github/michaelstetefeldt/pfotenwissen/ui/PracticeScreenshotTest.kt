package io.github.michaelstetefeldt.pfotenwissen.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ReaderState
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.ExerciseScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.ExerciseUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The tab "Üben": the list and an exercise with the first step ticked, the top of the page light and its steps dark
 * (sample data from [SamplePractice]). Record only these: ./gradlew :app:recordRoborazziDebug --tests '*.PracticeScreenshotTest'
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PracticeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun practice() = compose.shot("28_ueben") {
        PracticeScreen(PracticeUiState(loading = false, groups = SamplePractice.groups), onOpen = {}, onLibrary = noop, onSettings = noop)
    }

    /** From the top: title, goal and the texts before the steps. */
    @Test
    fun exercise() = compose.shot("29_uebung") { ExerciseShot() }

    /** Scrolled to the steps: the first one ticked, the second one "Jetzt dran". */
    @Test
    fun exerciseDark() = compose.shot("29_uebung_dunkel", dark = true) { ExerciseShot(firstItem = STEPS) }

    @Composable
    private fun ExerciseShot(firstItem: Int = 0) {
        ExerciseScreen(
            state = ExerciseUiState(loading = false, exercise = SamplePractice.platz, done = SamplePractice.platzDone, comments = 0),
            readerState = ReaderState.Idle,
            onRead = {},
            onStopReading = noop,
            onStepDone = { _, _ -> },
            onReset = noop,
            onAddComment = {},
            onOpenArticle = {},
            onComments = noop,
            onBack = noop,
            feedbackPrompt = FeedbackPrompt.Answered,
            listState = rememberLazyListState(initialFirstVisibleItemIndex = firstItem),
        )
    }

    private companion object {
        /** The heading "Schritte": after title, goal, distinction, expectation and safety. */
        const val STEPS = 5
    }
}
