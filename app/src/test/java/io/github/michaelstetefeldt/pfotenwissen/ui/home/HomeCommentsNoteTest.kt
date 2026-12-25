package io.github.michaelstetefeldt.pfotenwissen.ui.home

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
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
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The start page points to comments that were not handed over yet - and only then. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class HomeCommentsNoteTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var container: AppContainer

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
                override suspend fun fetch(url: String, maxBytes: Int): ByteArray = throw ContentFetchException("offline")
            },
            bundled = object : BundledAssets {
                override fun packFiles() = listOf("test.json")
                override fun read(name: String) = ContentJson.encodePack(pack).encodeToByteArray()
            },
        )
        runBlocking { container.content.ensureReady() }
    }

    @After
    fun tearDown() = container.database.close()

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitUntilGone(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty()
    }

    @Test
    fun theStartPagePointsToCommentsNotYetHandedOver() {
        var opened = 0
        compose.setContent {
            PfotenwissenTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    HomeRoute(onStartQuiz = { _, _ -> }, onFocus = {}, onSettings = {}, onLibrary = {}, onComments = { opened++ })
                }
            }
        }
        waitFor(START)
        assertEquals(0, compose.onAllNodes(hasText(BUTTON)).fetchSemanticsNodes().size, "no comments, no note")

        val first = runBlocking { container.comments.add(CommentSubject.App, "Schöne App!", answerIndex = null) }
        waitFor("Du hast 1 Kommentar, der noch nicht übertragen ist.")
        val second = runBlocking { container.comments.add(CommentSubject.App, "Und ein Wunsch.", answerIndex = null) }
        waitFor(TWO)

        // Below the main button, which keeps its place at the top.
        compose.onNodeWithText(START).assertIsDisplayed()
        val start = compose.onNodeWithText(START).getUnclippedBoundsInRoot()
        val note = compose.onNodeWithText(TWO).getUnclippedBoundsInRoot()
        assertTrue(note.top >= start.bottom, "note at ${note.top}, main button ends at ${start.bottom}")
        assertTrue(note.top < compose.onNodeWithText("Fehlertraining").getUnclippedBoundsInRoot().top, "right below the main button")

        compose.onNodeWithText(BUTTON).performClick()
        assertEquals(1, opened)

        runBlocking { container.comments.markSent(listOf(first)) }
        waitFor("Du hast 1 Kommentar, der noch nicht übertragen ist.")
        runBlocking { container.comments.markSent(listOf(second)) }
        waitUntilGone(BUTTON)
        assertEquals(0, compose.onAllNodes(hasText("Du hast", substring = true)).fetchSemanticsNodes().size)
    }

    private companion object {
        const val START = "Lernrunde starten"
        const val TWO = "Du hast 2 Kommentare, die noch nicht übertragen sind."
        const val BUTTON = "Meine Kommentare übertragen"
    }
}
