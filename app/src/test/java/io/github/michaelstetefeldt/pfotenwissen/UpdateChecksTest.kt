package io.github.michaelstetefeldt.pfotenwissen

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentIndex
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.IndexEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate
import io.github.michaelstetefeldt.pfotenwissen.ui.library.LibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Collections
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * When the app goes online by itself, wired as the README promises ("Netzwerk und Datenschutz"): the checks at start
 * at most once a day, "Nach Updates suchen" by hand, nothing on its own with the switch off. A fake network counts
 * every request; nothing leaves the test.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class UpdateChecksTest {

    private class FakeClock(var ms: Long = 1_800_000_000_000) : AppClock {
        override fun now() = ms
        override fun today() = ms / DAY
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val clock = FakeClock()
    private val requests: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val containers = mutableListOf<AppContainer>()

    private val pack = ContentPack(
        id = "test",
        version = 1,
        title = "Testpaket",
        topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(PackCategory("leine", "Leine & Spaziergang")),
        questions = List(4) { i -> PackQuestion("test-q-$i", "leine", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.") },
    )

    private val web = mapOf(
        API to """{"tag_name":"v0.12.0","html_url":"$PROJECT/releases/tag/v0.12.0","draft":false,"prerelease":false}""",
        // The bundled pack again: there is nothing new.
        INDEX to ContentJson.encodeIndex(
            ContentIndex(name = "Test", packs = listOf(IndexEntry("test", "hundeerziehung", "Testpaket", version = 1, file = "packs/test.json", questions = 4))),
        ),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        containers.forEach { it.database.close() }
        Dispatchers.resetMain()
    }

    /** A start of the app: a new process with the settings of the last one. */
    private fun start(): AppContainer = AppContainer(
        context,
        clock = clock,
        database = AppDatabase.inMemory(context),
        fetcher = object : ContentFetcher {
            override suspend fun fetch(url: String, maxBytes: Int): ByteArray {
                requests += url
                return web[url]?.encodeToByteArray() ?: throw ContentFetchException("Nicht gefunden (404).")
            }
        },
        bundled = object : BundledAssets {
            override fun packFiles() = listOf("test.json")
            override fun read(name: String) = ContentJson.encodePack(pack).encodeToByteArray()
        },
        indexUrl = INDEX,
        appVersion = "0.11.0",
        projectUrl = PROJECT,
    ).also {
        containers += it
        runBlocking { it.content.ensureReady() }
    }

    /** Waits for what the app does in the background (the checks at start, the one for the app version by hand). */
    private fun AppContainer.backgroundDone() = runBlocking { withTimeout(10_000) { appScope.coroutineContext.job.children.toList().joinAll() } }

    @Test
    fun atStartTheAppAsksAtMostOnceADay() {
        start().apply {
            launchStartupUpdateCheck()
            launchStartupUpdateCheck() // the screen came back: still one check per process
            backgroundDone()
        }
        assertEquals(setOf(API, INDEX), requests.toSet())
        assertEquals(2, requests.size, "the package list and the app version, once each")

        clock.ms += 20 * HOUR
        start().apply {
            launchStartupUpdateCheck()
            backgroundDone()
        }
        assertEquals(2, requests.size, "started again the same day: nothing")

        clock.ms += 5 * HOUR
        start().apply {
            launchStartupUpdateCheck()
            backgroundDone()
        }
        assertEquals(4, requests.size, "the next day: both again")
    }

    @Test
    fun switchedOffTheAppNeverGoesOnlineByItselfAndNeverAsksForTheAppVersion() {
        start().settings.update { it.copy(autoUpdateCheck = false) }
        val app = start()
        app.launchStartupUpdateCheck()
        app.backgroundDone()
        assertTrue(requests.isEmpty(), requests.toString())

        // By hand: the package list, but still not the app version.
        val library = LibraryViewModel(app)
        library.checkForUpdates()
        assertEquals(LibraryViewModel.UP_TO_DATE, runBlocking { withTimeout(10_000) { library.message.filterNotNull().first() } })
        app.backgroundDone()
        assertEquals(listOf(INDEX), requests)
        assertFalse(runBlocking { withTimeout(10_000) { library.state.first { !it.loading } } }.checksAppVersion)
    }

    @Test
    fun searchingForUpdatesByHandAlsoAsksForTheAppVersionAndShowsIt() {
        val app = start()
        val library = LibraryViewModel(app)
        library.checkForUpdates()
        // The packs are up to date - and the message says only that, not "everything".
        assertEquals("Alle Inhalte aktuell ✓", runBlocking { withTimeout(10_000) { library.message.filterNotNull().first() } })
        app.backgroundDone()
        assertEquals(setOf(API, INDEX), requests.toSet())
        val shown = runBlocking { withTimeout(10_000) { library.state.first { it.appUpdate != null } } }
        assertEquals(AppUpdate("0.12.0", "$PROJECT/releases/tag/v0.12.0"), shown.appUpdate, "the library shows the new app version too")
    }

    private companion object {
        const val PROJECT = "https://github.com/MichaelStetefeldt/pfotenwissen"
        const val API = "https://api.github.com/repos/MichaelStetefeldt/pfotenwissen/releases/latest"
        const val INDEX = "https://example.org/content/index.json"
        const val HOUR = 60L * 60 * 1000
        const val DAY = 24 * HOUR
    }
}
