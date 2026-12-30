package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import io.github.michaelstetefeldt.pfotenwissen.data.content.AndroidBundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The real bundled content, the way a freshly installed app sees it: pack files from the APK assets,
 * imported on the first start, then a full learning round, every minigame, the articles and the exercises.
 * ContentFilesTest checks the files themselves; this test checks that the build really ships them and the app can use
 * them. What the app has to show is read from the bundled pack files, not written down as numbers: a content update
 * changes those (v3 brought a tenth chapter with articles).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BundledContentTest {

    private object Offline : ContentFetcher {
        override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
    }

    @Test
    fun theBundledPackFeedsRoundsAndEveryMinigame() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val assets = AndroidBundledAssets(context.assets)
        // A build without its packs would start empty and offline: that has to fail here, not pass as skipped (T12).
        val files = assets.packFiles()
        assertTrue(files.isNotEmpty(), "Dieser Build enthält keine mitgelieferten Pakete (\"bundled\": true in content/index.json).")
        val bundled = files.map { ContentJson.parsePack(assets.read(it).decodeToString()) }
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val db = AppDatabase.inMemory(context)
        try {
            val container = AppContainer(context, database = db, fetcher = Offline)
            container.content.ensureReady()

            val topic = container.content.topics.first().single()
            assertEquals("hundeerziehung", topic.id)
            // The app lists articles and exercises pack by pack (by pack id), those of each pack in the authors' order.
            val packs = bundled.filter { it.topic.id == topic.id }.sortedBy { it.id }

            val round = container.quiz.buildRound(topic.id, SessionMode.LEARN, Focus(), categoryId = null, size = 20, seed = 1)
            assertEquals(20, round.size, "a full round of the largest size")
            assertTrue(round.all { q -> q.correct.isNotEmpty() && q.correct.all { it in q.options.indices } })

            for (game in MiniGames.all) {
                assertNotNull(container.games.load(topic.id, game.kind, Focus(), game.minItems), "${game.title}: zu wenig Inhalte")
            }

            // Background articles: every chapter of the bundled packs that has articles shows them, they open, and
            // questions link to them.
            val expectedChapters = packs.flatMap { it.articles }.groupBy({ it.category }, { it.id })
            assertTrue(expectedChapters.isNotEmpty(), "Die mitgelieferten Pakete bringen keine Artikel mit.")
            val chapters = container.articles.observeChapters(topic.id).first()
            assertEquals(expectedChapters.size, chapters.size, "articles for every chapter of the bundled packs that has some")
            assertEquals(expectedChapters, chapters.associate { c -> c.categoryId to c.articles.map { it.id } }, "the articles of each chapter")
            // Checked again for v3 (December 2026): 8 to 11 articles per chapter, 3 sentences "Das Wichtigste in Kürze"
            // each, a short version of 244 to 350 words (1 or 2 minutes), every question of the bundled pack with an article.
            assertTrue(chapters.all { it.articles.size >= 5 }, chapters.joinToString { "${it.title}: ${it.articles.size}" })
            for (item in chapters.flatMap { it.articles }) {
                val article = assertNotNull(container.articles.observeArticle(item.id).first(), "${item.id} opens")
                assertTrue(article.body.summary.size == 3 && article.body.sections.isNotEmpty() && article.body.tip.isNotBlank(), item.id)
                assertTrue(item.minutes in 1..3, "${item.id}: the short version takes ${item.minutes} minutes")
            }
            assertTrue(round.count { it.article != null } >= round.size / 2, "most questions lead to an article")

            // Exercises ("Üben"): every one of the bundled packs is listed as one of Pfotenwissen's own and opens with
            // the steps and the articles of its pack.
            val expectedExercises = packs.flatMap { pack -> pack.exercises.map { pack to it } }
            assertTrue(
                expectedExercises.size >= RELEASE_EXERCISES,
                "Die mitgelieferten Pakete bringen ${expectedExercises.size} Übungen mit, 0.12 hat $RELEASE_EXERCISES (M3).",
            )
            val listed = container.exercises.observeGroups(topic.id).first().flatMap { it.exercises }
            assertEquals(expectedExercises.map { it.second.id }.sorted(), listed.map { it.id }.sorted(), "every exercise of the bundled packs is listed")
            for (item in listed) assertNull(item.foreignPack, "${item.id} is one of Pfotenwissen's own")
            for ((pack, planned) in expectedExercises) {
                val exercise = assertNotNull(container.exercises.observeExercise(planned.id).first(), "${planned.id} opens")
                val steps = exercise.steps.map { it.id }
                assertEquals(steps.distinct(), steps, "${planned.id}: every step has an id of its own (ticks hang on it)")
                assertEquals(planned.steps.map { it.id }, steps, "${planned.id}: the steps of ${pack.id}")
                // The content tools link each exercise to articles of its own pack (Bauplan 3.1); all of them open from it.
                val own = pack.articles.map { it.id }.toSet()
                assertTrue(planned.articles.isNotEmpty(), "${planned.id} verweist auf keinen Artikel")
                assertTrue(planned.articles.all { it in own }, "${planned.id} verweist auf Artikel, die nicht in ${pack.id} stehen: ${planned.articles - own}")
                assertEquals(planned.articles.distinct(), exercise.articles.map { it.id }, "${planned.id}: its articles open from the exercise")
            }
            println(
                "Mitgeliefert: ${packs.joinToString { it.id }}: ${chapters.size} Kapitel mit ${chapters.sumOf { it.articles.size }} Artikeln, " +
                    "${listed.size} Übungen mit ${expectedExercises.sumOf { it.second.steps.size }} Schritten.",
            )
        } finally {
            db.close()
        }
    }

    private companion object {
        /**
         * M3: version 0.12 ships 18 exercises. A content update may bring more; one is only taken out on purpose (its id
         * goes to content/retired.json), and then this number with it. An exercise that got lost on the way into the pack
         * must not pass unnoticed.
         */
        const val RELEASE_EXERCISES = 18
    }
}
