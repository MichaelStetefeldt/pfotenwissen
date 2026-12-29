package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.search.ArticleSearchIndex
import io.github.michaelstetefeldt.pfotenwissen.data.content.AndroidBundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The article search over the real bundled content, imported as on a fresh install. The queries are what people
 * type or say; the expected articles were looked up in content/packs. The index is the one the app searches: built by
 * ArticleRepository.observeSearchIndex from Room, with the synonym groups of the packs.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BundledSearchTest {

    private object Offline : ContentFetcher {
        override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
    }

    /** The search index of the bundled topic and its articles in the order of the chapter list. */
    private class Bundled(val index: ArticleSearchIndex, val listed: List<String>) {
        fun top(query: String) = index.search(query).hits.take(3).map { it.articleId }

        fun assertAmongFirst(query: String, why: String, matches: (String) -> Boolean) =
            assertTrue(top(query).any(matches), "„$query“ – $why: ${top(query)}")
    }

    /** Imports the bundled packs into a fresh database, as on a fresh install, and runs [test] on what the app searches. */
    private fun withBundled(test: (Bundled) -> Unit): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // content/index.json marks the packs every build ships; without them there is nothing to test, which is an error.
        assertTrue(AndroidBundledAssets(context.assets).packFiles().isNotEmpty(), "Dieser Build enthält keine mitgelieferten Pakete.")
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val db = AppDatabase.inMemory(context)
        try {
            val container = AppContainer(context, database = db, fetcher = Offline)
            container.content.ensureReady()
            val topic = container.content.topics.first().single()
            val chapters = container.articles.observeChapters(topic.id).first()
            val listed = chapters.flatMap { it.articles }.map { it.id }
            val index = container.articles.observeSearchIndex(topic.id).first()
            assertEquals(listed.size, index.size, "every bundled article can be found")
            test(Bundled(index, listed))
        } finally {
            db.close()
        }
    }

    @Test
    fun realQuestionsFindTheRightArticles() = withBundled { bundled ->
        val index = bundled.index
        val listed = bundled.listed
        bundled.assertAmongFirst("zieht an der Leine", "a leash article") { it.startsWith("hund-leine-ar-") }
        bundled.assertAmongFirst("Mein Hund zieht an der Leine, was kann ich tun?", "spoken, a leash article") { it.startsWith("hund-leine-ar-") }
        bundled.assertAmongFirst("Gewitter", "an article from the stress chapter") { it.startsWith("hund-stress-ar-") }
        bundled.assertAmongFirst("welpe beisst", "the puppy article about biting") { it == "hund-welpen-ar-003" }
        bundled.assertAmongFirst("Mein Welpe beißt", "the same, spoken") { it == "hund-welpen-ar-003" }
        bundled.assertAmongFirst("Hund hat Angst vor Silvester", "noise anxiety and New Year's Eve") { it == "hund-stress-ar-005" }
        bundled.assertAmongFirst("Rueckruf", "recall, typed without umlaut") { it == "hund-signale-ar-004" }

        // Everyday words the articles do not use, found through the thesaurus of the packs, which only reaches the
        // index through Room (observeSearchIndex). Without it „Hund pöbelt“ finds no leash article at all, and
        // „Schwanz eingezogen“ still has the tail article on place 3, but not as „auch gesucht: Rute“.
        bundled.assertAmongFirst("Schwanz eingezogen", "the tail, „Rute“ in the articles") { it == "hund-koerpersprache-ar-002" }
        bundled.assertAmongFirst("Hund pöbelt", "barking and lunging at the leash, „Leinenreaktivität“") { it == "hund-problemverhalten-ar-004" }
        val tail = index.search("Schwanz eingezogen").alsoSearched
        assertTrue("Rute" in tail, "„Schwanz eingezogen“ also searches for „Rute“: $tail")

        // Equal scores keep the order of the chapter list.
        val leash = index.search("Leine").hits
        for ((a, b) in leash.zipWithNext()) {
            if (a.matchedWords == b.matchedWords && a.score == b.score) {
                assertTrue(listed.indexOf(a.articleId) < listed.indexOf(b.articleId), "${a.articleId} before ${b.articleId}")
            }
        }
        // Snippets are short and their highlights fit.
        for (hit in leash) {
            assertTrue(hit.snippet.length <= 170, "${hit.articleId}: ${hit.snippet}")
            for (range in hit.snippetMatches) assertTrue(range.start >= 0 && range.end <= hit.snippet.length && range.start < range.end)
        }
    }

    /**
     * „Leinenfürigkeit“, one letter missing, is still about walking on a loose leash. With the v3 packs the search takes it
     * for „Leinenführigkeit“, which the teaser of „Lockere Leine üben“ starts with; „Lernen durch Zuschauen“ has it too, in
     * one sentence („Für Rückruf, Leinenführigkeit oder Verhaltensprobleme fehlen Studien.“). „Lockere Leine üben“ comes
     * first, with the thesaurus and without it. Like that word spelled right, it also searches for what the thesaurus of
     * the packs has for it, a little weaker: „leinenführig“ and „Leinentraining“. With the v2 packs no article had the
     * word, and the search went on to „Leinen“.
     */
    @Test
    fun aMisspelledWordForLooseLeashWalkingStillFindsALeashArticle() = withBundled { bundled ->
        bundled.assertAmongFirst("Leinenfürigkeit", "misspelled, still a leash article") { it.startsWith("hund-leine-ar-") }
        val also = bundled.index.search("Leinenfürigkeit").alsoSearched
        assertTrue("Leinentraining" in also, "„Leinenfürigkeit“ also searches for „Leinentraining“: $also")
    }
}
