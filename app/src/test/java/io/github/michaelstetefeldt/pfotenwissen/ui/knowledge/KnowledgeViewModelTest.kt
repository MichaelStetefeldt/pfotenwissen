package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** What the search hands to the "Wissen" page, and that it survives Android ending the app in the background. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class KnowledgeViewModelTest {

    private lateinit var container: AppContainer

    /** Main thread of the ViewModels; its clock only moves when a test says so. */
    private val main = UnconfinedTestDispatcher()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun pack(articles: List<PackArticle>) = ContentPack(
        id = "test",
        version = 1,
        title = "Testpaket",
        topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(PackCategory("leine", "Leine & Spaziergang"), PackCategory("welpen", "Welpen & Junghunde")),
        questions = List(4) { i -> PackQuestion("test-q-$i", "leine", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.") },
        articles = articles,
    )

    private fun containerWith(pack: ContentPack) = AppContainer(
        context,
        database = AppDatabase.inMemory(context),
        fetcher = object : ContentFetcher {
            override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
        },
        bundled = object : BundledAssets {
            override fun packFiles() = listOf("test.json")
            override fun read(name: String) = ContentJson.encodePack(pack).encodeToByteArray()
        },
    ).also { runBlocking { it.content.ensureReady() } }

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        container = containerWith(
            pack(
                listOf(
                    PackArticle(
                        id = "test-leine", category = "leine", title = "Warum Hunde an der Leine ziehen", teaser = "Ziehen lohnt sich.",
                        summary = listOf("Eins.", "Zwei.", "Drei."),
                        sections = listOf(ArticleSection("Worum es geht", "Strafft sich die Leine, lernt dein Hund: Ziehen bringt mich ans Ziel.")),
                    ),
                    PackArticle(
                        id = "test-welpe", category = "welpen", title = "Beißhemmung und Welpengruppe", teaser = "Warum Welpen zwicken.",
                        summary = listOf("Eins.", "Zwei.", "Drei."),
                        sections = listOf(ArticleSection("Worum es geht", List(400) { "Welpen" }.joinToString(" "))),
                    ),
                ),
            ),
        )
    }

    @After
    fun tearDown() {
        container.database.close()
        Dispatchers.resetMain()
    }

    private fun KnowledgeViewModel.results(): List<KnowledgeHit> = runBlocking {
        withTimeout(10_000) { assertIs<KnowledgeSearch.Results>(state.first { it.search is KnowledgeSearch.Results }.search).hits }
    }

    private fun KnowledgeViewModel.search(): KnowledgeSearch = runBlocking { withTimeout(10_000) { state.first { !it.loading }.search } }

    /** What Android keeps: the saved values, copied as they would be into and out of a Bundle. */
    private fun SavedStateHandle.afterProcessDeath() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    @Test
    fun aHitCarriesChapterReadingTimeAndReadState() {
        runBlocking { container.articles.markRead("test-welpe") }
        val vm = KnowledgeViewModel(container, SavedStateHandle())
        vm.setQuery("welpe")
        val hit = vm.results().single()
        assertEquals("test-welpe", hit.article.id)
        assertEquals("Welpen & Junghunde", hit.chapterTitle)
        assertTrue(hit.article.read)
        assertEquals(2, hit.article.minutes, "about 400 words")
        assertEquals("Welpengruppe", hit.article.title.substring(hit.titleMatches.single().start, hit.titleMatches.single().end))
    }

    @Test
    fun theQuerySurvivesAndroidEndingTheApp() {
        val saved = SavedStateHandle()
        val first = KnowledgeViewModel(container, saved)
        first.setQuery("Leine")
        assertEquals(listOf("test-leine"), first.results().map { it.article.id })

        val second = KnowledgeViewModel(container, saved.afterProcessDeath())
        assertEquals("Leine", second.state.value.query, "known before the first search, so the field can show it")
        assertEquals(listOf("test-leine"), second.results().map { it.article.id })
    }

    @Test
    fun withoutQueryOrWordThereIsNoSearch() {
        val vm = KnowledgeViewModel(container, SavedStateHandle())
        assertEquals(KnowledgeSearch.Off, vm.search())
        vm.setQuery("   ")
        // Waits for this query: the state still holds the one before for a moment.
        assertEquals(KnowledgeSearch.Off, runBlocking { withTimeout(10_000) { vm.state.first { it.query == "   " }.search } })
        vm.setQuery("was kann ich tun?")
        assertEquals(KnowledgeSearch.NeedsWord, runBlocking { withTimeout(10_000) { vm.state.first { it.query == "was kann ich tun?" }.search } })
        vm.setQuery(List(100) { "Leine" }.joinToString(" "))
        val long = runBlocking { withTimeout(10_000) { vm.state.first { it.query.startsWith("Leine Leine") }.query } }
        assertEquals(KnowledgeViewModel.MAX_QUERY_LENGTH, long.length, "a very long query is cut")
    }

    /** The actual problem often comes last in a spoken question: its end is searched for, too. */
    @Test
    fun theEndOfALongSpokenQuestionCounts() {
        val question = "Hallo, ich habe eine Frage zu meinem Hund, er ist drei Jahre alt und ein Mischling aus dem Tierheim, " +
            "wir haben ihn seit einem halben Jahr, und wenn wir spazieren gehen und ein anderer Hund kommt, dann bellt er und zieht an der Leine"
        assertTrue(question.length > 200, "${question.length} characters")
        val vm = KnowledgeViewModel(container, SavedStateHandle())
        vm.setQuery(question)
        val hit = vm.results().first()
        assertEquals(question, vm.state.value.query, "nothing is cut")
        assertEquals("test-leine", hit.article.id)
        val bold = hit.titleMatches.map { hit.article.title.substring(it.start, it.end) }
        assertTrue("Leine" in bold && "ziehen" in bold, bold.toString())
    }

    /**
     * Back from an article (or another tab) after more than 5 seconds: the page shows the hits right away instead of
     * the loading circle - the index of all article texts is kept, not built again.
     */
    @Test
    fun theIndexIsKeptWhileThePageIsAwayInsteadOfBeingBuiltAgain() {
        // Many long articles, so that building the index takes much longer than reading the chapters.
        val articles = List(120) { a ->
            PackArticle(
                id = "big-$a", category = "leine", title = if (a == 0) "Warum Hunde an der Leine ziehen" else "Thema $a", teaser = "Kurz gesagt.",
                summary = listOf("Eins.", "Zwei.", "Drei."),
                sections = List(6) { s -> ArticleSection("Abschnitt $s", List(250) { w -> "Begriff${(a * 31 + s * 7 + w) % 500}" }.joinToString(" ")) },
            )
        }
        val big = containerWith(pack(articles))
        try {
            val vm = KnowledgeViewModel(big, SavedStateHandle())
            vm.setQuery("Leine")
            assertEquals(listOf("big-0"), vm.results().map { it.article.id })

            // Nobody looks at the page any more: after 5 seconds its state stops following the database.
            main.scheduler.advanceTimeBy(6_000)
            main.scheduler.runCurrent()
            runBlocking { big.articles.markRead("big-0") }

            // Back again: already the first state that knows of the article just read has the hits.
            val back = runBlocking {
                withTimeout(10_000) { vm.state.first { s -> s.chapters.any { c -> c.articles.any { it.id == "big-0" && it.read } } } }
            }
            assertIs<KnowledgeSearch.Results>(back.search, "no loading circle on the way back")
        } finally {
            big.database.close()
        }
    }
}
