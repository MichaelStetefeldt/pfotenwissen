package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackExercise
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLinkEntry
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentImporter
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizQuestion
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizRepository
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
 * Links of the sources ("Quellen als Links"): resolved at import onto question, article and exercise, from the pack's
 * own list only. The DOIs are examples (10.1000/…), the works made up.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SourceLinksImportTest {

    private class FakeClock : AppClock {
        override fun now() = 1_000_000L
        override fun today() = 20_000L
    }

    private lateinit var db: AppDatabase
    private val clock = FakeClock()
    private val topic = "hundeerziehung"

    private val study = "Muster (2017): Ein Titel – Zeitschrift"
    private val twoWorks = "Amt (2026): Merkblatt; Beispiel (2001): Studie"
    private val book = "Buch (2019): Ein Buch ohne DOI"
    private val studyLink = listOf(SourceLink("https://doi.org/10.1000/muster-2017"))
    private val twoLinks = listOf(SourceLink("https://www.example.org/merkblatt", "Amt 2026"), SourceLink("https://doi.org/10.1000/beispiel-2001", "Beispiel 2001"))

    @Before
    fun setUp() {
        db = AppDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
    }

    @After
    fun tearDown() = db.close()

    private fun pack(
        id: String = "basis",
        version: Int = 1,
        questionSources: List<String?> = listOf("  $twoWorks ", study, book, null),
        articleSources: List<String> = listOf(study, book),
        exerciseSources: List<String> = listOf(twoWorks, study),
        links: List<SourceLinkEntry> = listOf(SourceLinkEntry(study, studyLink), SourceLinkEntry(twoWorks, twoLinks)),
    ) = ContentPack(
        id = id,
        version = version,
        title = "Paket $id",
        topic = PackTopic(topic, "Hundeerziehung"),
        categories = listOf(PackCategory("grund", "Grundlagen")),
        questions = questionSources.mapIndexed { i, source ->
            PackQuestion("$id-q-$i", "grund", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.", source = source)
        },
        articles = listOf(
            PackArticle("$id-a1", "grund", "Artikel", summary = listOf("Kurz."), sections = listOf(ArticleSection("H", "Text.")), sources = articleSources),
        ),
        exercises = listOf(
            PackExercise("$id-ue1", "grund", "Platz", goal = "Er legt sich hin.", steps = listOf(ExerciseStep("s1", "Locken", "Futter zum Boden.")), sources = exerciseSources),
        ),
        sourceLinks = links,
    )

    private suspend fun import(p: ContentPack, origin: PackOrigin = PackOrigin.BUNDLED) = ContentImporter(db).import(p, origin, null, clock.now())

    private suspend fun questions(): Map<String, QuizQuestion> =
        QuizRepository(db, clock).buildRound(topic, SessionMode.LEARN, Focus(), null, size = 20, seed = 1).associateBy { it.id }

    private suspend fun articleLinks(id: String) = assertNotNull(ArticleRepository(db, clock).observeArticle(id).first()).body.sourceLinks

    private suspend fun exerciseLinks(id: String) = assertNotNull(ExerciseRepository(db, clock, officialIndexUrl = "https://example.org/content/index.json").observeExercise(id).first()).body.sourceLinks

    @Test
    fun linksLandOnQuestionArticleAndExercise() = runTest {
        val p = pack()
        PackValidator.validate(p).let { assertTrue(it.isValid && it.warnings.isEmpty(), it.toString()) }
        import(p)

        val q = questions()
        assertEquals(twoWorks, q.getValue("basis-q-0").source, "stored trimmed")
        assertEquals(twoLinks, q.getValue("basis-q-0").sourceLinks, "found by the trimmed text, both works with their labels")
        assertEquals(studyLink, q.getValue("basis-q-1").sourceLinks)
        assertTrue(q.getValue("basis-q-2").sourceLinks.isEmpty(), "a source without links stays text")
        assertTrue(q.getValue("basis-q-3").sourceLinks.isEmpty(), "no source, no links")
        // A round restored after Android ended the app carries them, too.
        val restored = QuizRepository(db, clock).restoreRound(listOf("basis-q-0"), listOf(listOf(0, 1, 2)))
        assertEquals(twoLinks, restored?.single()?.sourceLinks)

        assertEquals(mapOf(study to studyLink), articleLinks("basis-a1"), "only the article's own sources, the book has none")
        assertEquals(mapOf(twoWorks to twoLinks, study to studyLink), exerciseLinks("basis-ue1"))
    }

    @Test
    fun aForeignPackCannotChangeTheLinksOfTheOfficialPack() = runTest {
        import(pack(links = listOf(SourceLinkEntry(study, studyLink))))
        // Another pack names the same sources and brings its own addresses for them, also for one the official pack has no link for.
        val foreign = listOf(SourceLink("https://fremd.example.net/umgeleitet"))
        import(
            pack(id = "fremd", questionSources = listOf(study), articleSources = listOf(study, book), exerciseSources = listOf(twoWorks),
                links = listOf(SourceLinkEntry(study, foreign), SourceLinkEntry(book, foreign), SourceLinkEntry(twoWorks, foreign))),
            PackOrigin.FILE,
        )

        val q = questions()
        assertEquals(studyLink, q.getValue("basis-q-1").sourceLinks)
        assertTrue(q.getValue("basis-q-0").sourceLinks.isEmpty())
        assertTrue(q.getValue("basis-q-2").sourceLinks.isEmpty())
        assertEquals(mapOf(study to studyLink), articleLinks("basis-a1"))
        assertEquals(mapOf(study to studyLink), exerciseLinks("basis-ue1"))
        // Its own items do get its links.
        assertEquals(foreign, q.getValue("fremd-q-0").sourceLinks)
        assertEquals(mapOf(study to foreign, book to foreign), articleLinks("fremd-a1"))
    }

    @Test
    fun afterAnUpdateTheLinksAreThoseOfTheNewVersion() = runTest {
        import(pack())
        // Version 2: a new address for the study, the two works without links, and the question's source text changed.
        val moved = listOf(SourceLink("https://doi.org/10.1000/muster-2017-neu"))
        import(
            pack(version = 2, questionSources = listOf("Amt (2027): Merkblatt", study, book, null), links = listOf(SourceLinkEntry(study, moved))),
        )
        val q = questions()
        assertTrue(q.getValue("basis-q-0").sourceLinks.isEmpty(), "a changed text without its own entry is plain text again")
        assertEquals(moved, q.getValue("basis-q-1").sourceLinks)
        assertEquals(mapOf(study to moved), articleLinks("basis-a1"))
        assertEquals(mapOf(study to moved), exerciseLinks("basis-ue1"), "the two works lost their links")

        // Version 3 without any links: everything is text again.
        import(pack(version = 3, links = emptyList()))
        assertTrue(questions().values.all { it.sourceLinks.isEmpty() })
        assertTrue(articleLinks("basis-a1").isEmpty())
        assertTrue(exerciseLinks("basis-ue1").isEmpty())
    }
}
