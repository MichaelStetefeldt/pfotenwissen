package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import io.github.michaelstetefeldt.pfotenwissen.data.content.AndroidBundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The real bundled content, the way a freshly installed app sees it: pack files from the APK assets,
 * imported on the first start, then a full learning round and every minigame. ContentFilesTest checks
 * the files themselves; this test checks that the build really ships them and the app can use them.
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
        assumeTrue("Dieser Build enthält keine mitgelieferten Pakete.", AndroidBundledAssets(context.assets).packFiles().isNotEmpty())
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val db = AppDatabase.inMemory(context)
        try {
            val container = AppContainer(context, database = db, fetcher = Offline)
            container.content.ensureReady()

            val topic = container.content.topics.first().single()
            assertEquals("hundeerziehung", topic.id)

            val round = container.quiz.buildRound(topic.id, SessionMode.LEARN, Focus(), categoryId = null, size = 20, seed = 1)
            assertEquals(20, round.size, "a full round of the largest size")
            assertTrue(round.all { q -> q.correct.isNotEmpty() && q.correct.all { it in q.options.indices } })

            for (game in MiniGames.all) {
                assertNotNull(container.games.load(topic.id, game.kind, Focus(), game.minItems), "${game.title}: zu wenig Inhalte")
            }
        } finally {
            db.close()
        }
    }
}
