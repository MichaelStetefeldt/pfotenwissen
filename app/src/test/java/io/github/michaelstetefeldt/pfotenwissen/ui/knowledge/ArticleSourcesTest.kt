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
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SourceList
import io.github.michaelstetefeldt.pfotenwissen.ui.components.isWorkName
import io.github.michaelstetefeldt.pfotenwissen.ui.components.plainLabel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.shownLinks
import io.github.michaelstetefeldt.pfotenwissen.ui.components.worksOf
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.Answered
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.quiz.QuizUiState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.text.Bidi
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Sources under an article and under an explanation. With "Quellen als Links" off nothing there can be tapped; on, a tap
 * opens exactly the address of that link, and only safe ones are offered. What a link row shows and says comes from
 * shownLinks: no label can disguise its host, and TalkBack hears the work of each link. Sources and addresses are
 * placeholders (10.1000 is the example prefix of the DOI handbook); the browser is a fake.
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

    /** [text] in the order the screen shows it, left to right; java.text.Bidi follows the Unicode bidi algorithm. */
    private fun onScreen(text: String): String {
        val bidi = Bidi(text, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
        val levels = ByteArray(bidi.runCount) { bidi.getRunLevel(it).toByte() }
        val runs = Array<Any>(bidi.runCount) {
            val run = text.substring(bidi.getRunStart(it), bidi.getRunLimit(it))
            if (levels[it] % 2 == 1) run.reversed() else run
        }
        Bidi.reorderVisually(levels, 0, runs, 0, runs.size)
        return runs.joinToString("").filterNot { it.category == CharCategory.FORMAT }
    }

    /** A link row with a label: the label in its own bidi isolate, then the host. */
    private fun labeled(label: String, host: String) = "\u2068$label\u2069 · $host"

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
        tap(labeled("Probe 2021", "www.example.org"))
        assertEquals(listOf(URL_ONE, URL_TWO_B), opened)
        tap(labeled("Beispiel & Probe 2019", "doi.org"))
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
        compose.onNodeWithText(labeled("Beispiel & Probe 2019", "doi.org")).assert(hasContentDescription("Beispiel & Probe 2019, doi.org"))
        compose.onNodeWithText(labeled("Probe 2021", "www.example.org")).assert(hasContentDescription("Probe 2021, www.example.org"))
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

    /** A pack from elsewhere hides U+202E in a label: on screen the host after it would read "www.example.org". */
    @Test
    fun aLabelCannotTurnTheHostAround() {
        val source = "Ziv (2017): Ein Beispieltitel – Beispieljournal"
        show { SourceList(listOf(source), mapOf(source to listOf(SourceLink("https://gro.elpmaxe.www/a", "Ziv 2017 \u202E"))), enabled = true) }
        compose.onNodeWithText(labeled("Ziv 2017", "gro.elpmaxe.www")).assertIsDisplayed().assert(hasContentDescription("Ziv 2017, gro.elpmaxe.www"))
        compose.onAllNodes(hasText("\u202E", substring = true)).assertCountEquals(0)
        compose.onNodeWithText(labeled("Ziv 2017", "gro.elpmaxe.www")).performClick()
        assertEquals(listOf("https://gro.elpmaxe.www/a"), opened)
    }

    /** Whatever a label holds, the screen shows the real host last, as it is (java.text.Bidi as the reference). */
    @Test
    fun theHostStaysAsItIsAfterAnyLabel() {
        // The reference itself: without cleaning, the override turns the host around.
        assertEquals("Ziv 2017 www.example.org ·", onScreen("Ziv 2017 \u202E · gro.elpmaxe.www").trim())
        // Right-to-left letters alone would put the host first and part of the label after it.
        assertEquals("www.example.com · \u05D1 doi.org \u05D0", onScreen("\u05D0 doi.org \u05D1 · www.example.com"))

        val labels = listOf(
            "Ziv 2017 \u202E", // RIGHT-TO-LEFT OVERRIDE
            "\u202DZiv 2017", // LEFT-TO-RIGHT OVERRIDE
            "\u202BZiv\u202C 2017", // RIGHT-TO-LEFT EMBEDDING, POP DIRECTIONAL FORMATTING
            "Ziv\u2069\u202E 2017", // an early POP DIRECTIONAL ISOLATE, then an override
            "\u2067Ziv 2017", // RIGHT-TO-LEFT ISOLATE, never closed
            "\u05D0 doi.org \u05D1", // Hebrew around a host-like text
            "\u0627\u0644\u0645\u0631\u062C\u0639 \u0661\u0662", // Arabic with Arabic-Indic digits
            "\uD83A\uDD00 2017", // Adlam, right to left beyond the BMP
            "Ziv\u2029 2017\n", // paragraph and line breaks
            "Ziv\u200F\u061C 2017", // RIGHT-TO-LEFT MARK, ARABIC LETTER MARK
        )
        val hosts = listOf("gro.elpmaxe.www", "1.example.org", "10.0.0.1.example.org")
        for (label in labels) for (host in hosts) {
            val shown = shownLinks("Ziv (2017): Titel", listOf(SourceLink("https://$host/a", label))).single()
            // A label that is no plain name of a work is left out, and the host stands alone.
            val screen = onScreen(shown.text)
            assertTrue(screen == host || screen.endsWith(" · $host"), "label ${label.map { "%04X".format(it.code) }}, host $host: $screen")
            assertTrue(shown.description.endsWith(", $host"), shown.description)
        }
        assertEquals("Ziv 2017", plainLabel(" Ziv\u2029 \u202E2017\n"))
        assertEquals("", plainLabel("\u202E\u2066 \u200B"))
    }

    /**
     * A pack from elsewhere gives its link a label that looks like the row of an official link ("Muster 2020 · doi.org"
     * before its real host) or like an address. Such a label is left out: the row shows the real host alone, and TalkBack
     * names the work from the source text.
     */
    @Test
    fun aLabelCannotPoseAsAHost() {
        val fakes = listOf(
            "Muster 2020 · doi.org",
            "https://doi.org/10.1000/182",
            "doi:10.1000/182",
            "doi.org",
            "Muster 2020 • doi",
            "doi\u2024org", // ONE DOT LEADER
            "doi\uA4F8org", // LISU LETTER TONE MYA TI, a dot
            "Muster 2020 \u1427 doi", // CANADIAN SYLLABICS FINAL MIDDLE DOT
            "doi\u0660org", // ARABIC-INDIC DIGIT ZERO, a dot as well
            "doi\uA78Forg", // LATIN LETTER SINOLOGICAL DOT, a middle dot
            "doi\u2092org", // LATIN SUBSCRIPT SMALL LETTER O
            "Muster 2020 | doi",
            "\u05D0 doi \u05D1",
            "doi. org", // a full stop other than the one of "et al."
            "Muster et al.org",
            "Muster et al. doi.org",
            "Muster 2020 – doi.org",
        )
        for (label in fakes) {
            val shown = shownLinks(ONE, listOf(SourceLink(URL_FAKE, label))).single()
            assertEquals("evil.example", shown.text, label)
            assertEquals("Muster 2020, evil.example", shown.description, label)
        }

        show { SourceList(listOf(ONE), mapOf(ONE to listOf(SourceLink(URL_FAKE, fakes.first()))), enabled = true) }
        compose.onNodeWithText("evil.example").assertIsDisplayed().assert(hasContentDescription("Muster 2020, evil.example"))
        compose.onAllNodes(hasText("doi.org", substring = true)).assertCountEquals(0)
        compose.onNodeWithText("evil.example").performClick()
        assertEquals(listOf(URL_FAKE), opened)
    }

    /** Plain names of works stay, as the official packs have them (all labels of sources/links.json, December 2026). */
    @Test
    fun plainNamesOfWorksStayBeforeTheHost() {
        val official = listOf(
            "Bekoff 1995", "Bradshaw 2009", "Byosiere 2016", "Cools 2008", "Faragó 2010", "Farhoody 2018", "Feuerbacher & Wynne 2014",
            "Feuerbacher & Wynne 2015", "Feuerbacher 2022", "McGreevy 2018", "Pedretti 2023", "Riemer 2018", "Schilder 2014", "TVT 2026",
            "Wells 2001",
        )
        val others = listOf("Ziv (2017)", "Volltext", "O’Hara 2019", "O'Hara 2019", "Smith-Jones, Ładoń 2020", "Gácsi & Topál 2005", "Straße 2000")
        // As works are cited: "et al." and a range of years.
        val cited = listOf("Hiby et al. 2004", "Hiby et al., 2004", "Riemer et al.", "Feuerbacher & Wynne 2014–2015")
        for (name in official + others + cited) assertTrue(isWorkName(name), name)
        for (name in official + others + cited) {
            assertEquals(labeled(name, "doi.org"), shownLinks(ONE, listOf(SourceLink(URL_ONE, name))).single().text, name)
        }
        // A letter written as a base letter and an accent counts as that letter.
        assertEquals(labeled("Faragó 2010", "doi.org"), shownLinks(ONE, listOf(SourceLink(URL_ONE, "Farago\u0301 2010"))).single().text)
    }

    /**
     * A text that names more works than it has links (a book without a DOI, W-6): each link carries its work as the
     * label, and the label stays, with "et al." too. Left out, the row would say "doi.org" alone, and TalkBack would name
     * every work of the text for it.
     */
    @Test
    fun fewerLinksThanWorksKeepTheirLabels() {
        val four = "Muster, Probe & Vorlage (2004): Erster Titel – Journal A; Beispiel & Probe (2014): Zweiter Titel – Journal B; " +
            "Beispiel & Probe (2015): Dritter Titel – Journal B; Vorlage (2018): Ein Buch ohne DOI – Beispielverlag"
        assertEquals(4, worksOf(four).size)
        val shown = shownLinks(four, listOf(SourceLink(URL_ONE, "Muster et al. 2004"), SourceLink(URL_TWO_A, "Beispiel & Probe 2014–2015")))
        assertEquals(
            listOf(
                labeled("Muster et al. 2004", "doi.org") to "Muster et al. 2004, doi.org",
                labeled("Beispiel & Probe 2014–2015", "doi.org") to "Beispiel & Probe 2014–2015, doi.org",
            ),
            shown.map { it.text to it.description },
        )
    }

    /** Who and when, for TalkBack: every branch of shownLinks and worksOf. */
    @Test
    fun eachLinkIsAnnouncedWithItsWork() {
        fun said(source: String, vararg links: SourceLink) = shownLinks(source, links.toList()).map { it.text to it.description }

        // Works by author and year, at the start or after "; ". A semicolon in a title starts no work.
        assertEquals(listOf("Ziv 2017"), worksOf("Ziv (2017): The effects of using aversive training methods in dogs – J. Vet. Behav."))
        assertEquals(listOf("TVT 2026", "Wells 2001a"), worksOf("TVT (2026): Merkblatt Nr. 1; Wells (2001a): Dogs; cats and more"))
        assertEquals(listOf("Chiandetti et al. 2016"), worksOf("Chiandetti et al. (2016): Can clicker training (2015) help? – AABS"))
        assertEquals(emptyList(), worksOf("Tierärztliche Vereinigung für Tierschutz: Merkblatt Nr. 1"))

        val two = "TVT (2026): Merkblatt zum Hund; Wells (2001): Dogs and their owners"
        val tvt = "https://www.tierschutz-tvt.de/merkblatt"
        val doi = "https://doi.org/10.1000/beispiel-1"
        // Labels name their works, whatever the order of the links.
        assertEquals(
            listOf(labeled("Wells 2001", "doi.org") to "Wells 2001, doi.org", labeled("TVT 2026", "www.tierschutz-tvt.de") to "TVT 2026, www.tierschutz-tvt.de"),
            said(two, SourceLink(doi, "Wells 2001"), SourceLink(tvt, "TVT 2026")),
        )
        // Without labels, the links go by the order of the works.
        assertEquals(listOf("www.tierschutz-tvt.de" to "TVT 2026, www.tierschutz-tvt.de", "doi.org" to "Wells 2001, doi.org"), said(two, SourceLink(tvt), SourceLink(doi)))
        // One link for two works, without a label: both.
        assertEquals(listOf("doi.org" to "TVT 2026 und Wells 2001, doi.org"), said(two, SourceLink(doi)))
        // No author and year: the text up to the colon.
        assertEquals(
            listOf("www.tierschutz-tvt.de" to "Tierärztliche Vereinigung für Tierschutz, www.tierschutz-tvt.de"),
            said("Tierärztliche Vereinigung für Tierschutz: Merkblatt Nr. 1", SourceLink(tvt)),
        )
        // No author and year, with a label: the label.
        assertEquals(listOf(labeled("TVT", "www.tierschutz-tvt.de") to "TVT, www.tierschutz-tvt.de"), said("Tierärztliche Vereinigung für Tierschutz: Merkblatt", SourceLink(tvt, "TVT")))

        val one = "Ziv (2017): The effects of using aversive training methods in dogs – J. Vet. Behav."
        // One work: each link is about it, a label that names something else comes after it.
        assertEquals(
            listOf("doi.org" to "Ziv 2017, doi.org", labeled("Volltext", "www.example.org") to "Ziv 2017, Volltext, www.example.org"),
            said(one, SourceLink(doi), SourceLink("https://www.example.org/ziv.pdf", "Volltext")),
        )
        // The same work in another spelling is not said twice.
        assertEquals(listOf(labeled("Ziv (2017)", "doi.org") to "Ziv (2017), doi.org"), said(one, SourceLink(doi, " Ziv (2017) ")))
        // A label that is just the host shows nothing new.
        assertEquals(listOf("doi.org" to "Ziv 2017, doi.org"), said(one, SourceLink(doi, "DOI.org")))
        // Unsafe links are left out, the others keep their place among the works.
        assertEquals(listOf("doi.org" to "Wells 2001, doi.org"), said(two, SourceLink("http://www.tierschutz-tvt.de/merkblatt"), SourceLink(doi)))
        assertEquals(emptyList(), shownLinks(one, null))
        assertEquals(emptyList(), shownLinks(one, emptyList()))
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

        /** A link of a pack from elsewhere: where it really leads (example domain, nothing is opened). */
        const val URL_FAKE = "https://evil.example/x"
    }
}
