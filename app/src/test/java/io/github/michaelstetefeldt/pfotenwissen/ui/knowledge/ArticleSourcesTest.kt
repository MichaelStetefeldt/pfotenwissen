package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasNoClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.ArticleEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Article
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizQuestion
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.Answered
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * Sources under an article and under an explanation. With "Quellen als Links" off nothing there can be tapped; on, a tap
 * opens exactly the address of that link, and only safe ones are offered. Sources and addresses are placeholders
 * (10.1000 is the example prefix of the DOI handbook); the browser is a fake.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ArticleSourcesTest {

    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()

    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            opened += uri
        }
    }

    private val body = ArticleBody(
        summary = listOf("Eins.", "Zwei.", "Drei."),
        sections = listOf(ArticleSection("Worum es geht", "Ein kurzer Text.")),
        tip = "Ein kurzer Tipp.",
        sources = listOf(ONE, TWO, WITHOUT, UNSAFE),
        sourceLinks = mapOf(
            ONE to listOf(SourceLink(URL_ONE)),
            TWO to listOf(SourceLink(URL_TWO_A, "Beispiel & Probe 2019"), SourceLink(URL_TWO_B, "Probe 2021")),
            UNSAFE to listOf(SourceLink("javascript:alert(1)"), SourceLink("http://example.org/a"), SourceLink("https://doi.org@example.com/")),
        ),
    )

    private val article = Article(
        id = "test-quellen", topicId = "hundeerziehung", categoryTitle = "Kapitel", title = "Ein Artikel mit Quellen",
        teaser = "Zum Prüfen der Quellen.", body = body, minutes = 1,
    )

    private val question = QuizQuestion(
        id = "test-q", categoryId = "leine", categoryTitle = "Leine & Spaziergang", text = "Eine Frage?",
        options = listOf("Richtig", "Falsch"), correct = setOf(0), explanation = "Weil.", nuance = null,
        source = ONE, difficulty = 1, tags = emptyList(), sourceLinks = listOf(SourceLink(URL_ONE)),
    )

    /** A row that opens a link, as TalkBack offers it. */
    private val opensInBrowser = SemanticsMatcher("opens in the browser") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == "im Browser öffnen"
    }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        PfotenwissenTheme { CompositionLocalProvider(LocalUriHandler provides browser) { content() } }
    }

    private fun showArticle(sourceLinks: Boolean) {
        show {
            ArticleScreen(
                state = ArticleUiState(loading = false, article = article),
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
                sourceLinks = sourceLinks,
            )
        }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(UNSAFE))
    }

    private fun showExplanation(sourceLinks: Boolean) {
        show {
            QuizScreen(
                state = QuizUiState(
                    loading = false,
                    questions = listOf(question),
                    selected = setOf(0),
                    answered = Answered(correct = true, gaveUp = false),
                    results = listOf(true),
                ),
                onSelect = {}, onCheck = {}, onDontKnow = {}, onNext = {}, onAgain = {}, onClose = {}, onPlayGame = {}, onFocus = {},
                feedbackPrompt = FeedbackPrompt.Answered,
                sourceLinks = sourceLinks,
            )
        }
        compose.onNodeWithText("Quelle: $ONE").performScrollTo()
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun assertNothingToTap(vararg texts: String) {
        compose.onAllNodes(opensInBrowser).assertCountEquals(0)
        compose.onAllNodes(hasText("doi.org", substring = true)).assertCountEquals(0)
        texts.forEach { compose.onNodeWithText(it).assertIsDisplayed().assert(hasNoClickAction()) }
    }

    @Test
    fun articleOffTheSourcesArePlainText() {
        showArticle(sourceLinks = false)
        assertNothingToTap(ONE, TWO, WITHOUT, UNSAFE)
    }

    @Test
    fun articleOnATapOpensExactlyThatAddress() {
        showArticle(sourceLinks = true)
        compose.onAllNodes(opensInBrowser).assertCountEquals(3)

        tap("doi.org")
        assertEquals(listOf(URL_ONE), opened)
        tap("Probe 2021 · www.example.org")
        assertEquals(listOf(URL_ONE, URL_TWO_B), opened)
        tap("Beispiel & Probe 2019 · doi.org")
        assertEquals(listOf(URL_ONE, URL_TWO_B, URL_TWO_A), opened)

        // A source without links, and one with only unsafe ones, stay plain text.
        compose.onNodeWithText(WITHOUT).assert(hasNoClickAction())
        compose.onNodeWithText(UNSAFE).assert(hasNoClickAction())
        compose.onAllNodes(hasText("example.com", substring = true)).assertCountEquals(0)
    }

    @Test
    fun articleTalkBackHearsWhoWhenAndWhere() {
        showArticle(sourceLinks = true)
        val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        compose.onNodeWithText("doi.org").assert(hasContentDescription("Muster 2020, doi.org")).assert(button).assert(opensInBrowser)
        // The label names the work already: not twice.
        compose.onNodeWithText("Beispiel & Probe 2019 · doi.org").assert(hasContentDescription("Beispiel & Probe 2019, doi.org"))
        compose.onNodeWithText("Probe 2021 · www.example.org").assert(hasContentDescription("Probe 2021, www.example.org"))
    }

    @Test
    fun articleLinkRowsAreLargeAndUnderlined() {
        showArticle(sourceLinks = true)
        compose.onNodeWithText("doi.org").assertHeightIsAtLeast(48.dp)
        val text = compose.onNodeWithText("doi.org", useUnmergedTree = true).fetchSemanticsNode()
        val layout = mutableListOf<TextLayoutResult>()
        text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layout)
        assertEquals(TextDecoration.Underline, layout.single().layoutInput.style.textDecoration, "not by colour alone")
    }

    @Test
    fun explanationOffTheSourceIsPlainText() {
        showExplanation(sourceLinks = false)
        assertNothingToTap("Quelle: $ONE")
    }

    @Test
    fun explanationOnATapOpensExactlyThatAddress() {
        showExplanation(sourceLinks = true)
        compose.onAllNodes(opensInBrowser).assertCountEquals(1)
        compose.onNodeWithText("doi.org").assert(hasContentDescription("Muster 2020, doi.org")).assertHeightIsAtLeast(48.dp)
        tap("doi.org")
        assertEquals(listOf(URL_ONE), opened)
        compose.onNodeWithText("Quelle: $ONE").assert(hasNoClickAction())
    }

    @Test
    fun explanationWithoutLinksStaysTextWhenOn() {
        show {
            QuizScreen(
                state = QuizUiState(
                    loading = false,
                    questions = listOf(question.copy(sourceLinks = listOf(SourceLink("http://example.org/a")))),
                    selected = setOf(0),
                    answered = Answered(correct = true, gaveUp = false),
                    results = listOf(true),
                ),
                onSelect = {}, onCheck = {}, onDontKnow = {}, onNext = {}, onAgain = {}, onClose = {}, onPlayGame = {}, onFocus = {},
                feedbackPrompt = FeedbackPrompt.Answered,
                sourceLinks = true,
            )
        }
        compose.onNodeWithText("Quelle: $ONE").performScrollTo()
        compose.onAllNodes(opensInBrowser).assertCountEquals(0)
    }

    /** The route reads the setting, also when it changes while the article is open. */
    @Test
    fun theArticleRouteFollowsTheSetting() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val container = AppContainer(
            context,
            database = AppDatabase.inMemory(context),
            fetcher = object : ContentFetcher {
                override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
            },
            bundled = object : BundledAssets {
                override fun packFiles() = emptyList<String>()
                override fun read(name: String) = ByteArray(0)
            },
        )
        try {
            // As the import stores an article: its links are part of the body.
            runBlocking {
                container.database.articleDao().insertAll(
                    listOf(
                        ArticleEntity(
                            id = article.id, packId = "test", topicId = article.topicId, categoryId = "leine", title = article.title,
                            teaser = article.teaser, body = ContentJson.encodeArticleBody(body), tags = emptyList(), sortOrder = 0, words = 10,
                        ),
                    ),
                )
            }
            compose.setContent {
                PfotenwissenTheme {
                    CompositionLocalProvider(LocalAppContainer provides container, LocalUriHandler provides browser) {
                        ArticleRoute(articleId = article.id, onBack = {}, onComments = {})
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasText(article.title)).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(UNSAFE))
            assertNothingToTap(ONE)

            container.settings.update { it.copy(sourceLinks = true) }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(opensInBrowser).fetchSemanticsNodes().size == 3 }
            tap("doi.org")
            assertEquals(listOf(URL_ONE), opened)

            container.settings.update { it.copy(sourceLinks = false) }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(opensInBrowser).fetchSemanticsNodes().isEmpty() }
            assertEquals(1, opened.size)
        } finally {
            container.database.close()
        }
    }

    private companion object {
        const val ONE = "Muster (2020): Ein Beispieltitel – Beispieljournal"
        const val TWO = "Beispiel & Probe (2019): Erster Titel – Journal A; Probe (2021): Zweiter Titel; mit Semikolon – Journal B"
        const val WITHOUT = "Vorlage (2018): Ein Buch ohne Link – Beispielverlag"
        const val UNSAFE = "Fremd (2022): Nur unsichere Adressen – Beispielverlag"
        const val URL_ONE = "https://doi.org/10.1000/beispiel-1"
        const val URL_TWO_A = "https://doi.org/10.1000/beispiel-2"
        const val URL_TWO_B = "https://www.example.org/merkblatt"
    }
}
