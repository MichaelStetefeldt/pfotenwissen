package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLinkEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.contentCounts
import io.github.michaelstetefeldt.pfotenwissen.core.content.sha256Hex
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentImporter
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.contentCounts
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SettingsRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * A foreign source whose index counts more than its pack holds - here the links of "sourceLinks" instead of its
 * entries. The same version then stays on offer as a completion ("Ergänzung zu Version 1"). "Ergänzen" must not import
 * the same pack again and again: it says why and leaves the copy as it is. A completion that does bring something, and
 * a real update, still go through.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CompletionLoopTest {

    private class FakeClock(var ms: Long = 1_000_000) : AppClock {
        override fun now() = ms
        override fun today() = 20_000L
    }

    private class Web(val pages: MutableMap<String, ByteArray> = mutableMapOf()) : ContentFetcher {
        val requests = mutableListOf<String>()
        override suspend fun fetch(url: String, maxBytes: Int): ByteArray {
            requests += url
            return pages[url] ?: throw ContentFetchException("offline")
        }
    }

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private val clock = FakeClock()
    private val web = Web()
    private val official = "https://example.org/content/index.json"
    private val foreign = "https://hundeschule.example.net/pakete/index.json"
    private val packId = "hundeschule-plaene"
    private val source = "Hundeschule Musterstadt (2024): Rückruf-Skript"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = AppDatabase.inMemory(context)
    }

    @After
    fun tearDown() = db.close()

    private val none = object : BundledAssets {
        override fun packFiles() = emptyList<String>()
        override fun read(name: String) = throw IllegalStateException(name)
    }

    /** One source with two links: one entry in "sourceLinks", but two links. */
    private fun pack(version: Int = 1) = ContentPack(
        id = packId, version = version, title = "Pläne der Hundeschule", topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(PackCategory("signale", "Signale")),
        questions = List(3) { i -> PackQuestion("hs-q-$i", "signale", "Frage $i?", listOf("A$i", "B$i"), listOf(0), "Weil.", source = source) },
        articles = listOf(PackArticle("hs-a-1", "signale", "Artikel", sections = listOf(ArticleSection("A", "B.")), sources = listOf(source))),
        sourceLinks = listOf(SourceLinkEntry(source, listOf(SourceLink("https://example.net/teil-a", "Teil A"), SourceLink("https://example.net/teil-b", "Teil B")))),
    )

    /** The index of the foreign source counts the links (2), not the entries of "sourceLinks" (1). */
    private fun publish(p: ContentPack) {
        val bytes = ContentJson.encodePack(p).encodeToByteArray()
        web.pages["${foreign.substringBeforeLast('/')}/packs/${p.id}.json"] = bytes
        val entry = IndexEntry(
            p.id, p.topic.id, p.title, version = p.version, file = "packs/${p.id}.json", sha256 = sha256Hex(bytes), size = bytes.size.toLong(),
            questions = p.questions.size, articles = p.articles.size, sourceLinks = 2,
        )
        web.pages[foreign] = ContentJson.encodeIndex(ContentIndex(name = "Hundeschule", packs = listOf(entry))).encodeToByteArray()
    }

    private suspend fun content(): ContentRepository =
        ContentRepository(db, SettingsRepository(context), web, none, official, "", clock).also { it.ensureReady() }

    private fun downloads() = web.requests.count { it.endsWith("$packId.json") }

    @Test
    fun aCompletionThatBringsNothingIsNotImportedAgain() = runTest {
        val content = content()
        publish(pack())
        assertTrue(content.addSource(foreign).isSuccess)
        val offer = content.checkForUpdates().offers.single()
        assertEquals(PackStatus.NEW, offer.status)
        assertEquals("Pläne der Hundeschule", content.install(offer).getOrThrow())
        val installed = assertNotNull(db.contentDao().pack(packId))
        assertEquals(pack().contentCounts, installed.contentCounts, "the lengths of the pack, as always")
        ArticleRepository(db, clock).markRead("hs-a-1")

        // The index still counts more than the copy has: a completion, at the next check too.
        val completion = content.checkForUpdates().offers.single()
        assertTrue(completion.completesInstalled, completion.toString())
        clock.ms += 60_000
        val result = content.install(completion)
        assertEquals(ContentRepository.NOTHING_TO_COMPLETE, result.exceptionOrNull()?.message, result.toString())
        assertEquals(installed, db.contentDao().pack(packId), "not imported again: the same copy, from the same time")
        assertEquals(2, downloads(), "the pack is fetched to look, but not imported")
        assertTrue(ArticleRepository(db, clock).observeRead("hs-a-1").first())
        // The offer itself stays: the app cannot know that its copy is complete (only that this file brings nothing).
        assertTrue((content.updateState.value as UpdateState.Done).offers.single().completesInstalled)
        assertTrue(content.install(completion).isFailure, "and again")
        assertEquals(installed, db.contentDao().pack(packId))
    }

    /** An app before 0.12 left out the links: the first completion brings them, the next one would bring nothing. */
    @Test
    fun aCompletionThatBringsSomethingIsImportedOnce() = runTest {
        ContentImporter(db).import(pack().copy(sourceLinks = emptyList()), PackOrigin.DOWNLOAD, foreign, clock.now())
        val content = content()
        publish(pack())
        assertTrue(content.addSource(foreign).isSuccess)
        val first = content.checkForUpdates().offers.single()
        assertTrue(first.completesInstalled)
        clock.ms += 60_000
        assertTrue(content.install(first).isSuccess)
        val completed = assertNotNull(db.contentDao().pack(packId))
        assertEquals(1 to clock.ms, completed.sourceLinkCount to completed.installedAt, "imported: the links are there")

        val again = content.checkForUpdates().offers.single()
        assertTrue(again.completesInstalled, "the index still counts 2")
        clock.ms += 60_000
        assertEquals(ContentRepository.NOTHING_TO_COMPLETE, content.install(again).exceptionOrNull()?.message)
        assertEquals(completed, db.contentDao().pack(packId))
    }

    /** Only completions are checked: a new version from the same source is installed, whatever it counts. */
    @Test
    fun aNewVersionOfTheSameSourceStillGoesThrough() = runTest {
        val content = content()
        publish(pack())
        assertTrue(content.addSource(foreign).isSuccess)
        assertTrue(content.install(content.checkForUpdates().offers.single()).isSuccess)

        publish(pack(version = 2))
        val update = content.checkForUpdates().offers.single()
        assertEquals(PackStatus.UPDATE_AVAILABLE to false, update.status to update.completesInstalled)
        assertTrue(content.install(update).isSuccess)
        assertEquals(2, db.contentDao().pack(packId)?.version)
    }
}
