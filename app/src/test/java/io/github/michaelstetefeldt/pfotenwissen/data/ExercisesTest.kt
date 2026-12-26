package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackArticle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackExercise
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentImporter
import io.github.michaelstetefeldt.pfotenwissen.data.content.ForeignIdException
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRef
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentExport
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseListItem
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
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Practical exercises ("Üben"): from import to the screens' data, and the ticked steps across pack updates. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ExercisesTest {

    private class FakeClock(var ms: Long = 1_000_000) : AppClock {
        override fun now() = ms
        override fun today() = 20_000L
    }

    private lateinit var db: AppDatabase
    private val clock = FakeClock()
    private val topic = "hundeerziehung"

    @Before
    fun setUp() {
        db = AppDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
    }

    @After
    fun tearDown() = db.close()

    private fun step(id: String, title: String = "Schritt $id") = ExerciseStep(id, title, "So geht $id.", "Klappt 8 von 10 Mal")

    private fun exercise(
        id: String,
        category: String = "grund",
        steps: List<ExerciseStep> = listOf(step("s1"), step("s2"), step("s3")),
        title: String = "Übung $id",
        articles: List<String> = emptyList(),
    ) = PackExercise(
        id = id, category = category, title = title, goal = "Ziel von $id.", steps = steps,
        rules = listOf("Zieht er, war der Schritt zu groß."), expectation = "Ein paar Wochen.", articles = articles, tags = listOf("uebung"),
    )

    private fun article(id: String) = PackArticle(
        id = id, category = "grund", title = "Artikel $id", teaser = "Worum es geht.", summary = listOf("Eins.", "Zwei.", "Drei."),
        sections = listOf(ArticleSection("Abschnitt", "Text.")),
    )

    private fun pack(id: String = "basis", version: Int = 1, exercises: List<PackExercise>) = ContentPack(
        id = id,
        version = version,
        title = "Paket $id",
        topic = PackTopic(topic, "Hundeerziehung"),
        tags = mapOf("leine" to "Leine"),
        categories = listOf(PackCategory("grund", "Grundlagen"), PackCategory("nur-uebungen", "Nur Übungen")),
        questions = List(4) { i -> PackQuestion("$id-q-$i", "grund", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.", tags = listOf("leine")) },
        articles = listOf(article("$id-a1")),
        exercises = exercises,
    )

    private suspend fun import(pack: ContentPack) = ContentImporter(db).import(pack, PackOrigin.BUNDLED, null, clock.now())

    private val official = "https://example.org/content/index.json"

    private val repo get() = ExerciseRepository(db, clock, officialIndexUrl = official)

    private suspend fun items(): Map<String, ExerciseListItem> = repo.observeGroups(topic).first().flatMap { it.exercises }.associateBy { it.id }

    @Test
    fun exercisesAreListedByChapterOpenWithTheirArticlesAndAreReplacedOnUpdate() = runTest {
        val v1 = pack(exercises = listOf(exercise("ue1", articles = listOf("basis-a1", "gibt-es-nicht")), exercise("ue2", category = "nur-uebungen"), exercise("ue3")))
        assertTrue(PackValidator.validate(v1).isValid, PackValidator.validate(v1).errors.toString())
        import(v1)
        assertEquals(3, db.contentDao().pack("basis")?.exerciseCount)

        val groups = repo.observeGroups(topic).first()
        assertEquals(listOf("Grundlagen", "Nur Übungen"), groups.map { it.title }, "a chapter with only exercises is kept")
        assertEquals(listOf("ue1", "ue3"), groups.first().exercises.map { it.id }, "the authors' order")
        assertEquals(ExerciseListItem("ue1", "Übung ue1", "Ziel von ue1.", stepsDone = 0, stepsTotal = 3), groups.first().exercises.first())
        assertEquals("uebung", db.contentDao().tags().single { it.id == "uebung" }.label, "an exercise's tag without a label gets its id")

        val opened = assertNotNull(repo.observeExercise("ue1").first())
        assertEquals("Grundlagen", opened.categoryTitle)
        assertEquals(listOf("s1", "s2", "s3"), opened.steps.map { it.id })
        assertEquals(listOf("Zieht er, war der Schritt zu groß."), opened.body.rules)
        assertEquals(listOf(ArticleRef("basis-a1", "Artikel basis-a1")), opened.articles, "an article the app does not have is left out")
        assertEquals(CommentTarget.EXERCISE, opened.commentSubject.target)

        // Version 2: one exercise renamed, one removed - and with it the chapter that only had that one.
        import(pack(version = 2, exercises = listOf(exercise("ue3"), exercise("ue1", title = "Neu"))))
        val updated = repo.observeGroups(topic).first()
        assertEquals(listOf("Grundlagen"), updated.map { it.title })
        assertEquals(listOf("ue3", "ue1"), updated.single().exercises.map { it.id })
        assertEquals("Neu", repo.observeExercise("ue1").first()?.title)
        assertNull(repo.observeExercise("ue2").first(), "a removed exercise is not there any more")
        assertEquals(2, db.contentDao().pack("basis")?.exerciseCount)
        assertTrue(db.contentDao().categories(topic).none { it.id == "nur-uebungen" })
    }

    @Test
    fun ticksSurviveUpdatesWithReorderedRewordedAndRemovedSteps() = runTest {
        import(pack(exercises = listOf(exercise("ue1"))))
        repo.setStepDone("ue1", "s1", true)
        repo.setStepDone("ue1", "s3", true)
        assertEquals(setOf("s1", "s3"), repo.observeDoneSteps("ue1").first())
        assertEquals(2, items().getValue("ue1").stepsDone)
        val firstTick = db.exerciseDao().observeAllDone().first().single { it.stepId == "s1" }.doneAt
        clock.ms += 5_000
        repo.setStepDone("ue1", "s1", true)
        assertEquals(firstTick, db.exerciseDao().observeAllDone().first().single { it.stepId == "s1" }.doneAt, "ticking again keeps the first time")

        // Reworded, reordered, one step gone, one new: the ticks stay with their ids, the new step is open.
        import(pack(version = 2, exercises = listOf(exercise("ue1", steps = listOf(step("s3", "Anders gesagt"), step("s4"), step("s1"))))))
        val done = repo.observeDoneSteps("ue1").first()
        assertEquals(setOf("s3", "s1"), done)
        val item = items().getValue("ue1")
        assertEquals(2 to 3, item.stepsDone to item.stepsTotal)
        assertTrue(item.started)
        assertFalse(item.finished)
        val exercise = assertNotNull(repo.observeExercise("ue1").first())
        assertEquals("s4", exercise.currentStep(done)?.id, "„Jetzt dran“ is the first open step, the new one")
        assertEquals("Anders gesagt", exercise.steps.first().title)

        // A removed step's tick no longer counts but waits unseen: with the same id it would come back,
        // which is why a step id is never given again (content/retired.json).
        import(pack(version = 3, exercises = listOf(exercise("ue1", steps = listOf(step("s4"), step("s1"))))))
        assertEquals(setOf("s1"), repo.observeDoneSteps("ue1").first())
        assertEquals(1 to 2, items().getValue("ue1").let { it.stepsDone to it.stepsTotal })
        assertEquals(setOf("s1", "s3"), db.exerciseDao().observeAllDone().first().map { it.stepId }.toSet(), "no import touches the ticks")

        repo.setStepDone("ue1", "s4", true)
        assertTrue(items().getValue("ue1").finished, "✓ all steps done")
        assertNull(assertNotNull(repo.observeExercise("ue1").first()).currentStep(repo.observeDoneSteps("ue1").first()))
        repo.setStepDone("ue1", "s4", false)
        assertEquals(setOf("s1"), repo.observeDoneSteps("ue1").first(), "a tick can be taken back")
    }

    @Test
    fun ticksWaitWhileThePackIsRemovedAndComeBackWithIt() = runTest {
        val importer = ContentImporter(db)
        importer.import(pack(id = "extra", exercises = listOf(exercise("extra-ue1"))), PackOrigin.FILE, null, clock.now())
        repo.setStepDone("extra-ue1", "s2", true)

        importer.uninstall("extra")
        assertTrue(repo.observeGroups(topic).first().isEmpty())
        assertNull(repo.observeExercise("extra-ue1").first())
        assertTrue(repo.observeDoneSteps("extra-ue1").first().isEmpty(), "nothing to show without the exercise")

        importer.import(pack(id = "extra", exercises = listOf(exercise("extra-ue1"))), PackOrigin.FILE, null, clock.now())
        assertEquals(setOf("s2"), repo.observeDoneSteps("extra-ue1").first(), "back with the pack")
        assertEquals(1, items().getValue("extra-ue1").stepsDone)
    }

    @Test
    fun anotherPackCannotTakeOverExercises() = runTest {
        import(pack(exercises = listOf(exercise("shared-ue"))))
        repo.setStepDone("shared-ue", "s1", true)
        val error = assertFailsWith<ForeignIdException> {
            ContentImporter(db).import(pack(id = "fremd", exercises = listOf(exercise("shared-ue", title = "Fremd"))), PackOrigin.FILE, null, clock.now())
        }
        assertTrue(error.message!!.contains("Paket basis"), error.message)
        assertNull(db.contentDao().pack("fremd"), "nothing of the other pack was written")
        assertEquals("Übung shared-ue", repo.observeExercise("shared-ue").first()?.title, "the first pack keeps its exercise")
        assertEquals(setOf("s1"), repo.observeDoneSteps("shared-ue").first())
    }

    @Test
    fun resettingAnExerciseOrTheLearningProgressClearsTicksButKeepsComments() = runTest {
        import(pack(exercises = listOf(exercise("ue1"), exercise("ue2"))))
        repo.setStepDone("ue1", "s1", true)
        repo.setStepDone("ue1", "s2", true)
        repo.setStepDone("ue2", "s3", true)

        // "Übung zurücksetzen": only this exercise.
        repo.reset("ue1")
        assertTrue(repo.observeDoneSteps("ue1").first().isEmpty())
        assertEquals(setOf("s3"), repo.observeDoneSteps("ue2").first())

        // "Lernfortschritt zurücksetzen" takes the ticks with it (M4); comments are the user's own words.
        val comments = CommentRepository(db, clock)
        val subject = assertNotNull(repo.observeExercise("ue2").first()).commentSubject
        comments.add(subject, "Schritt 3 war zu schnell.", answerIndex = null)
        ArticleRepository(db, clock).markRead("basis-a1")
        QuizRepository(db, clock).resetProgress()
        assertTrue(db.exerciseDao().observeAllDone().first().isEmpty())
        assertTrue(items().values.none { it.started })
        assertFalse(ArticleRepository(db, clock).observeRead("basis-a1").first())
        assertEquals(listOf("Schritt 3 war zu schnell."), comments.observeAll().first().map { it.text })
    }

    @Test
    fun commentsOnExercisesSayUebungAndNameTheirPack() = runTest {
        import(pack(exercises = listOf(exercise("ue1"))))
        ContentImporter(db).import(pack(id = "hundeschule-intern", exercises = listOf(exercise("intern-ue1"))), PackOrigin.FILE, null, clock.now())
        val comments = CommentRepository(db, clock)
        comments.add(assertNotNull(repo.observeExercise("ue1").first()).commentSubject, "Gut erklärt.", answerIndex = null)
        val all = comments.observeAll().first()
        assertEquals(CommentTarget.EXERCISE, all.single().target)
        assertEquals("Übung ue1", all.single().context)
        assertEquals(listOf("basis v1"), comments.packLabelsFor(all), "only the pack of the exercise, the private one stays private")

        val text = CommentExport.shareText(all, "0.12.0", listOf("basis v1"))
        assertTrue("Übung (ue1): Übung ue1\nGut erklärt." in text, text)
        val issue = java.net.URLDecoder.decode(CommentExport.githubIssue("https://github.com/x/y", all, "0.12.0", listOf("basis v1")).url, "UTF-8")
        assertTrue("**Übung** `ue1`" in issue, issue)
    }

    /**
     * Ids are unique per kind only: a private pack may give an exercise the id of an official article or question. A
     * comment names the pack of what it is about, and only that one - the private pack stays private.
     */
    @Test
    fun aCommentNamesThePackOfItsOwnKindOnly() = runTest {
        import(pack(exercises = listOf(exercise("ue1"))))
        val private = pack(id = "hundeschule-intern", exercises = listOf(exercise("basis-a1"), exercise("basis-q-0")))
        assertTrue(PackValidator.validate(private).isValid, PackValidator.validate(private).errors.toString())
        ContentImporter(db).import(private, PackOrigin.FILE, null, clock.now())

        val comments = CommentRepository(db, clock)
        val subjects = listOf(
            CommentSubject(CommentTarget.ARTICLE, "basis-a1", "Artikel basis-a1"),
            CommentSubject(CommentTarget.QUESTION, "basis-q-0", "Frage 0?"),
            CommentSubject(CommentTarget.EXERCISE, "ue1", "Übung ue1"),
            CommentSubject(CommentTarget.EXERCISE, "basis-a1", "Übung basis-a1"),
            CommentSubject.App,
        )
        subjects.forEach { comments.add(it, "Kommentar zu ${it.context}", answerIndex = null) }
        val all = comments.observeAll().first()
        suspend fun labelsFor(target: CommentTarget, id: String?) = comments.packLabelsFor(all.filter { it.target == target && it.targetId == id })

        assertEquals(listOf("basis v1"), labelsFor(CommentTarget.ARTICLE, "basis-a1"), "the official article")
        assertEquals(listOf("basis v1"), labelsFor(CommentTarget.QUESTION, "basis-q-0"), "the official question")
        assertEquals(listOf("basis v1"), labelsFor(CommentTarget.EXERCISE, "ue1"))
        assertEquals(listOf("hundeschule-intern v1"), labelsFor(CommentTarget.EXERCISE, "basis-a1"), "the private exercise")
        assertTrue(labelsFor(CommentTarget.APP, null).isEmpty())
        assertEquals(listOf("basis v1", "hundeschule-intern v1"), comments.packLabelsFor(all))
    }

    /**
     * Any pack can put exercises into the chapters of the official ones, and the tab says Pfotenwissen put the plans
     * together. Pfotenwissen's own come first (bundled, or loaded from the official source); the others follow and
     * name their pack. That goes by where a pack came from, not by its id: a file with the official id counts as foreign.
     */
    @Test
    fun exercisesOfOtherPacksComeAfterPfotenwissensOwnAndNameTheirPack() = runTest {
        import(pack(id = "hundeerziehung-grundwissen", exercises = listOf(exercise("hund-ue1"), exercise("hund-ue2"))))
        val importer = ContentImporter(db)
        importer.import(pack(id = "mythen", exercises = listOf(exercise("mythen-ue1"))), PackOrigin.DOWNLOAD, official, clock.now())
        // By pack id alone both would come first: "anderswo" and "eigene-…" sort before "hundeerziehung-…".
        val elsewhere = pack(id = "anderswo", exercises = listOf(exercise("anderswo-ue1"))).copy(title = "Hundeschule Anderswo")
        importer.import(elsewhere, PackOrigin.DOWNLOAD, "https://hundeschule.example.net/pakete/index.json", clock.now())
        importer.import(pack(id = "eigene-uebungen", exercises = listOf(exercise("eigene-ue1"))).copy(title = "Eigene Übungen"), PackOrigin.FILE, null, clock.now())

        val chapter = repo.observeGroups(topic).first().single()
        assertEquals(listOf("hund-ue1", "hund-ue2", "mythen-ue1", "anderswo-ue1", "eigene-ue1"), chapter.exercises.map { it.id })
        assertEquals(listOf(null, null, null, "Hundeschule Anderswo", "Eigene Übungen"), chapter.exercises.map { it.foreignPack })
        suspend fun foreignPackOf(id: String) = assertNotNull(repo.observeExercise(id).first()).foreignPack
        assertNull(foreignPackOf("hund-ue1"), "bundled")
        assertNull(foreignPackOf("mythen-ue1"), "loaded from the official source")
        assertEquals("Hundeschule Anderswo", foreignPackOf("anderswo-ue1"))
        assertEquals("Eigene Übungen", foreignPackOf("eigene-ue1"))

        // A file with the id of the official pack replaces it: its exercises are not Pfotenwissen's any more.
        val edited = pack(id = "hundeerziehung-grundwissen", version = 2, exercises = listOf(exercise("hund-ue1"))).copy(title = "Grundwissen, bearbeitet")
        importer.import(edited, PackOrigin.FILE, null, clock.now())
        val after = repo.observeGroups(topic).first().single()
        assertEquals(listOf("mythen-ue1", "anderswo-ue1", "eigene-ue1", "hund-ue1"), after.exercises.map { it.id })
        assertEquals("Grundwissen, bearbeitet", after.exercises.last().foreignPack)
        assertEquals("Grundwissen, bearbeitet", foreignPackOf("hund-ue1"))
    }

    @Test
    fun aFileImportTellsHowManyExercisesItBrought() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val none = object : BundledAssets {
            override fun packFiles() = emptyList<String>()
            override fun read(name: String) = throw IllegalStateException(name)
        }
        val offline = object : ContentFetcher {
            override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
        }
        val content = ContentRepository(db, SettingsRepository(context), offline, none, "https://example.org/index.json", "", clock)
        val file = pack(id = "datei", exercises = listOf(exercise("datei-ue1"), exercise("datei-ue2")))
        assertEquals("Paket datei (4 Fragen, 2 Übungen)", content.importFile(ContentJson.encodePack(file).encodeToByteArray()).getOrThrow())
        val one = pack(id = "eins", exercises = listOf(exercise("eins-ue1"))).let { it.copy(questions = it.questions.take(1)) }
        assertEquals("Paket eins (1 Frage, 1 Übung)", content.importFile(ContentJson.encodePack(one).encodeToByteArray()).getOrThrow())
        assertEquals(2, db.contentDao().pack("datei")?.exerciseCount)
    }
}
