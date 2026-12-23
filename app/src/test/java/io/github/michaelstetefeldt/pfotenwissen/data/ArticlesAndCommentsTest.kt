package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentImporter
import io.github.michaelstetefeldt.pfotenwissen.data.content.ForeignIdException
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Background articles ("Wissen") and the user's comments, from import to the screens' data. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ArticlesAndCommentsTest {

    private class FakeClock(var ms: Long = 1_000_000) : AppClock {
        override fun now() = ms
        override fun today() = 20_000L
    }

    private lateinit var db: AppDatabase
    private val clock = FakeClock()

    @Before
    fun setUp() {
        db = AppDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
    }

    @After
    fun tearDown() = db.close()

    private fun article(id: String, category: String, questions: List<String>, title: String = "Artikel $id") = PackArticle(
        id = id, category = category, title = title, teaser = "Worum es geht.",
        summary = listOf("Eins.", "Zwei.", "Drei."),
        sections = listOf(ArticleSection("Abschnitt", List(200) { "Wort" }.joinToString(" "), points = listOf("a", "b"))),
        tip = "Ein Tipp.", deeper = listOf(ArticleSection("Mehr", "Tiefe.")),
        sources = listOf("Autor (2020): Titel – Zeitschrift"), questions = questions, tags = listOf("leine"),
    )

    private fun pack(id: String = "basis", version: Int = 1, articles: List<PackArticle>) = ContentPack(
        id = id,
        version = version,
        title = "Paket $id",
        topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        tags = mapOf("leine" to "Leine"),
        categories = listOf(PackCategory("grund", "Grundlagen"), PackCategory("nur-artikel", "Nur Artikel")),
        questions = List(4) { i ->
            PackQuestion("$id-q-$i", "grund", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.", tags = listOf("leine"))
        },
        articles = articles,
    )

    @Test
    fun articlesAreListedByChapterLinkedToQuestionsAndReplacedOnUpdate() = runTest {
        val importer = ContentImporter(db)
        val articles = ArticleRepository(db, clock)
        importer.import(
            pack(articles = listOf(article("basis-a1", "grund", listOf("basis-q-0", "basis-q-1")), article("basis-a2", "nur-artikel", listOf("basis-q-2")))),
            PackOrigin.BUNDLED, null, clock.now(),
        )
        assertEquals(2, db.contentDao().pack("basis")?.articleCount)

        val chapters = articles.observeChapters("hundeerziehung").first()
        assertEquals(listOf("Grundlagen", "Nur Artikel"), chapters.map { it.title }, "a chapter with only articles is kept")
        val first = chapters.first().articles.single()
        assertEquals(1, first.minutes, "about 210 words: one minute")
        assertFalse(first.read)

        val links = articles.linksFor(listOf("basis-q-0", "basis-q-2", "basis-q-3"))
        assertEquals("basis-a1", links["basis-q-0"]?.id)
        assertEquals("basis-a2", links["basis-q-2"]?.id)
        assertNull(links["basis-q-3"])

        val round = QuizRepository(db, clock).buildRound("hundeerziehung", SessionMode.LEARN, Focus(), null, size = 4, seed = 1)
        assertEquals("Artikel basis-a1", round.first { it.id == "basis-q-1" }.article?.title, "questions carry their article")

        val opened = articles.observeArticle("basis-a1").first()
        assertNotNull(opened)
        assertEquals("Grundlagen", opened.categoryTitle)
        assertEquals(3, opened.body.summary.size)

        // Reading is remembered and survives an update that rewrites the article.
        articles.markRead("basis-a1")
        clock.ms += 5_000
        articles.markRead("basis-a1") // keeps the first time
        importer.import(
            pack(version = 2, articles = listOf(article("basis-a1", "grund", listOf("basis-q-3"), title = "Neu"))),
            PackOrigin.BUNDLED, null, clock.now(),
        )
        val updated = articles.observeChapters("hundeerziehung").first()
        assertEquals(listOf("Grundlagen"), updated.map { it.title }, "the chapter that only had the removed article is gone")
        assertEquals("Neu", updated.single().articles.single().title)
        assertTrue(updated.single().articles.single().read, "read state survives the update")
        assertEquals("basis-a1", articles.linksFor(listOf("basis-q-3"))["basis-q-3"]?.id)
        assertTrue(articles.linksFor(listOf("basis-q-0")).isEmpty(), "old links are gone")

        importer.uninstall("basis")
        assertTrue(articles.observeChapters("hundeerziehung").first().isEmpty())
    }

    @Test
    fun articlesDroppedByTheFirstBetaAreFetchedAtTheSameVersion() = runTest {
        // Beta 1 knew no articles: it installed version 2 from the library and kept only questions.
        val withArticles = pack(version = 2, articles = listOf(article("basis-a1", "grund", listOf("basis-q-0"))))
        ContentImporter(db).import(withArticles.copy(articles = emptyList()), PackOrigin.DOWNLOAD, "https://example.org/index.json", clock.now())
        assertEquals(0, db.contentDao().pack("basis")?.articleCount)

        // The new app brings the same version with articles in the APK.
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val bundled = object : BundledAssets {
            override fun packFiles() = listOf("basis.json")
            override fun read(name: String) = ContentJson.encodePack(withArticles).encodeToByteArray()
        }
        val offline = object : ContentFetcher {
            override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
        }
        ContentRepository(db, SettingsRepository(context), offline, bundled, "https://example.org/index.json", "basis:2:x", clock).ensureReady()
        assertEquals(1, db.contentDao().pack("basis")?.articleCount, "missing articles are imported although the version is the same")
        assertEquals(1, ArticleRepository(db, clock).observeChapters("hundeerziehung").first().single().articles.size)
    }

    @Test
    fun anotherPackCannotTakeOverArticles() = runTest {
        val importer = ContentImporter(db)
        importer.import(pack(articles = listOf(article("shared-article", "grund", listOf("basis-q-0")))), PackOrigin.BUNDLED, null, clock.now())
        val error = assertFailsWith<ForeignIdException> {
            importer.import(pack(id = "fremd", articles = listOf(article("shared-article", "grund", listOf("fremd-q-0")))), PackOrigin.FILE, null, clock.now())
        }
        assertTrue(error.message!!.contains("Paket basis"), error.message)
        assertNull(db.contentDao().pack("fremd"), "nothing of the other pack was written")
        assertNotNull(ArticleRepository(db, clock).observeArticle("shared-article").first(), "the first pack keeps its article")
    }

    @Test
    fun onlyThePacksOfTheCommentsGoIntoAHandOver() = runTest {
        val importer = ContentImporter(db)
        importer.import(pack(articles = listOf(article("basis-a1", "grund", listOf("basis-q-0")))), PackOrigin.BUNDLED, null, clock.now())
        importer.import(pack(id = "hundeschule-intern", articles = emptyList()), PackOrigin.FILE, null, clock.now())
        val comments = CommentRepository(db, clock)
        comments.add(CommentSubject(CommentTarget.QUESTION, "basis-q-1", "Frage 1?"), "Zur Frage", answerIndex = null)
        comments.add(CommentSubject(CommentTarget.ARTICLE, "basis-a1", "Artikel"), "Zum Artikel", answerIndex = null)
        comments.add(CommentSubject.App, "Zur App", answerIndex = null)
        assertEquals(listOf("basis v1"), comments.packLabelsFor(comments.observeAll().first()), "the private pack stays private")
    }

    @Test
    fun commentsAreKeptEditedAndMarkedAsSent() = runTest {
        val comments = CommentRepository(db, clock)
        val question = CommentSubject(CommentTarget.QUESTION, "basis-q-0", "Frage 0?", answers = listOf("A0", "B0", "C0"))
        val id = comments.add(question, "  Ich halte B auch für richtig.  ", answerIndex = 1)
        clock.ms += 1_000
        comments.add(CommentSubject.App, "Schöne App!", answerIndex = null)

        var all = comments.observeAll().first()
        assertEquals(2, all.size)
        val first = all.single { it.id == id }
        assertEquals("Ich halte B auch für richtig.", first.text, "trimmed")
        assertEquals("B0", first.answerText, "the answer text is kept with the comment")
        assertEquals(1, comments.observeCountFor(question).first())

        comments.markSent(listOf(id))
        all = comments.observeAll().first()
        assertTrue(all.single { it.id == id }.sent)
        assertEquals(id, all.last().id, "not yet sent comments come first")

        clock.ms += 1_000
        comments.update(id, "Nach dem Artikel: doch nicht.", first.answerIndex, first.answerText)
        val edited = comments.observeAll().first().single { it.id == id }
        assertFalse(edited.sent, "an edit makes it new again")
        assertEquals("Nach dem Artikel: doch nicht.", edited.text)
        assertTrue(edited.updatedAt > edited.createdAt)

        comments.add(question, "x".repeat(CommentRepository.MAX_TEXT + 100), answerIndex = null)
        assertEquals(CommentRepository.MAX_TEXT, comments.observeAll().first().maxOf { it.text.length })

        // Saving the same text again changes nothing - otherwise it would be sent twice.
        comments.markSent(listOf(id))
        comments.update(id, "Nach dem Artikel: doch nicht.", first.answerIndex, first.answerText)
        assertTrue(comments.observeAll().first().single { it.id == id }.sent)
        comments.markUnsent(id)
        assertFalse(comments.observeAll().first().single { it.id == id }.sent, "can be marked as new by hand")

        comments.delete(id)
        assertEquals(2, comments.observeAll().first().size)

        // Resetting the learning progress keeps the user's own words.
        QuizRepository(db, clock).resetProgress()
        assertEquals(2, comments.observeAll().first().size)
    }
}
