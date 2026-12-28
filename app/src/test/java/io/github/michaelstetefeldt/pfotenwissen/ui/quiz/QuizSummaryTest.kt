package io.github.michaelstetefeldt.pfotenwissen.ui.quiz

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.ui.SampleData
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The summary of a round: its emoji is decoration, as in EmptyState, and so is the emoji of the game the break offers,
 * as on the cards of "Spiele". TalkBack starts with the result ("4 von 5 richtig") and hears the game by its name.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class QuizSummaryTest {

    @get:Rule
    val compose = createComposeRule()

    private val game = MiniGames.byId("blocks")!!

    private fun finished(results: List<Boolean>) = QuizUiState(
        loading = false,
        questions = results.indices.map { SampleData.markerQuestion.copy(id = "q$it") },
        index = results.lastIndex,
        answered = Answered(correct = results.last(), gaveUp = false),
        results = results,
        finished = true,
        interlude = game,
    )

    @Test
    fun talkBackSkipsTheEmojiOfTheResultAndOfTheGame() {
        var state by mutableStateOf(finished(List(5) { true }))
        compose.setContent {
            PfotenwissenTheme {
                QuizScreen(state, {}, {}, {}, {}, {}, {}, {}, {}, feedbackPrompt = FeedbackPrompt.Answered)
            }
        }
        val rounds = listOf(
            List(5) { true } to "🏆",
            listOf(true, true, false, true, true) to "💪",
            listOf(false, true, false) to "🌱",
        )
        for ((results, emoji) in rounds) {
            compose.runOnIdle { state = finished(results) }
            compose.onNodeWithText("${results.count { it }} von ${results.size} richtig").assertIsDisplayed()
            assertEquals(0, compose.onAllNodes(hasText(emoji, substring = true), useUnmergedTree = true).fetchSemanticsNodes().size, emoji)
        }

        compose.onNodeWithText("Kleine Pause gefällig?").assertIsDisplayed()
        compose.onNodeWithText(game.title).assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasText(game.emoji, substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
