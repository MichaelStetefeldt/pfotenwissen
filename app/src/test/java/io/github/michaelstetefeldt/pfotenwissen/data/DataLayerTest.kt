package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeSet
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackGames
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.sha256Hex
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentNews
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.GameRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SettingsRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Database, import, download and learning logic working together (Robolectric + in-memory Room). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DataLayerTest {

    private class FakeClock(var day: Long = 20_000, var ms: Long = 1_000_000) : AppClock {
        override fun now() = ms
        override fun today() = day
    }

    private class FakeBundled(private val files: Map<String, ByteArray>) : BundledAssets {
        override fun packFiles() = files.keys.toList()
        override fun read(name: String) = files.getValue(name)
    }

    private class FakeWeb(val pages: MutableMap<String, ByteArray> = mutableMapOf()) : ContentFetcher {
        val requests = mutableListOf<String>()

        /** Runs while a request is "on the wire" - lets a test act like a user tapping meanwhile. */
        var duringFetch: suspend (String) -> Unit = {}

        override suspend fun fetch(url: String, maxBytes: Int): ByteArray {
            requests += url
            duringFetch(url)
            val page = pages[url] ?: throw ContentFetchException("Nicht gefunden (404).")
            if (page.size > maxBytes) throw ContentFetchException("Datei zu groß.")
            return page
        }
    }

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private val clock = FakeClock()
    private val web = FakeWeb()

    private val indexUrl = "https://example.org/content/index.json"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = AppDatabase.inMemory(context)
        settings = SettingsRepository(context)
    }

    @After
    fun tearDown() = db.close()

    private fun pack(id: String, version: Int = 1, questions: Int = 12, category: String = "grund") = ContentPack(
        id = id,
        version = version,
        title = "Paket $id",
        topic = PackTopic("hundeerziehung", "Hundeerziehung", icon = "🐕"),
        tags = mapOf("leine" to "Leine", "rueckruf" to "Rückruf"),
        categories = listOf(PackCategory(category, "Kapitel $category")),
        questions = List(questions) { i ->
            PackQuestion(
                id = "$id-q-$i",
                category = category,
                question = "Frage $i?",
                answers = listOf("A$i", "B$i", "C$i"),
                correct = listOf(i % 3),
                explanation = "Weil.",
                difficulty = 1 + i % 3,
                tags = listOf(if (i % 2 == 0) "leine" else "rueckruf"),
            )
        },
        games = PackGames(
            truefalse = List(8) { TrueFalseItem("$id-tf-$it", category, "Aussage $it", it % 2 == 0, "Erklärung", listOf("leine")) },
            categorize = listOf(
                CategorizeSet(
                    "$id-ka-1",
                    category,
                    "Sortieren",
                    listOf("Ja", "Nein"),
                    List(6) { CategorizeEntry("Eintrag $it", it % 2) },
                    tags = listOf("rueckruf"),
                ),
            ),
        ),
    )

    private fun bytes(p: ContentPack) = ContentJson.encodePack(p).encodeToByteArray()

    private fun repo(
        bundled: Map<String, ByteArray> = mapOf("basis.json" to bytes(pack("basis"))),
        key: String = "basis:1",
    ) = ContentRepository(
        db = db,
        settings = settings,
        fetcher = web,
        bundled = FakeBundled(bundled),
        defaultIndexUrl = indexUrl,
        bundledContentKey = key,
        clock = clock,
    )

    private fun publish(vararg packs: ContentPack, tamper: Boolean = false) = publishTo(indexUrl, *packs, tamper = tamper)

    private fun publishTo(
        index: String,
        vararg packs: ContentPack,
        tamper: Boolean = false,
        entry: (IndexEntry) -> IndexEntry = { it },
    ) {
        val base = index.substringBeforeLast('/')
        val entries = packs.map { p ->
            val b = bytes(p)
            // Tampering keeps the size, so only the checksum can notice it.
            web.pages["$base/packs/${p.id}.json"] = if (tamper) b.copyOf().also { it[it.size / 2] = '#'.code.toByte() } else b
            entry(
                IndexEntry(p.id, p.topic.id, p.title, version = p.version, file = "packs/${p.id}.json", sha256 = sha256Hex(b), size = b.size.toLong(), questions = p.questions.size),
            )
        }
        web.pages[index] = ContentJson.encodeIndex(ContentIndex(name = "Quelle ${base.substringAfter("://")}", packs = entries)).encodeToByteArray()
    }

    @Test
    fun bundledPacksAreImportedOnceAndAreNotRemovable() = runTest {
        val content = repo()
        content.ensureReady()
        assertEquals(12, db.questionDao().count())
        assertEquals(PackOrigin.BUNDLED, db.contentDao().pack("basis")?.origin)
        assertEquals(1, db.contentDao().sources().size, "default source registered")

        content.ensureReady() // second start: nothing to do
        assertEquals(12, db.questionDao().count())
        assertTrue(runCatching { content.uninstall("basis") }.isFailure)
    }

    @Test
    fun updateCheckOffersNewAndUpdatedPacksAndInstallsThem() = runTest {
        val content = repo()
        content.ensureReady()
        publish(pack("basis", version = 2, questions = 14), pack("mythen", category = "mythen"))

        val done = content.checkForUpdates()
        assertTrue(done.errors.isEmpty(), done.errors.toString())
        val byId = done.offers.associateBy { it.entry.id }
        assertEquals(PackStatus.UPDATE_AVAILABLE, byId.getValue("basis").status)
        assertEquals(PackStatus.NEW, byId.getValue("mythen").status)

        assertTrue(content.install(byId.getValue("mythen")).isSuccess)
        assertTrue(content.install(byId.getValue("basis")).isSuccess)
        assertEquals(26, db.questionDao().count())
        assertEquals(2, db.contentDao().pack("basis")?.version)
        val after = (content.updateState.value as io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState.Done)
        assertTrue(after.actionable.isEmpty(), "offers refreshed after install")

        // Downloaded packs can be removed again; the topic stays because the bundled pack remains.
        content.uninstall("mythen")
        assertNull(db.contentDao().pack("mythen"))
        assertEquals(1, db.contentDao().topics().size)
    }

    @Test
    fun tamperedDownloadIsRejected() = runTest {
        val content = repo()
        content.ensureReady()
        publish(pack("mythen", category = "mythen"), tamper = true)
        val offer = content.checkForUpdates().offers.single()
        val result = content.install(offer)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("Prüfsumme"))
        assertNull(db.contentDao().pack("mythen"))
    }

    @Test
    fun offlineCheckReportsErrorWithoutCrashing() = runTest {
        val content = repo()
        content.ensureReady()
        val done = content.checkForUpdates()
        assertTrue(done.offers.isEmpty())
        assertEquals(1, done.errors.size)
        assertNotNull(db.contentDao().source(indexUrl)?.lastError)
    }

    @Test
    fun invalidFileImportIsRejected() = runTest {
        val content = repo()
        content.ensureReady()
        assertTrue(content.importFile("{ kein json".encodeToByteArray()).isFailure)
        val broken = pack("kaputt").let { it.copy(questions = it.questions.map { q -> q.copy(correct = listOf(7)) }) }
        val result = content.importFile(bytes(broken))
        assertTrue(result.isFailure)
        assertNull(db.contentDao().pack("kaputt"))
        assertTrue(content.importFile(bytes(pack("datei", category = "extra"))).isSuccess)
        assertEquals(PackOrigin.FILE, db.contentDao().pack("datei")?.origin)
    }

    @Test
    fun wrongAnswersBecomeDueAndCountForTheWeek() = runTest {
        repo().ensureReady()
        val quiz = QuizRepository(db, clock)
        val round = quiz.buildRound("hundeerziehung", SessionMode.LEARN, Focus(), null, size = 5, seed = 1)
        assertEquals(5, round.size)
        round.forEachIndexed { i, q -> quiz.recordAnswer(q.id, correct = i != 0) }

        assertEquals(1, quiz.observeDueCount("hundeerziehung", Focus()).first(), "the wrong one is due today")
        val review = quiz.buildRound("hundeerziehung", SessionMode.REVIEW, Focus(), null, size = 5, seed = 2)
        assertEquals(listOf(round[0].id), review.map { it.id })

        val week = quiz.observeWeeks(kotlinx.coroutines.flow.flowOf(4), 1).first().single()
        assertEquals(1, week.activeCount, "5 answers make the day count")
        assertEquals(5, quiz.observeBoxStats("hundeerziehung").first().answered)

        // Correct answers moved to compartment 2 (due in 2 days), the wrong one stays due.
        clock.day += 1
        assertEquals(1, quiz.observeDueCount("hundeerziehung", Focus()).first())
        clock.day += 1
        assertEquals(5, quiz.observeDueCount("hundeerziehung", Focus()).first())
    }

    @Test
    fun focusFiltersRoundsAndGamesFallBack() = runTest {
        repo().ensureReady()
        val quiz = QuizRepository(db, clock)
        val focus = Focus(tags = setOf("leine"))
        val round = quiz.buildRound("hundeerziehung", SessionMode.LEARN, focus, null, size = 20, seed = 3)
        assertEquals(6, round.size)
        assertTrue(round.all { "leine" in it.tags })

        val games = GameRepository(db, quiz, clock)
        val tf = games.load("hundeerziehung", GameContentKind.TRUE_FALSE, focus, minItems = 6)
        assertTrue(tf!!.focusApplied)
        val sort = games.load("hundeerziehung", GameContentKind.CATEGORIZE, focus, minItems = 1)
        assertFalse(sort!!.focusApplied, "no categorize set with that tag: falls back to everything")
        assertEquals(1, (sort.content as GameContent.Categorize).sets.size)

        assertTrue(games.record("blitz", 5, 10, 1000) == false, "first result is no 'new best'")
        assertTrue(games.record("blitz", 7, 10, 1000))
        assertEquals(7, games.best("blitz")?.score)
        // Sets differ in size, so a best is the better share, not the higher raw score.
        assertFalse(games.record("baskets", 7, 10, 1000))
        assertTrue(games.record("baskets", 6, 6, 1000), "all 6 of 6 beats 7 of 10")
        assertFalse(games.record("baskets", 8, 10, 1000), "8 of 10 is no new best after a perfect round")
        assertEquals("6 von 6", games.best("baskets")?.label)
        val week = quiz.observeWeeks(kotlinx.coroutines.flow.flowOf(4), 1).first().single()
        assertEquals(1, week.activeCount, "a game also makes the day count")
    }

    @Test
    fun packsCannotTakeOverIdsOfOtherPacks() = runTest {
        val content = repo()
        content.ensureReady()
        val copy = pack("basis").copy(id = "kopie", title = "Kopie") // same item ids as the bundled pack
        val result = content.importFile(bytes(copy))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("gehören"), result.exceptionOrNull()!!.message)
        assertNull(db.contentDao().pack("kopie"))
        assertEquals(12, db.questionDao().forTopic("hundeerziehung").count { it.packId == "basis" })
        assertEquals(12, db.questionDao().count())
    }

    @Test
    fun installedPacksAreOnlyUpdatedFromTheirOwnSource() = runTest {
        val content = repo()
        content.ensureReady()
        val forkUrl = "https://fork.example.net/index.json"
        publishTo(forkUrl, pack("basis", version = 5, questions = 3), pack("extra", category = "extra"))
        assertTrue(content.addSource(forkUrl).isSuccess)

        // Only the fork offers "basis": a bundled pack must not be replaced from there.
        var offers = content.checkForUpdates().offers.associateBy { it.entry.id }
        assertNull(offers["basis"], "bundled pack is not offered from another source")
        assertEquals(PackStatus.NEW, offers.getValue("extra").status)

        // The official source offers a smaller update - that one counts.
        publish(pack("basis", version = 2, questions = 14))
        offers = content.checkForUpdates().offers.associateBy { it.entry.id }
        assertEquals(indexUrl, offers.getValue("basis").sourceUrl)
        assertEquals(2, offers.getValue("basis").entry.version)
        assertTrue(content.install(offers.getValue("basis")).isSuccess)
        assertEquals(14, db.questionDao().count())
    }

    @Test
    fun downloadsNeedChecksumAndMatchingSize() = runTest {
        val content = repo()
        content.ensureReady()
        publishTo(indexUrl, pack("ohne", category = "x"), entry = { it.copy(sha256 = null) })
        val noChecksum = content.checkForUpdates().offers.single()
        val r1 = content.install(noChecksum)
        assertTrue(r1.isFailure)
        assertTrue(r1.exceptionOrNull()!!.message!!.contains("Prüfsumme"))

        publishTo(indexUrl, pack("ohne", category = "x"), entry = { it.copy(size = it.size!! + 10) })
        val wrongSize = content.checkForUpdates().offers.single()
        val r2 = content.install(wrongSize)
        assertTrue(r2.isFailure)
        assertTrue(r2.exceptionOrNull()!!.message!!.contains("Größe"), r2.exceptionOrNull()!!.message)
        assertNull(db.contentDao().pack("ohne"))
    }

    @Test
    fun changedBundledContentIsImportedAgainEvenWithTheSameVersion() = runTest {
        repo().ensureReady()
        assertEquals(12, db.questionDao().count())
        // Same key (same APK): nothing happens, even if the files were different.
        repo(bundled = mapOf("basis.json" to bytes(pack("basis", questions = 14)))).ensureReady()
        assertEquals(12, db.questionDao().count())
        // New APK with other bundled content but the same pack version (typical for local builds).
        repo(bundled = mapOf("basis.json" to bytes(pack("basis", questions = 14))), key = "basis:1:neu").ensureReady()
        assertEquals(14, db.questionDao().count())
    }

    @Test
    fun cancelledCheckDoesNotLeaveTheLibraryStuck() = runTest {
        val content = repo()
        content.ensureReady()
        publish(pack("mythen", category = "mythen"))
        web.duringFetch = { throw kotlinx.coroutines.CancellationException("Bildschirm verlassen") }
        assertTrue(runCatching { content.checkForUpdates() }.isFailure)
        assertEquals(io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState.Idle, content.updateState.value)
    }

    @Test
    fun aRunningCheckDoesNotUndoSourceChanges() = runTest {
        val content = repo()
        content.ensureReady()
        val slowUrl = "https://slow.example.net/index.json"
        publishTo(slowUrl, pack("extra", category = "extra"))
        assertTrue(content.addSource(slowUrl).isSuccess)
        val goneUrl = "https://gone.example.net/index.json"
        publishTo(goneUrl, pack("noch", category = "noch"))
        assertTrue(content.addSource(goneUrl).isSuccess)

        // While the official index loads, the user switches one source off and deletes the other.
        web.duringFetch = { url ->
            if (url == indexUrl) {
                content.setSourceEnabled(db.contentDao().source(slowUrl)!!, false)
                content.removeSource(goneUrl)
            }
        }
        content.checkForUpdates()
        assertEquals(false, db.contentDao().source(slowUrl)?.enabled, "stays switched off")
        assertNull(db.contentDao().source(goneUrl), "stays deleted")
        assertFalse(slowUrl in web.requests.drop(2), "switched-off source is not fetched any more")
    }

    @Test
    fun aSinglePackFileIsNotAcceptedAsSource() = runTest {
        val content = repo()
        content.ensureReady()
        val packUrl = "https://example.org/content/packs/mythen.json"
        web.pages[packUrl] = bytes(pack("mythen", category = "mythen"))
        val result = content.addSource(packUrl)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("Paketliste"))
        assertNull(db.contentDao().source(packUrl))
    }

    @Test
    fun switchingAllSourcesOffIsReported() = runTest {
        val content = repo()
        content.ensureReady()
        content.setSourceEnabled(db.contentDao().source(indexUrl)!!, false)
        val done = content.checkForUpdates()
        assertTrue(done.noSourceEnabled)
        assertTrue(web.requests.isEmpty())
    }

    @Test
    fun movingAPackToAnotherTopicRemovesTheEmptyOldTopic() = runTest {
        val content = repo()
        content.ensureReady()
        val v1 = pack("katzen", category = "spiel").copy(topic = PackTopic("katze", "Katze", icon = "🐈"))
        assertTrue(content.importFile(bytes(v1)).isSuccess)
        val v2 = v1.copy(version = 2, topic = PackTopic("katzen", "Katzen", icon = "🐈"))
        assertTrue(content.importFile(bytes(v2)).isSuccess)
        assertEquals(listOf("hundeerziehung", "katzen"), db.contentDao().topics().map { it.id }.sorted())
        assertTrue(db.contentDao().categories("katze").isEmpty())
    }

    @Test
    fun newContentIsAnnouncedUntilHiddenAndOnlySomethingNewBringsItBack() = runTest {
        val content = repo()
        content.ensureReady()
        assertTrue(content.news.first().isEmpty(), "nothing checked yet")
        publish(pack("basis"), pack("mythen", category = "mythen"))
        content.checkForUpdates()
        assertEquals(listOf(ContentNews("mythen", 1, "Paket mythen", isUpdate = false)), content.news.first())

        // Hidden: the next daily check finds the same and stays quiet - also after a restart.
        content.dismissNews(content.news.first())
        assertTrue(content.news.first().isEmpty())
        content.checkForUpdates()
        assertTrue(content.news.first().isEmpty())
        assertEquals(mapOf("mythen" to 1), SettingsRepository(context).current.dismissedContent)

        publish(pack("basis", version = 2), pack("mythen", category = "mythen"))
        content.checkForUpdates()
        assertEquals(listOf(ContentNews("basis", 2, "Paket basis", isUpdate = true)), content.news.first(), "an update is new")

        publish(pack("basis", version = 2), pack("mythen", version = 2, category = "mythen"))
        val offers = content.checkForUpdates().offers.associateBy { it.entry.id }
        assertEquals(setOf("basis", "mythen"), content.news.first().map { it.packId }.toSet(), "a higher version is new again")

        // Installed: no news any more. Removed again on purpose: not announced as new right afterwards.
        assertTrue(content.install(offers.getValue("mythen")).isSuccess)
        assertEquals(listOf("basis"), content.news.first().map { it.packId })
        content.uninstall("mythen")
        assertEquals(PackStatus.NEW, (content.updateState.value as UpdateState.Done).offers.single { it.entry.id == "mythen" }.status)
        assertEquals(listOf("basis"), content.news.first().map { it.packId })
        assertEquals(mapOf("mythen" to 2), settings.current.dismissedContent)
    }

    @Test
    fun aPackRemovedWhileAnUpdateWaitsIsNotAnnouncedAsNewRightAfterwards() = runTest {
        val content = repo()
        content.ensureReady()
        publish(pack("basis"), pack("mythen", category = "mythen"))
        assertTrue(content.install(content.checkForUpdates().offers.single { it.entry.id == "mythen" }).isSuccess)
        publish(pack("basis"), pack("mythen", version = 2, category = "mythen"))
        content.checkForUpdates()
        assertEquals(listOf(ContentNews("mythen", 2, "Paket mythen", isUpdate = true)), content.news.first())

        // Removed before updating: version 2 is now offered as a new pack - but must not be announced as one.
        content.uninstall("mythen")
        assertEquals(PackStatus.NEW, (content.updateState.value as UpdateState.Done).offers.single { it.entry.id == "mythen" }.status)
        assertTrue(content.news.first().isEmpty(), content.news.first().toString())
        assertEquals(mapOf("mythen" to 2), settings.current.dismissedContent)

        publish(pack("basis"), pack("mythen", version = 3, category = "mythen"))
        content.checkForUpdates()
        assertEquals(listOf(ContentNews("mythen", 3, "Paket mythen", isUpdate = false)), content.news.first(), "something really new")
    }

    @Test
    fun sizeLimitsAreReadable() {
        assertEquals("512 KB", io.github.michaelstetefeldt.pfotenwissen.data.content.formatBytes(512L * 1024))
        assertEquals("10 MB", io.github.michaelstetefeldt.pfotenwissen.data.content.formatBytes(10L * 1024 * 1024))
    }
}
