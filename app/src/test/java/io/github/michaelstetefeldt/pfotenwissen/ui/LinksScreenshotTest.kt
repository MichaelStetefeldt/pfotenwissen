package io.github.michaelstetefeldt.pfotenwissen.ui

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppSettings
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ArticleScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ArticleUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ReaderState
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.Answered
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.settings.SettingsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Über" in the settings and sources as links (setting on). The source texts are real ones from the packs; the
 * addresses behind them are placeholders with the DOI handbook's example prefix 10.1000: the pictures show only the host.
 * Record only these pictures: ./gradlew :app:recordRoborazziDebug --tests '*.LinksScreenshotTest'
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class LinksScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val chiandetti = "Chiandetti et al. (2016): Can clicker training facilitate conditioning in dogs? – Applied Animal Behaviour Science"
    private val feuerbacher = "Feuerbacher & Wynne (2014): Most domestic dogs prefer food to petting – J. Exp. Anal. Behav.; " +
        "Feuerbacher & Wynne (2015): Shut up and pet me! – Behavioural Processes"
    private val browne = "Browne (2015): The effects of delayed positive reinforcement on learning in dogs – Dissertation, University of Waikato"

    /** One link, two links with labels, and a thesis without a link (plain text). */
    private val article = SampleData.article.copy(
        body = SampleData.article.body.copy(
            sources = listOf(chiandetti, feuerbacher, browne),
            sourceLinks = mapOf(
                chiandetti to listOf(SourceLink("https://doi.org/10.1000/beispiel-1")),
                feuerbacher to listOf(
                    SourceLink("https://doi.org/10.1000/beispiel-2", "Feuerbacher & Wynne 2014"),
                    SourceLink("https://doi.org/10.1000/beispiel-3", "Feuerbacher & Wynne 2015"),
                ),
            ),
        ),
    )

    private val question = SampleData.markerQuestion.copy(
        source = chiandetti,
        sourceLinks = listOf(SourceLink("https://doi.org/10.1000/beispiel-1")),
    )

    /** Scrolled to the end: "Über" with the credit. */
    @Test
    fun about() = compose.shot("30_einstellungen_ueber") {
        SettingsScreen(AppSettings(), resetDone = false, onChange = {}, onReset = noop, onBack = noop, scrollState = rememberScrollState(Int.MAX_VALUE))
    }

    @Test
    fun articleSources() = compose.shot("31_artikel_quellen_links") {
        ArticleScreen(
            state = ArticleUiState(loading = false, article = article, read = false, comments = 1),
            deeperOpen = false,
            onToggleDeeper = noop,
            readerState = ReaderState.Idle,
            onRead = noop,
            onStopReading = noop,
            onReachedEnd = noop,
            onAddComment = {},
            onComments = noop,
            onBack = noop,
            feedbackPrompt = FeedbackPrompt.Answered,
            listState = rememberLazyListState(initialFirstVisibleItemIndex = 4),
            sourceLinks = true,
        )
    }

    @Test
    fun explanationSource() = compose.shot("32_erklaerung_quelle_link") {
        QuizScreen(
            QuizUiState(
                loading = false,
                questions = listOf(question, SampleData.stressQuestion),
                selected = setOf(1),
                answered = Answered(correct = true, gaveUp = false),
                results = listOf(true),
            ),
            {}, noop, noop, noop, noop, noop, {}, noop,
            feedbackPrompt = FeedbackPrompt.Answered,
            sourceLinks = true,
        )
    }
}
