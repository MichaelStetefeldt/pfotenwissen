package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentCounts
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackExercise
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLinkEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.SynonymGroup
import io.github.michaelstetefeldt.pfotenwissen.core.content.contentCounts
import io.github.michaelstetefeldt.pfotenwissen.core.content.sha256Hex
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentImporter
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.contentCounts
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentNews
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizRepository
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The update from 0.11 to 0.12 with real user data (K16), after variant A (K7): the packs stay format 1, so 0.11 also
 * loads Grundwissen v3 and every later version from the official list - and skips their exercises, synonym groups and
 * source links. 0.12 sees that by the counts (see UpdatePlanner.statusFor) and fetches the same version again; user data
 * (progress, read articles, comments, ticks) stays, as with every import. The database migration itself is
 * MigrationTest's.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class UpgradeFrom011Test {

    private class FakeClock(var ms: Long = 1_000_000) : AppClock {
        override fun now() = ms
        override fun today() = 20_000L
    }

    private class Web(val pages: MutableMap<String, ByteArray> = mutableMapOf()) : ContentFetcher {
        override suspend fun fetch(url: String, maxBytes: Int): ByteArray = pages[url] ?: throw ContentFetchException("offline")
    }

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private val clock = FakeClock()
    private val web = Web()
    private val indexUrl = "https://example.org/content/index.json"
    private val topic = "hundeerziehung"
    private val grundwissen = "hundeerziehung-grundwissen"
    private val mythen = "hundeerziehung-mythen"
    private val study = "Muster (2017): Ein Titel – Zeitschrift"
    private val studyLinks = listOf(SourceLink("https://doi.org/10.1000/muster-2017"))
    private val exerciseId = "hund-signale-ue-001"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = AppDatabase.inMemory(context)
    }

    @After
    fun tearDown() = db.close()

    private fun questions(prefix: String, category: String, count: Int) = List(count) { i ->
        PackQuestion("$prefix-mc-${i + 1}", category, "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.", source = study)
    }

    private fun article(id: String, category: String) = PackArticle(
        id = id, category = category, title = "Artikel $id", teaser = "Worum es geht.", summary = listOf("Eins.", "Zwei.", "Drei."),
        sections = listOf(ArticleSection("Abschnitt", "Die Rute zeigt viel.")), sources = listOf(study),
    )

    /** As 0.11 knew it: nothing new. */
    private fun grundwissenV2() = ContentPack(
        id = grundwissen, version = 2, title = "Hundeerziehung – Grundwissen", topic = PackTopic(topic, "Hundeerziehung"),
        categories = listOf(PackCategory("leine", "Leine"), PackCategory("signale", "Signale")),
        questions = questions("hund-leine", "leine", 4) + questions("hund-signale", "signale", 3),
        articles = listOf(article("hund-leine-ar-001", "leine")),
    )

    /** Still format 1: exercises, synonym groups and source links are optional fields. */
    private fun grundwissenV3(extraQuestions: List<PackQuestion> = emptyList()) = grundwissenV2().copy(
        version = 3,
        questions = grundwissenV2().questions + questions("hund-signale-neu", "signale", 2) + extraQuestions,
        articles = listOf(article("hund-leine-ar-001", "leine"), article("hund-signale-ar-001", "signale")),
        exercises = listOf(
            PackExercise(
                exerciseId, "signale", "Platz", goal = "Er legt sich auf das Signal hin.",
                steps = listOf(ExerciseStep("s1", "Locken", "Futter zum Boden.", "Klappt 8 von 10 Mal"), ExerciseStep("s2", "Wort dazu", "Erst das Wort, dann die Hand.")),
                articles = listOf("hund-signale-ar-001"), sources = listOf(study),
            ),
        ),
        synonyms = listOf(SynonymGroup(listOf("Rute", "Schwanz"))),
        sourceLinks = listOf(SourceLinkEntry(study, studyLinks)),
    )

    /** A later content update on the official list. */
    private fun grundwissenV4() = grundwissenV3().let { it.copy(version = 4, questions = it.questions + questions("hund-leine-v4", "leine", 1)) }

    private fun mythenV2(extraQuestions: List<PackQuestion> = emptyList()) = ContentPack(
        id = mythen, version = 2, title = "Mythen & Faktencheck", topic = PackTopic(topic, "Hundeerziehung"),
        categories = listOf(PackCategory("mythen", "Mythen")),
        questions = questions("hund-mythen", "mythen", 3) + extraQuestions,
    )

    private fun mythenV3() = mythenV2().copy(version = 3, synonyms = listOf(SynonymGroup(listOf("Welpe", "Hundebaby"))), sourceLinks = listOf(SourceLinkEntry(study, studyLinks)))

    /** What an app before 0.12 stores of [this]: its parser skips the fields it does not know. */
    private fun ContentPack.asStoredBefore012() = copy(exercises = emptyList(), synonyms = emptyList(), sourceLinks = emptyList())

    private fun bundled(vararg packs: ContentPack) = object : BundledAssets {
        override fun packFiles() = packs.map { "${it.id}.json" }
        override fun read(name: String) = ContentJson.encodePack(packs.single { "${it.id}.json" == name }).encodeToByteArray()
    }

    /** What the 0.11 APK did: its bundled Grundwissen, Mythen from the library, and a user who learned with them. */
    private suspend fun as011Left(mythenPack: ContentPack = mythenV2()) {
        ContentRepository(db, SettingsRepository(context), web, bundled(grundwissenV2()), indexUrl, "$grundwissen:2:alt", clock).ensureReady()
        ContentImporter(db).import(mythenPack, PackOrigin.DOWNLOAD, indexUrl, clock.now())
        val quiz = QuizRepository(db, clock)
        quiz.recordAnswer("hund-leine-mc-1", correct = true)
        quiz.recordAnswer("hund-mythen-mc-1", correct = false)
        ArticleRepository(db, clock).markRead("hund-leine-ar-001")
        CommentRepository(db, clock).add(CommentSubject(CommentTarget.ARTICLE, "hund-leine-ar-001", "Artikel hund-leine-ar-001"), "Gut erklärt.", answerIndex = null)
        assertEquals(1, db.contentDao().pack(grundwissen)?.articleCount)
    }

    private data class UserData(val progress: List<Any>, val reads: List<Any>, val comments: List<String>)

    private suspend fun userData() = UserData(
        progress = listOf("hund-leine-mc-1", "hund-mythen-mc-1").map { assertNotNull(db.progressDao().get(it)) },
        reads = listOf(ArticleRepository(db, clock).observeRead("hund-leine-ar-001").first()),
        comments = CommentRepository(db, clock).observeAll().first().map { "${it.targetId}: ${it.text}" },
    )

    private fun app012(vararg packs: ContentPack = arrayOf(grundwissenV3()), key: String = "$grundwissen:3:neu") =
        ContentRepository(db, SettingsRepository(context), web, bundled(*packs), indexUrl, key, clock)

    private fun ContentRepository.statuses(): Map<String, PackStatus> =
        assertIs<UpdateState.Done>(updateState.value).offers.associate { it.entry.id to it.status }

    /** The links a question of the round has, as the explanation shows them. */
    private suspend fun linksOf(questionId: String) =
        QuizRepository(db, clock).buildRound(topic, SessionMode.LEARN, Focus(), null, size = 30, seed = 1).single { it.id == questionId }.sourceLinks

    @Test
    fun theFirstStartOf012BringsVersion3AndKeepsEverything() = runTest {
        as011Left()
        val before = userData()
        val mythenBefore = assertNotNull(db.contentDao().pack(mythen))
        val v3 = grundwissenV3()
        assertTrue(PackValidator.validate(v3).let { it.isValid && it.warnings.isEmpty() }, PackValidator.validate(v3).toString())

        clock.ms += 60_000
        app012().ensureReady()

        val pack = assertNotNull(db.contentDao().pack(grundwissen))
        assertEquals(3, pack.version)
        assertEquals(PackOrigin.BUNDLED, pack.origin)
        assertEquals(listOf(9, 2, 1, 1, 1), listOf(pack.questionCount, pack.articleCount, pack.exerciseCount, pack.synonymCount, pack.sourceLinkCount))
        assertEquals(9 + 3, db.questionDao().count())
        assertEquals(1, db.synonymDao().observeForTopic(topic).first().size, "the synonym groups are there")
        val round = QuizRepository(db, clock).buildRound(topic, SessionMode.LEARN, Focus(), "signale", size = 10, seed = 1)
        assertTrue(round.isNotEmpty() && round.all { it.sourceLinks == studyLinks }, round.toString())
        val exercises = ExerciseRepository(db, clock, indexUrl)
        assertEquals(listOf("Platz"), exercises.observeGroups(topic).first().flatMap { it.exercises }.map { it.title })
        assertEquals(listOf("hund-signale-ar-001"), exercises.observeExercise(exerciseId).first()?.articles?.map { it.id })

        assertEquals(before, userData(), "progress, read articles and comments are the same")
        assertEquals(mythenBefore, db.contentDao().pack(mythen), "Mythen is untouched")
        assertEquals(3, db.questionDao().forTopic(topic).count { it.packId == mythen })
        assertEquals("$grundwissen:3:neu", SettingsRepository(context).current.bundledCheckedKey, "the next start does nothing")

        // The library offers Mythen v3 as an update like any other.
        publish(grundwissenV3(), mythenV3())
        val offers = app012().checkForUpdates().offers.associateBy { it.entry.id }
        assertEquals(PackStatus.UPDATE_AVAILABLE, offers.getValue(mythen).status)
        assertEquals(PackStatus.INSTALLED, offers.getValue(grundwissen).status)
        assertTrue(app012().install(offers.getValue(mythen)).isSuccess)
        assertEquals(3, db.contentDao().pack(mythen)?.version)
        assertEquals(before, userData(), "also after the Mythen update")
    }

    /**
     * Variant A, case 1: 0.11 loaded Grundwissen v3 from the official list without its exercises, synonym groups and
     * source links (origin DOWNLOAD, the new counts 0). The first start of 0.12 imports the bundled v3 again, complete,
     * and keeps everything the user did.
     */
    @Test
    fun version3ThatAnAppBefore012LoadedIsImportedAgainComplete() = runTest {
        as011Left()
        ContentImporter(db).import(grundwissenV3().asStoredBefore012(), PackOrigin.DOWNLOAD, indexUrl, clock.now())
        val before = userData()
        val mythenBefore = assertNotNull(db.contentDao().pack(mythen))
        val stored = assertNotNull(db.contentDao().pack(grundwissen))
        assertEquals(3 to PackOrigin.DOWNLOAD, stored.version to stored.origin)
        assertEquals(ContentCounts(articles = 2), stored.contentCounts, "0.11 stored the articles, the rest stays at 0")
        assertTrue(ExerciseRepository(db, clock, indexUrl).observeGroups(topic).first().isEmpty())
        assertTrue(linksOf("hund-signale-mc-1").isEmpty())

        clock.ms += 60_000
        app012().ensureReady()

        val pack = assertNotNull(db.contentDao().pack(grundwissen))
        assertEquals(3 to PackOrigin.BUNDLED, pack.version to pack.origin, "the same version once more, from the APK")
        assertEquals(clock.ms, pack.installedAt)
        assertEquals(grundwissenV3().contentCounts, pack.contentCounts, "the counts of the pack: nothing is fetched again")
        assertEquals(listOf("Platz"), ExerciseRepository(db, clock, indexUrl).observeGroups(topic).first().flatMap { it.exercises }.map { it.title })
        assertEquals(1, db.synonymDao().observeForTopic(topic).first().size)
        assertEquals(studyLinks, linksOf("hund-signale-mc-1"))
        assertEquals(mapOf(study to studyLinks), assertNotNull(ArticleRepository(db, clock).observeArticle("hund-leine-ar-001").first()).body.sourceLinks)

        assertEquals(before, userData(), "progress, read articles and comments are the same")
        assertEquals(mythenBefore, db.contentDao().pack(mythen), "Mythen is untouched")
        assertEquals("$grundwissen:3:neu", SettingsRepository(context).current.bundledCheckedKey)

        // The next start leaves it alone, and the official list has nothing more for it.
        clock.ms += 60_000
        app012().ensureReady()
        assertEquals(pack, db.contentDao().pack(grundwissen))
        publish(grundwissenV3(), mythenV2())
        val app = app012()
        assertTrue(app.checkForUpdates().actionable.isEmpty(), app.updateState.value.toString())
        assertEquals(mapOf(grundwissen to PackStatus.INSTALLED, mythen to PackStatus.INSTALLED), app.statuses())
    }

    /**
     * Variant A, case 2: 0.11 loaded Mythen v3 and a later Grundwissen v4 from the official list, both without the new
     * fields. The 0.12 APK still brings Grundwissen v3, which never replaces the newer v4. So the daily check offers each
     * at the version installed as an update, the start page announces both, and after its update each is installed -
     * also at the next check.
     */
    @Test
    fun theSameVersionIsAnUpdateUntilItHasWhatAnAppBefore012LeftOut() = runTest {
        as011Left(mythenPack = mythenV3().asStoredBefore012())
        ContentImporter(db).import(grundwissenV4().asStoredBefore012(), PackOrigin.DOWNLOAD, indexUrl, clock.now())
        val before = userData()

        val app = app012()
        app.ensureReady()
        assertEquals(4 to ContentCounts(articles = 2), db.contentDao().pack(grundwissen)?.let { it.version to it.contentCounts }, "the bundled v3 never replaces v4")

        publish(grundwissenV4(), mythenV3())
        clock.ms += 2 * DAY_MS
        app.autoCheckIfDue()
        val done = assertIs<UpdateState.Done>(app.updateState.value)
        assertEquals(mapOf(grundwissen to PackStatus.UPDATE_AVAILABLE, mythen to PackStatus.UPDATE_AVAILABLE), app.statuses(), "the daily check")
        assertTrue(done.offers.all { it.installedVersion == it.entry.version && it.completesInstalled }, done.offers.toString())
        assertEquals(
            listOf(
                ContentNews(grundwissen, 4, "Hundeerziehung – Grundwissen", isUpdate = true, completesInstalled = true),
                ContentNews(mythen, 3, "Mythen & Faktencheck", isUpdate = true, completesInstalled = true),
            ),
            app.news.first(),
            "the start page announces both",
        )

        // "Aktualisieren" for Grundwissen. Mythen still lacks its links: it stays an update, on the start page too.
        assertTrue(app.install(done.offers.single { it.entry.id == grundwissen }).isSuccess)
        assertEquals(grundwissenV4().contentCounts, db.contentDao().pack(grundwissen)?.contentCounts)
        assertEquals(mapOf(grundwissen to PackStatus.INSTALLED, mythen to PackStatus.UPDATE_AVAILABLE), app.statuses())
        assertEquals(listOf(mythen), app.news.first().map { it.packId })
        val exercises = ExerciseRepository(db, clock, indexUrl)
        exercises.setStepDone(exerciseId, "s1", true)

        // "Aktualisieren" for Mythen: its synonym group and links come in, the tick in Grundwissen stays.
        assertTrue(app.install(done.offers.single { it.entry.id == mythen }).isSuccess)
        val mythenPack = assertNotNull(db.contentDao().pack(mythen))
        assertEquals(3 to mythenV3().contentCounts, mythenPack.version to mythenPack.contentCounts)
        assertEquals(mapOf(grundwissen to PackStatus.INSTALLED, mythen to PackStatus.INSTALLED), app.statuses())
        assertTrue(app.news.first().isEmpty())
        assertEquals(studyLinks, linksOf("hund-mythen-mc-1"))
        assertEquals(2, db.synonymDao().observeForTopic(topic).first().size, "a group of each pack")

        // The counts are the same now: the next check offers nothing again.
        val again = app.checkForUpdates()
        assertTrue(again.actionable.isEmpty(), again.offers.toString())
        assertEquals(setOf("s1"), exercises.observeDoneSteps(exerciseId).first())
        assertEquals(before, userData(), "progress, read articles and comments are the same")
    }

    /**
     * "Ausblenden" in 0.11 hid Mythen v3 on the start page (removing it there stores the same), and the user loaded it
     * from the library all the same, without what 0.11 leaves out. 0.12 still announces the completion: that was never
     * shown. Hiding the completion hides only that; the next version is announced again.
     */
    @Test
    fun aVersionHiddenBefore012DoesNotHideWhatThatAppLeftOut() = runTest {
        as011Left(mythenPack = mythenV3().asStoredBefore012())
        SettingsRepository(context).update { it.withDismissedContent(mapOf(mythen to 3)) }
        publish(grundwissenV3(), mythenV3())

        val app = app012()
        app.ensureReady()
        app.checkForUpdates()
        assertEquals(mapOf(grundwissen to PackStatus.INSTALLED, mythen to PackStatus.UPDATE_AVAILABLE), app.statuses())
        val news = app.news.first()
        assertEquals(listOf(ContentNews(mythen, 3, "Mythen & Faktencheck", isUpdate = true, completesInstalled = true)), news)

        // "Ausblenden" for the completion: gone from the start page, also after a restart; the library still has it.
        app.dismissNews(news)
        assertTrue(app.news.first().isEmpty())
        val restarted = app012()
        restarted.checkForUpdates()
        assertTrue(restarted.news.first().isEmpty())
        assertEquals(PackStatus.UPDATE_AVAILABLE, restarted.statuses().getValue(mythen))

        // A later version is a regular update, announced as usual - and loaded, nothing is announced any more.
        publish(grundwissenV3(), mythenV3().copy(version = 4))
        val v4 = restarted.checkForUpdates().offers.single { it.entry.id == mythen }
        assertEquals(listOf(ContentNews(mythen, 4, "Mythen & Faktencheck", isUpdate = true)), restarted.news.first())
        assertTrue(restarted.install(v4).isSuccess)
        assertEquals(4 to mythenV3().contentCounts, db.contentDao().pack(mythen)?.let { it.version to it.contentCounts })
        assertTrue(restarted.news.first().isEmpty())
    }

    /**
     * An id that moves packs (K14): Mythen v2 still owns a question the new Grundwissen brings. The import of v3 is refused
     * as a whole, the app stays at v2 with everything the user did, and tries again at the next start. Once Mythen is
     * updated without that id, v3 comes in.
     */
    @Test
    fun anIdOwnedByMythenV2KeepsVersion2UntilMythenLetsGoOfIt() = runTest {
        val moved = questions("hund-signale-alt", "signale", 1).single()
        as011Left(mythenV2(extraQuestions = listOf(moved.copy(category = "mythen"))))
        val before = userData()
        val mythenBefore = assertNotNull(db.contentDao().pack(mythen))
        val v3 = grundwissenV3(extraQuestions = listOf(moved))

        app012(v3).ensureReady()
        assertEquals(2, db.contentDao().pack(grundwissen)?.version, "nothing of v3 was written")
        assertEquals(0, db.contentDao().pack(grundwissen)?.exerciseCount)
        assertTrue(ExerciseRepository(db, clock, indexUrl).observeGroups(topic).first().isEmpty())
        assertEquals(mythen, db.questionDao().byIds(listOf(moved.id)).single().packId)
        assertEquals(mythenBefore, db.contentDao().pack(mythen))
        assertEquals(before, userData())
        assertEquals("$grundwissen:2:alt", SettingsRepository(context).current.bundledCheckedKey, "not stored: the next start tries again")

        app012(v3).ensureReady()
        assertEquals(2, db.contentDao().pack(grundwissen)?.version, "the same at the next start")

        // The user updates Mythen from the library; that version no longer has the id.
        ContentImporter(db).import(mythenV2().copy(version = 3), PackOrigin.DOWNLOAD, indexUrl, clock.now())
        app012(v3).ensureReady()
        assertEquals(3, db.contentDao().pack(grundwissen)?.version)
        assertEquals(1, db.contentDao().pack(grundwissen)?.exerciseCount)
        assertEquals(grundwissen, db.questionDao().byIds(listOf(moved.id)).single().packId)
        assertEquals("$grundwissen:3:neu", SettingsRepository(context).current.bundledCheckedKey)
        assertEquals(before, userData(), "progress, read articles and comments are the same")
    }

    /** Puts [packs] on the official source, with index entries like `tools/build_index.py` writes them. */
    private fun publish(vararg packs: ContentPack) {
        val base = indexUrl.substringBeforeLast('/')
        val entries = packs.map { p ->
            val bytes = ContentJson.encodePack(p).encodeToByteArray()
            web.pages["$base/packs/${p.id}.json"] = bytes
            IndexEntry(
                p.id, p.topic.id, p.title, version = p.version, file = "packs/${p.id}.json", sha256 = sha256Hex(bytes), size = bytes.size.toLong(),
                questions = p.questions.size, gameItems = p.games.size, articles = p.articles.size, exercises = p.exercises.size,
                synonyms = p.synonyms.size, sourceLinks = p.sourceLinks.size, format = p.format,
            )
        }
        web.pages[indexUrl] = ContentJson.encodeIndex(ContentIndex(name = "Pfotenwissen", packs = entries)).encodeToByteArray()
    }

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
