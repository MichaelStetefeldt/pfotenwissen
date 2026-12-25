package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.data.content.AndroidBundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The article search over the real bundled content, imported as on a fresh install. The queries are what people
 * type or say; the expected articles were looked up in content/packs.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BundledSearchTest {

    private object Offline : ContentFetcher {
        override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
    }

    @Test
    fun realQuestionsFindTheRightArticles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assumeTrue("Dieser Build enthält keine mitgelieferten Pakete.", AndroidBundledAssets(context.assets).packFiles().isNotEmpty())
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

            fun top(query: String) = index.search(query).hits.take(3).map { it.articleId }
            fun assertAmongFirst(query: String, why: String, matches: (String) -> Boolean) =
                assertTrue(top(query).any(matches), "„$query“ – $why: ${top(query)}")

            assertAmongFirst("zieht an der Leine", "a leash article") { it.startsWith("hund-leine-ar-") }
            assertAmongFirst("Mein Hund zieht an der Leine, was kann ich tun?", "spoken, a leash article") { it.startsWith("hund-leine-ar-") }
            assertAmongFirst("Gewitter", "an article from the stress chapter") { it.startsWith("hund-stress-ar-") }
            assertAmongFirst("Leinenfürigkeit", "misspelled, still a leash article") { it.startsWith("hund-leine-ar-") }
            assertAmongFirst("welpe beisst", "the puppy article about biting") { it == "hund-welpen-ar-003" }
            assertAmongFirst("Mein Welpe beißt", "the same, spoken") { it == "hund-welpen-ar-003" }
            assertAmongFirst("Hund hat Angst vor Silvester", "noise anxiety and New Year's Eve") { it == "hund-stress-ar-005" }
            assertAmongFirst("Rueckruf", "recall, typed without umlaut") { it == "hund-signale-ar-004" }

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
        } finally {
            db.close()
        }
    }
}
