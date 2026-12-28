package io.github.michaelstetefeldt.pfotenwissen.ui.comments

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Comment
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** "Meine Kommentare" knows that exercises have comments too (M7): what goes out with them, and where to write one. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp")
class CommentsHintsTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(comments: List<Comment>) = compose.setContent {
        PfotenwissenTheme {
            CommentsScreen(
                state = CommentsUiState(loading = false, comments = comments),
                onBack = {}, onEdit = { _, _ -> }, onDelete = {}, onAddAppComment = {}, onGitHub = {}, onShare = {},
                feedbackPrompt = FeedbackPrompt.Answered,
            )
        }
    }

    @Test
    fun theNoteOnSendingNamesTheTitleOfAnExercise() {
        show(
            listOf(
                Comment(
                    1, CommentTarget.EXERCISE, "hund-signale-ue-004", "Sitz", answerIndex = null, answerText = null,
                    text = "Schritt 2 ging bei uns schneller.", createdAt = 1_766_570_400_000, updatedAt = 1_766_570_400_000, sentAt = null,
                ),
            ),
        )
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Mitgeschickt werden", substring = true))
        compose.onNodeWithText("Mitgeschickt werden die Frage, der Artikel- oder Übungstitel, gegebenenfalls die gewählte Antwort", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun withoutCommentsThePageSaysWhereToWriteOne() {
        show(emptyList())
        compose.onNodeWithText("am Ende jedes Artikels und jeder Übung", substring = true).assertIsDisplayed()
    }
}
