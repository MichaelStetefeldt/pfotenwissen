package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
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
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SettingsRepository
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
 * The update from 0.11 to 0.12 with real user data (K16): 0.11 left Grundwissen v2 from the APK and Mythen v2 from the
 * library, both format 1, with progress, read articles and a comment. The 0.12 APK brings Grundwissen v3 in format 2,
 * with exercises, synonym groups and links. The database migration itself is MigrationTest's.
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

    /** As 0.11 knew it: format 1, nothing new. */
    private fun grundwissenV2() = ContentPack(
        id = grundwissen, version = 2, title = "Hundeerziehung – Grundwissen", topic = PackTopic(topic, "Hundeerziehung"),
        categories = listOf(PackCategory("leine", "Leine"), PackCategory("signale", "Signale")),
        questions = questions("hund-leine", "leine", 4) + questions("hund-signale", "signale", 3),
        articles = listOf(article("hund-leine-ar-001", "leine")),
    )

    private fun grundwissenV3(extraQuestions: List<PackQuestion> = emptyList()) = grundwissenV2().copy(
        format = 2, version = 3,
        questions = grundwissenV2().questions + questions("hund-signale-neu", "signale", 2) + extraQuestions,
        articles = listOf(article("hund-leine-ar-001", "leine"), article("hund-signale-ar-001", "signale")),
        exercises = listOf(
            PackExercise(
                "hund-signale-ue-001", "signale", "Platz", goal = "Er legt sich auf das Signal hin.",
                steps = listOf(ExerciseStep("s1", "Locken", "Futter zum Boden.", "Klappt 8 von 10 Mal"), ExerciseStep("s2", "Wort dazu", "Erst das Wort, dann die Hand.")),
                articles = listOf("hund-signale-ar-001"), sources = listOf(study),
            ),
        ),
        synonyms = listOf(SynonymGroup(listOf("Rute", "Schwanz"))),
        sourceLinks = listOf(SourceLinkEntry(study, listOf(SourceLink("https://doi.org/10.1000/muster-2017")))),
    )

    private fun mythenV2(extraQuestions: List<PackQuestion> = emptyList()) = ContentPack(
        id = mythen, version = 2, title = "Mythen & Faktencheck", topic = PackTopic(topic, "Hundeerziehung"),
        categories = listOf(PackCategory("mythen", "Mythen")),
        questions = questions("hund-mythen", "mythen", 3) + extraQuestions,
    )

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
        assertEquals(listOf(9, 2, 1), listOf(pack.questionCount, pack.articleCount, pack.exerciseCount))
        assertEquals(9 + 3, db.questionDao().count())
        assertEquals(1, db.synonymDao().observeForTopic(topic).first().size, "the synonym groups are there")
        val round = QuizRepository(db, clock).buildRound(topic, SessionMode.LEARN, Focus(), "signale", size = 10, seed = 1)
        assertTrue(round.isNotEmpty() && round.all { it.sourceLinks.single().url == "https://doi.org/10.1000/muster-2017" }, round.toString())
        val exercises = ExerciseRepository(db, clock)
        assertEquals(listOf("Platz"), exercises.observeGroups(topic).first().flatMap { it.exercises }.map { it.title })
        assertEquals(listOf("hund-signale-ar-001"), exercises.observeExercise("hund-signale-ue-001").first()?.articles?.map { it.id })

        assertEquals(before, userData(), "progress, read articles and comments are the same")
        assertEquals(mythenBefore, db.contentDao().pack(mythen), "Mythen is untouched")
        assertEquals(3, db.questionDao().forTopic(topic).count { it.packId == mythen })
        assertEquals("$grundwissen:3:neu", SettingsRepository(context).current.bundledCheckedKey, "the next start does nothing")

        // The library offers Mythen v3 (format 2) as an update: 0.12 reads the format, 0.11 showed it as incompatible.
        val mythenV3 = mythenV2().copy(format = 2, version = 3, sourceLinks = listOf(SourceLinkEntry(study, listOf(SourceLink("https://doi.org/10.1000/muster-2017")))))
        publish(grundwissenV3(), mythenV3)
        val offers = app012().checkForUpdates().offers.associateBy { it.entry.id }
        assertEquals(PackStatus.UPDATE_AVAILABLE, offers.getValue(mythen).status)
        assertEquals(PackStatus.INSTALLED, offers.getValue(grundwissen).status)
        assertTrue(app012().install(offers.getValue(mythen)).isSuccess)
        assertEquals(3, db.contentDao().pack(mythen)?.version)
        assertEquals(before, userData(), "also after the Mythen update")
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
        assertTrue(ExerciseRepository(db, clock).observeGroups(topic).first().isEmpty())
        assertEquals(mythen, db.questionDao().byIds(listOf(moved.id)).single().packId)
        assertEquals(mythenBefore, db.contentDao().pack(mythen))
        assertEquals(before, userData())
        assertEquals("$grundwissen:2:alt", SettingsRepository(context).current.bundledCheckedKey, "not stored: the next start tries again")

        app012(v3).ensureReady()
        assertEquals(2, db.contentDao().pack(grundwissen)?.version, "the same at the next start")

        // The user updates Mythen from the library; that version no longer has the id.
        ContentImporter(db).import(mythenV2().copy(format = 2, version = 3), PackOrigin.DOWNLOAD, indexUrl, clock.now())
        app012(v3).ensureReady()
        assertEquals(3, db.contentDao().pack(grundwissen)?.version)
        assertEquals(1, db.contentDao().pack(grundwissen)?.exerciseCount)
        assertEquals(grundwissen, db.questionDao().byIds(listOf(moved.id)).single().packId)
        assertEquals("$grundwissen:3:neu", SettingsRepository(context).current.bundledCheckedKey)
        assertEquals(before, userData(), "progress, read articles and comments are the same")
    }

    private fun publish(vararg packs: ContentPack) {
        val base = indexUrl.substringBeforeLast('/')
        val entries = packs.map { p ->
            val bytes = ContentJson.encodePack(p).encodeToByteArray()
            web.pages["$base/packs/${p.id}.json"] = bytes
            IndexEntry(
                p.id, p.topic.id, p.title, version = p.version, file = "packs/${p.id}.json", sha256 = sha256Hex(bytes), size = bytes.size.toLong(),
                questions = p.questions.size, articles = p.articles.size, exercises = p.exercises.size, format = p.format,
            )
        }
        web.pages[indexUrl] = ContentJson.encodeIndex(ContentIndex(name = "Pfotenwissen", packs = entries)).encodeToByteArray()
    }
}
