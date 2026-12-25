package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import androidx.compose.ui.test.junit4.createComposeRule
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

/** When does an article count as read? Not just by opening it - also not when it fits on one screen. */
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
}
