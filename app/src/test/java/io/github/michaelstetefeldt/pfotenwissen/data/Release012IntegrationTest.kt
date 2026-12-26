package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.CONTENT_FORMAT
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
import io.github.michaelstetefeldt.pfotenwissen.core.search.ArticleSearchIndex
import io.github.michaelstetefeldt.pfotenwissen.core.search.MatchRange
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizQuestion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The parts of 0.12 working together: the data layer imports a pack with an exercise, a synonym group and a source
 * link; the search finds through that group in the index the "Wissen" page gets from [ArticleRepository]; the links
 * reach question, article and exercise in the form the screens read them; ticked steps outlive an update of the pack.
 * Everything takes the app's own way: [AppContainer], the bundled pack at the first start, the update from the official
 * source. The pack has the format of the new fields ([CONTENT_FORMAT], 2 in this release). The works and DOIs are made up.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class Release012IntegrationTest {

    private class FakeClock : AppClock {
        override fun now() = 1_000_000L
        override fun today() = 20_000L
    }

    private class FakeBundled(private val files: Map<String, ByteArray>) : BundledAssets {
        override fun packFiles() = files.keys.toList()
        override fun read(name: String) = files.getValue(name)
    }

    private class FakeWeb : ContentFetcher {
        val pages = mutableMapOf<String, ByteArray>()

        override suspend fun fetch(url: String, maxBytes: Int): ByteArray = pages[url] ?: throw ContentFetchException("Nicht gefunden (404).")
    }

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private val clock = FakeClock()
    private val web = FakeWeb()

    private val topic = "hundeerziehung"
    private val packId = "grundwissen"
    private val indexUrl = "https://example.org/content/index.json"

    private val ruteArticle = "hund-koerpersprache-ar-001"
    private val ruteTitle = "Was die Rute verrät"
    private val leashArticle = "hund-leine-ar-001"
    private val questionWithSource = "hund-koerpersprache-mc-001"
    private val questionWithoutSource = "hund-leine-mc-001"
    private val exerciseId = "hund-signale-ue-001"

    private val study = "Muster (2019): Körpersignale bei Hunden – Beispielzeitschrift"
    private val studyLinks = listOf(SourceLink("https://doi.org/10.1000/muster-2019"))

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = AppDatabase.inMemory(context)
    }

    @After
    fun tearDown() = db.close()

    private fun step(id: String, title: String = "Schritt $id") = ExerciseStep(id, title, "So übst du Schritt $id.", criterion = "Klappt 8 von 10 Mal")

    private fun pack(
        version: Int = 1,
        steps: List<ExerciseStep> = listOf(step("s1"), step("s2"), step("s3")),
        links: List<SourceLink> = studyLinks,
    ) = ContentPack(
        format = CONTENT_FORMAT,
        id = packId,
        version = version,
        title = "Hundeerziehung – Grundwissen",
        topic = PackTopic(topic, "Hundeerziehung"),
        categories = listOf(PackCategory("koerpersprache", "Körpersprache"), PackCategory("leine", "Leine"), PackCategory("signale", "Signale")),
        questions = listOf(
            PackQuestion(
                questionWithSource, "koerpersprache", "Was zeigt eine tief getragene Rute oft?", listOf("Unsicherheit", "Hunger", "Müdigkeit"), listOf(0),
                "Eine tief getragene Rute zeigt oft Unsicherheit.", source = study,
            ),
            PackQuestion(
                questionWithoutSource, "leine", "Was lernt dein Hund, wenn Ziehen ihn ans Ziel bringt?", listOf("Ziehen lohnt sich", "Langsam gehen", "Sitzen"),
                listOf(0), "Er kommt so schneller an.",
            ),
        ),
        articles = listOf(
            PackArticle(
                ruteArticle, "koerpersprache", ruteTitle, teaser = "Hoch, tief oder in Bewegung: Sie zeigt viel.",
                summary = listOf("Die Rute zeigt, wie es deinem Hund gerade geht."),
                sections = listOf(ArticleSection("Hoch und tief", "Eine tief getragene Rute zeigt oft Unsicherheit.")),
                sources = listOf(study),
            ),
            PackArticle(
                leashArticle, "leine", "Lockere Leine", teaser = "Warum dein Hund zieht.",
                sections = listOf(ArticleSection("Worum es geht", "Bleibt die Leine locker, geht es weiter.")),
            ),
            PackArticle(
                "hund-signale-ar-001", "signale", "Der Rückruf", teaser = "Damit er kommt, wenn du rufst.",
                sections = listOf(ArticleSection("Worum es geht", "Ruf deinen Hund nur, wenn er sicher kommt.")),
            ),
        ),
        exercises = listOf(
            PackExercise(
                exerciseId, "signale", "Blickkontakt", goal = "Dein Hund schaut dich auf „Schau“ an.", steps = steps,
                rules = listOf("Schaut er weg, war die Ablenkung zu groß."), expectation = "Im Haus nach ein bis zwei Wochen.",
                articles = listOf("hund-signale-ar-001"), sources = listOf(study),
            ),
        ),
        synonyms = listOf(SynonymGroup(listOf("Rute", "Schwanz"))),
        sourceLinks = listOf(SourceLinkEntry(study, links)),
    )

    private fun bytes(p: ContentPack) = ContentJson.encodePack(p).encodeToByteArray()

    /** The first start of an app with [bundled] in its APK. */
    private suspend fun firstStart(bundled: ContentPack = pack()): AppContainer {
        val report = PackValidator.validate(bundled)
        assertTrue(report.isValid && report.warnings.isEmpty(), report.toString())
        val app = AppContainer(context, clock = clock, database = db, fetcher = web, bundled = FakeBundled(mapOf("$packId.json" to bytes(bundled))), indexUrl = indexUrl)
        app.content.ensureReady()
        // A bundled pack that fails the app's own check would be skipped without a word.
        val installed = assertNotNull(db.contentDao().pack(packId), "the bundled pack was imported")
        assertEquals(PackOrigin.BUNDLED, installed.origin)
        assertEquals(1, installed.exerciseCount)
        return app
    }

    /** Puts [p] on the official source, with an index entry like `tools/build_index.py` writes it. */
    private fun publish(p: ContentPack) {
        val file = bytes(p)
        web.pages["https://example.org/content/packs/${p.id}.json"] = file
        val entry = IndexEntry(
            p.id, p.topic.id, p.title, version = p.version, file = "packs/${p.id}.json", sha256 = sha256Hex(file), size = file.size.toLong(),
            questions = p.questions.size, articles = p.articles.size, exercises = p.exercises.size, format = p.format,
        )
        web.pages[indexUrl] = ContentJson.encodeIndex(ContentIndex(name = "Pfotenwissen", packs = listOf(entry))).encodeToByteArray()
    }

    private suspend fun searchIndex(articles: ArticleRepository): ArticleSearchIndex = withTimeout(10_000) { articles.observeSearchIndex(topic).first() }

    private suspend fun questions(app: AppContainer): Map<String, QuizQuestion> =
        app.quiz.buildRound(topic, SessionMode.LEARN, Focus(), null, size = 10, seed = 1).associateBy { it.id }

    private fun MatchRange.of(text: String) = text.substring(start, end)

    @Test
    fun theSynonymGroupOfThePackFindsAnArticleThatOnlyHasTheOtherWord() = runBlocking<Unit> {
        val app = firstStart()
        val index = searchIndex(app.articles)
        assertEquals(3, index.size)

        val result = index.search("Schwanz")
        val hit = result.hits.single()
        assertEquals(ruteArticle, hit.articleId, "the article only says „Rute“")
        assertEquals(listOf("Rute"), result.alsoSearched, "for the status line „auch gesucht: Rute“")
        assertEquals(listOf("Rute"), hit.titleMatches.map { it.of(ruteTitle) }, "the synonym is bold where it stands")
        assertTrue(hit.snippetMatches.isNotEmpty() && hit.snippetMatches.all { it.of(hit.snippet) == "Rute" }, hit.toString())

        // The same database without the group: the word finds nothing, so it is the pack's group that finds the article.
        val withoutThesaurus = ArticleRepository(db, clock) { list, _ -> ArticleSearchIndex.build(list) }
        assertTrue(searchIndex(withoutThesaurus).search("Schwanz").hits.isEmpty())
    }

    @Test
    fun theLinksOfThePackLandOnQuestionArticleAndExercise() = runBlocking<Unit> {
        val app = firstStart()

        // What the explanation shows under „Quelle: …“ (SourceLine).
        val round = questions(app)
        assertEquals(study, round.getValue(questionWithSource).source)
        assertEquals(studyLinks, round.getValue(questionWithSource).sourceLinks)
        assertTrue(round.getValue(questionWithoutSource).sourceLinks.isEmpty(), "no source, no link")

        // What the article shows under its sources (SourceList).
        val article = assertNotNull(app.articles.observeArticle(ruteArticle).first())
        assertEquals(listOf(study), article.body.sources)
        assertEquals(mapOf(study to studyLinks), article.body.sourceLinks)
        assertTrue(assertNotNull(app.articles.observeArticle(leashArticle).first()).body.sourceLinks.isEmpty(), "an article without the source has no link")

        assertEquals(mapOf(study to studyLinks), assertNotNull(app.exercises.observeExercise(exerciseId).first()).body.sourceLinks)
    }

    @Test
    fun tickedStepsOutliveAnUpdateOfThePackFromTheOfficialSource() = runBlocking<Unit> {
        val app = firstStart()
        app.exercises.setStepDone(exerciseId, "s1", true)
        app.exercises.setStepDone(exerciseId, "s2", true)
        assertEquals(setOf("s1", "s2"), app.exercises.observeDoneSteps(exerciseId).first())

        // Version 2 on the official source: a step reworded, the steps in another order, a new one before the last;
        // a new address for the study.
        val moved = listOf(SourceLink("https://doi.org/10.1000/muster-2019-neu"))
        publish(pack(version = 2, steps = listOf(step("s2", "Anders gesagt"), step("s1"), step("s4"), step("s3")), links = moved))
        val offer = app.content.checkForUpdates().offers.single()
        assertEquals(PackStatus.UPDATE_AVAILABLE, offer.status)
        assertTrue(app.content.install(offer).isSuccess)
        val installed = assertNotNull(db.contentDao().pack(packId))
        assertEquals(2 to PackOrigin.DOWNLOAD, installed.version to installed.origin)

        val done = app.exercises.observeDoneSteps(exerciseId).first()
        assertEquals(setOf("s1", "s2"), done, "no import touches the ticks")
        val item = app.exercises.observeGroups(topic).first().flatMap { it.exercises }.single()
        assertEquals(2 to 4, item.stepsDone to item.stepsTotal)
        val exercise = assertNotNull(app.exercises.observeExercise(exerciseId).first())
        assertEquals(listOf("s2", "s1", "s4", "s3"), exercise.steps.map { it.id })
        assertEquals("Anders gesagt", exercise.steps.first().title)
        assertEquals("s4", exercise.currentStep(done)?.id, "„Jetzt dran“ is the new step")

        // The rest of the pack came with the update: the group for the search and the new address.
        assertEquals(listOf(ruteArticle), searchIndex(app.articles).search("Schwanz").hits.map { it.articleId })
        assertEquals(moved, questions(app).getValue(questionWithSource).sourceLinks)
        assertEquals(mapOf(study to moved), assertNotNull(app.articles.observeArticle(ruteArticle).first()).body.sourceLinks)
        assertEquals(mapOf(study to moved), exercise.body.sourceLinks)
    }
}
