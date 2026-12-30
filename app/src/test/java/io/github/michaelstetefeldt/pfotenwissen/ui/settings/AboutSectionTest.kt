package io.github.michaelstetefeldt.pfotenwissen.ui.settings

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.BuildConfig
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Settings › Über with the trainer's credit, through [SettingsRoute] as the app shows it; also the other parts of the
 * settings that are new in 0.12 (the switch "Quellen als Links", the row to the library, the reset text). The browser
 * is a fake: nothing leaves the test.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AboutSectionTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var container: AppContainer
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val opened = mutableListOf<String>()
    private var openedLicenses = 0
    private var hasBrowser = true

    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            // Like Android's own handler when no app can open the address.
            if (!hasBrowser) throw IllegalArgumentException("Can't open $uri.")
            opened += uri
        }
    }

    private val pack = ContentPack(
        id = "test",
        version = 1,
        title = "Testpaket",
        topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(PackCategory("leine", "Leine & Spaziergang")),
        questions = List(4) { i -> PackQuestion("test-q-$i", "leine", "Frage $i?", listOf("A$i", "B$i", "C$i"), listOf(0), "Weil.") },
    )

    @Before
    fun setUp() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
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

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        PfotenwissenTheme {
            CompositionLocalProvider(LocalAppContainer provides container, LocalUriHandler provides browser) { content() }
        }
    }

    private fun showSettings(onLibrary: (() -> Unit)? = null) = show { SettingsRoute(onBack = {}, onComments = {}, onLicenses = { openedLicenses++ }, onLibrary = onLibrary) }

    private fun assertGone(text: String) {
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size, "„$text“ is shown")
    }

    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    private fun bottom(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().bottom

    private val clipboardText: String?
        get() = context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()

    @Test
    fun theTextsMatchTheContent() {
        showSettings()
        compose.onNodeWithText(ABOUT_APPROACHES).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Pfotenwissen ${BuildConfig.VERSION_NAME}").assertIsDisplayed()
        compose.onNodeWithText(ABOUT_ORIGIN).performScrollTo().assertIsDisplayed()
        assertTrue("von einer Fachperson aber noch nicht" in ABOUT_ORIGIN, "true as long as nobody reviewed the content")
        compose.onNodeWithText(ABOUT_LICENSES).performScrollTo().assertIsDisplayed()
        assertTrue("Inhalte (Fragen, Artikel, Übungen) CC BY-SA 4.0" in ABOUT_LICENSES)
        assertGone("gewaltfreien Trainings")
        assertGone("Fragen und Erklärungen CC BY-SA")
    }

    @Test
    fun theCreditAndItsNoteStandTogether() {
        assumeTrue("the credit is switched off (SHOW_TRAINER_CREDIT)", SHOW_TRAINER_CREDIT)
        showSettings()
        compose.onNodeWithText(TRAINER_CREDIT).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(TRAINER_NOTE).performScrollTo().assertIsDisplayed()
        // Right below it: "ihre" means her opinion only there.
        val gap = top(TRAINER_NOTE) - bottom(TRAINER_CREDIT)
        assertTrue(gap >= 0.dp && gap <= 12.dp, "nothing between the credit and its note ($gap)")
        val order = listOf(ABOUT_ORIGIN, TRAINER_CREDIT, TRAINER_NOTE, TRAINER_WEBSITE, ABOUT_LICENSES, ABOUT_LICENSE_TEXTS, GITHUB)
        val tops = order.map { top(it) }
        assertEquals(tops.sorted(), tops, order.zip(tops).toString())
    }

    @Test
    fun theWebsiteButtonOpensExactlyHerAddress() {
        assumeTrue("the credit is switched off (SHOW_TRAINER_CREDIT)", SHOW_TRAINER_CREDIT)
        showSettings()
        compose.onNodeWithText(TRAINER_WEBSITE).performScrollTo().performClick()
        assertEquals(listOf(TRAINER_URL), opened)
        assertEquals("https://www.hundetraining-maria-wahrstaetter.at/", TRAINER_URL)
    }

    @Test
    fun withoutABrowserTheDialogOffersHerAddress() {
        assumeTrue("the credit is switched off (SHOW_TRAINER_CREDIT)", SHOW_TRAINER_CREDIT)
        hasBrowser = false
        showSettings()
        compose.onNodeWithText(TRAINER_WEBSITE).performScrollTo().performClick()
        compose.onNodeWithText("Kein Browser gefunden.").assertIsDisplayed()
        compose.onNodeWithText(TRAINER_URL).assertIsDisplayed()
        compose.onNodeWithText("Link kopieren").performClick()
        assertEquals(TRAINER_URL, clipboardText)
        assertGone("Kein Browser gefunden.")
    }

    @Test
    fun talkBackNamesWhoseWebsiteItIs() {
        assumeTrue("the credit is switched off (SHOW_TRAINER_CREDIT)", SHOW_TRAINER_CREDIT)
        showSettings()
        compose.onNodeWithText(TRAINER_WEBSITE).performScrollTo()
            .assert(hasContentDescription("Website von Hundetraining Maria Wahrstätter öffnen"))
            .assert(hasContentDescription(TRAINER_NAME, substring = true))
    }

    @Test
    fun theProjectOpensWithTheSameWayOut() {
        showSettings()
        compose.onNodeWithText(GITHUB).performScrollTo().performClick()
        assertEquals(listOf(BuildConfig.PROJECT_URL), opened)

        hasBrowser = false
        compose.onNodeWithText(GITHUB).performClick()
        compose.onNodeWithText(BuildConfig.PROJECT_URL).assertIsDisplayed()
        compose.onNodeWithText("Schließen").performClick()
        assertGone("Kein Browser gefunden.")
    }

    /** The licences of other people's work ask for their notices and texts in the app, not only for their names. */
    @Test
    fun theFullLicenceTextsAreOneTapAway() {
        showSettings()
        compose.onNodeWithText(ABOUT_LICENSE_TEXTS).performScrollTo().performClick()
        assertEquals(1, openedLicenses)
        assertTrue("Vorlagen der Spiele" in ABOUT_LICENSES)
    }

    @Test
    fun withoutTheCreditOnlyItsLinesGo() {
        show { AboutSection(onLicenses = {}, showTrainerCredit = false) }
        assertGone(TRAINER_NAME)
        assertGone(TRAINER_NOTE)
        assertGone(TRAINER_WEBSITE)
        listOf(ABOUT_APPROACHES, ABOUT_ORIGIN, ABOUT_LICENSES, GITHUB).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun theSwitchForSourceLinksIsUnderContentAndSaved() {
        showSettings()
        compose.onNodeWithText(SOURCE_LINKS).performScrollTo().assertIsOff()
        assertTrue(top("Inhalte") < top(SOURCE_LINKS))
        assertTrue(top(SOURCE_LINKS) < top("Kommentare und Rückmeldung"))
        compose.onNodeWithText(
            "Quellen unter Artikeln, Fragen und Übungen öffnen sich beim Antippen im Browser, meist bei doi.org oder auf " +
                "amtlichen Seiten. Ausgeschaltet geht die App dafür nie ins Internet.",
        ).assertIsDisplayed()

        compose.onNodeWithText(SOURCE_LINKS).performClick().assertIsOn()
        assertTrue(container.settings.current.sourceLinks)
        compose.onNodeWithText(SOURCE_LINKS).performClick().assertIsOff()
        assertEquals(false, container.settings.current.sourceLinks)
    }

    @Test
    fun theLibraryRowOnlyComesWithItsWay() {
        var openedLibrary = 0
        var withLibrary by mutableStateOf(false)
        show { SettingsRoute(onBack = {}, onComments = {}, onLicenses = {}, onLibrary = if (withLibrary) ({ openedLibrary++ }) else null) }
        compose.onNodeWithText(SOURCE_LINKS).performScrollTo()
        assertGone(LIBRARY)

        withLibrary = true
        compose.onNodeWithText(LIBRARY).performScrollTo().performClick()
        assertEquals(1, openedLibrary)
        assertTrue(top("Inhalte") < top(LIBRARY))
        assertTrue(top(LIBRARY) < top(SOURCE_LINKS))
    }

    @Test
    fun resettingSaysThatTheTickedStepsGoToo() {
        showSettings()
        compose.onNodeWithText("Lernfortschritt zurücksetzen").performScrollTo().performClick()
        compose.onNodeWithText("die abgehakten Übungsschritte", substring = true).assertIsDisplayed()
        compose.onNodeWithText("angefangene Spiele", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
    }

    private companion object {
        const val GITHUB = "Projekt auf GitHub öffnen"
        const val SOURCE_LINKS = "Quellen als Links"
        const val LIBRARY = "Bibliothek: Inhalte und Quellen"
    }
}
