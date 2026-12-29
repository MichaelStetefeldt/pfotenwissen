package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Article
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The page of an article. When does it count as read? Not just by opening it - also not when it fits on one screen.
 * And what TalkBack hears of its headings.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w800dp-h1280dp")
class ArticleScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val short = Article(
        id = "a", topicId = "t", categoryTitle = "Kapitel", title = "Kurzer Artikel", teaser = "Passt ganz auf den Bildschirm.",
        body = ArticleBody(
            summary = listOf("Eins.", "Zwei.", "Drei."),
            sections = listOf(ArticleSection("Abschnitt", "Ein kurzer Text.")),
            tip = "Ein kurzer Tipp.",
        ),
        minutes = 1,
    )

    @Test
    fun aShortArticleOnATabletIsNotReadTheMomentItOpens() {
        var reached = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PfotenwissenTheme {
                ArticleScreen(
                    state = ArticleUiState(loading = false, article = short),
                    deeperOpen = false,
                    onToggleDeeper = {},
                    readerState = ReaderState.Idle,
                    onRead = {},
                    onStopReading = {},
                    onReachedEnd = { reached++ },
                    onAddComment = {},
                    onComments = {},
                    onBack = {},
                    feedbackPrompt = FeedbackPrompt.Answered,
                )
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(0, reached, "the whole article is visible, but it was open for two seconds only")
        compose.mainClock.advanceTimeBy(7_000)
        assertEquals(1, reached, "after a while on screen it counts")
    }

    /** "💡 Praxistipp": the bulb is decoration. TalkBack says "Praxistipp", and the line stays a heading to jump to. */
    @Test
    fun talkBackReadsTheTipHeadingWithoutTheBulb() {
        compose.setContent {
            PfotenwissenTheme {
                ArticleScreen(
                    state = ArticleUiState(loading = false, article = short),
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
            }
        }
        compose.onNodeWithText("Praxistipp", useUnmergedTree = true).assertIsDisplayed().assert(isHeading())
        compose.onNodeWithText(short.body.tip).assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasText("💡", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
