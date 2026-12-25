package io.github.michaelstetefeldt.pfotenwissen.ui.home

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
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
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CategoryStat
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentNews
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The start page announces a new app version and new content until they are put off - below the main button,
 * in a fixed order. GitHub and the content source are fakes: no request leaves the test.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class HomeNoticesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var container: AppContainer

    /** Address -> answer; everything else is "404". */
    private val web = mutableMapOf<String, String>()

    /** The package list answers once this is completed; GitHub always answers at once. */
    private var indexArrives = CompletableDeferred(Unit)
    private val opened = mutableListOf<String>()
    private var hasBrowser = true
    private var libraryOpened = 0

    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            // Like Android's own handler when no app can open the address.
            if (!hasBrowser) throw IllegalArgumentException("Can't open $uri.")
            opened += uri
        }
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        val pack = ContentPack(
            id = "test",
            version = 1,
            title = "Testpaket",
            topic = PackTopic("hundeerziehung", "Hundeerziehung"),
            categories = listOf(PackCategory("leine", "Leine & Spaziergang")),
            questions = List(4) { i -> PackQuestion("test-q-$i", "leine", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.") },
        )
        container = AppContainer(
            context,
            database = AppDatabase.inMemory(context),
            fetcher = object : ContentFetcher {
                override suspend fun fetch(url: String, maxBytes: Int): ByteArray {
                    if (url == INDEX) indexArrives.await()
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
        )
        runBlocking { container.content.ensureReady() }
    }

    @After
    fun tearDown() = container.database.close()

    private fun show() = compose.setContent {
        PfotenwissenTheme {
            CompositionLocalProvider(LocalAppContainer provides container, LocalUriHandler provides browser) {
                HomeRoute(onStartQuiz = { _, _ -> }, onFocus = {}, onSettings = {}, onLibrary = { libraryOpened++ }, onComments = {})
            }
        }
    }

    private fun publishRelease(tag: String) {
        web[API] = """{"tag_name":"$tag","name":"$tag","html_url":"$PROJECT/releases/tag/$tag","draft":false,"prerelease":false,"assets":[]}"""
    }

    private fun publishPacks(vararg packs: Pair<String, Int>) {
        val entries = packs.map { (title, version) ->
            val id = if (title == "Testpaket") "test" else title.lowercase().filter { it.isLetter() }
            IndexEntry(id, "hundeerziehung", title, version = version, file = "packs/$id.json", questions = 4)
        }
        web[INDEX] = ContentJson.encodeIndex(ContentIndex(name = "Test", packs = entries))
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitUntilGone(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isEmpty()
    }

    private fun assertGone(text: String) {
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size, "„$text“ is still shown")
    }

    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    @Test
    fun aNewAppVersionIsAnnouncedUntilPutOff() {
        show()
        waitFor(START)
        assertGone(APP_UPDATE)

        publishRelease("v0.12.0")
        runBlocking { container.appUpdates.check() }
        waitFor("Neue App-Version 0.12.0 verfügbar")
        compose.onNodeWithText("Lade sie herunter und installiere sie über die alte. Dein Fortschritt bleibt erhalten.").assertIsDisplayed()
        assertTrue(top("Neue App-Version 0.12.0 verfügbar") > top(START), "below the main button")
        assertTrue(top("Neue App-Version 0.12.0 verfügbar") < top("Fehlertraining"), "above the rest")

        compose.onNodeWithText("Herunterladen").performClick()
        assertEquals(listOf("$PROJECT/releases/tag/v0.12.0"), opened, "the release page, in the browser")

        compose.onNodeWithText("Später").performClick()
        waitUntilGone(APP_UPDATE)
        runBlocking { container.appUpdates.check() } // the next check finds the same version
        assertGone(APP_UPDATE)

        publishRelease("v0.12.1")
        runBlocking { container.appUpdates.check() }
        waitFor("Neue App-Version 0.12.1 verfügbar")
    }

    @Test
    fun withoutABrowserTheAddressIsShown() {
        hasBrowser = false
        publishRelease("v0.12.0")
        runBlocking { container.appUpdates.check() }
        show()
        waitFor("Neue App-Version 0.12.0 verfügbar")
        compose.onNodeWithText("Herunterladen").performClick()
        waitFor("Kein Browser gefunden. Adresse: $PROJECT/releases/tag/v0.12.0")
        assertTrue(opened.isEmpty())
    }

    @Test
    fun newContentIsAnnouncedUntilHidden() {
        show()
        waitFor(START)
        publishPacks("Testpaket" to 1, "Mythen & Faktencheck" to 1)
        runBlocking { container.content.checkForUpdates() }
        waitFor(NEW_CONTENT)
        compose.onNodeWithText("„Mythen & Faktencheck“ ist neu.").assertIsDisplayed()
        assertTrue(top(NEW_CONTENT) > top(START), "below the main button")

        compose.onNodeWithText("Ansehen").performClick()
        assertEquals(1, libraryOpened)

        // Hidden: the next daily check finds the same and stays quiet.
        compose.onNodeWithText("Ausblenden").performClick()
        waitUntilGone(NEW_CONTENT)
        runBlocking { container.content.checkForUpdates() }
        assertGone(NEW_CONTENT)

        publishPacks("Testpaket" to 2, "Mythen & Faktencheck" to 1)
        runBlocking { container.content.checkForUpdates() }
        waitFor(NEW_CONTENT)
        compose.onNodeWithText("Für „Testpaket“ gibt es ein Update.").assertIsDisplayed()
        assertGone("Mythen")
    }

    @Test
    fun theNotesKeepAFixedOrderBelowTheMainButton() {
        runBlocking {
            container.comments.add(CommentSubject.App, "Schöne App!", answerIndex = null)
            publishRelease("v0.12.0")
            container.appUpdates.check()
            publishPacks("Mythen & Faktencheck" to 1, "Welpen" to 1)
            container.content.checkForUpdates()
        }
        show()
        waitFor(NEW_CONTENT)
        compose.onNodeWithText("„Mythen & Faktencheck“ und „Welpen“ sind neu.").assertIsDisplayed()
        val order = listOf(START, COMMENT, "Neue App-Version 0.12.0 verfügbar", NEW_CONTENT, "Fehlertraining")
        val tops = order.map { top(it) }
        assertEquals(tops.sorted(), tops, order.zip(tops).toString())
    }

    /**
     * The checks at start run side by side. A note on a new app version must not appear above a note on new content
     * that is already there (its buttons would move under a finger): both come at once, when both checks are done.
     */
    @Test
    fun theNotesOfTheChecksAtStartAppearTogether() {
        publishRelease("v0.12.0")
        publishPacks("Testpaket" to 1, "Mythen & Faktencheck" to 1)
        indexArrives = CompletableDeferred()
        show()
        waitFor(START)
        container.launchStartupUpdateCheck()

        // GitHub has answered, the package list is still on its way.
        compose.waitUntil(timeoutMillis = 10_000) { container.settings.current.latestAppVersion == "0.12.0" }
        assertGone(APP_UPDATE)

        indexArrives.complete(Unit)
        waitFor(NEW_CONTENT)
        compose.onNodeWithText("Neue App-Version 0.12.0 verfügbar").assertIsDisplayed()
        assertTrue(top("Neue App-Version 0.12.0 verfügbar") < top(NEW_CONTENT), "in the fixed order")
    }

    @Test
    fun aVersionKnownBeforeTheChecksStaysWhileTheyRun() {
        publishRelease("v0.12.0")
        runBlocking { container.appUpdates.check() }
        publishPacks("Testpaket" to 1, "Mythen & Faktencheck" to 1)
        indexArrives = CompletableDeferred()
        show()
        waitFor("Neue App-Version 0.12.0 verfügbar")
        container.launchStartupUpdateCheck()
        compose.waitForIdle()
        compose.onNodeWithText("Neue App-Version 0.12.0 verfügbar").assertIsDisplayed()

        // "Später" works while the checks run.
        compose.onNodeWithText("Später").performClick()
        waitUntilGone(APP_UPDATE)
        indexArrives.complete(Unit)
        waitFor(NEW_CONTENT)
        assertGone(APP_UPDATE)
    }

    /** A pack may call a chapter "app-update": that must not crash the start page (duplicate keys in a LazyColumn). */
    @Test
    fun aChapterNamedLikeANoteDoesNotCrashTheStartPage() {
        val topic = TopicEntity("hundeerziehung", "Hundeerziehung", "", "🐕")
        fun chapterFirst(id: String) = listOf(CategoryStat(id, "Kapitel $id", total = 4, answered = 0, safe = 0))
        val base = HomeUiState(loading = false, topics = listOf(topic), topic = topic)
        val pages = listOf(
            base.copy(unsentComments = 1, categories = chapterFirst("unsent-comments")),
            base.copy(appUpdate = AppUpdate("0.12.0", "$PROJECT/releases/tag/v0.12.0"), categories = chapterFirst("app-update")),
            base.copy(newContent = listOf(ContentNews("mythen", 1, "Mythen & Faktencheck", isUpdate = false)), categories = chapterFirst("new-content")),
        )
        var state by mutableStateOf(pages.first())
        compose.setContent {
            PfotenwissenTheme {
                HomeScreen(state, onStartQuiz = { _, _ -> }, onFocus = {}, onSettings = {}, onLibrary = {}, onComments = {}, onSelectTopic = {})
            }
        }
        for (page in pages) {
            state = page
            compose.waitForIdle()
            // Note and chapter are on screen at the same time, so both are laid out together.
            compose.onNodeWithText(page.categories.single().title).assertIsDisplayed()
        }
    }

    private companion object {
        const val PROJECT = "https://github.com/MichaelStetefeldt/pfotenwissen"
        const val API = "https://api.github.com/repos/MichaelStetefeldt/pfotenwissen/releases/latest"
        const val INDEX = "https://example.org/content/index.json"
        const val START = "Lernrunde starten"
        const val APP_UPDATE = "Neue App-Version"
        const val NEW_CONTENT = "Neue Inhalte in der Bibliothek"
        const val COMMENT = "Du hast 1 Kommentar, der noch nicht übertragen ist."
    }
}
