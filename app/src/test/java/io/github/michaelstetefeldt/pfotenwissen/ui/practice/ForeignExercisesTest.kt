package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackCategory
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackExercise
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackQuestion
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackTopic
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures.SIT
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.text.Bidi
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * An exercise of a pack that is not Pfotenwissen's own, here imported from a file into the official chapter "Signale":
 * the list shows it after Pfotenwissen's exercises, and list and page name its pack - under the intro that says
 * Pfotenwissen put the plans together. The line says only what the app knows: the way the pack came (not from the
 * official library), not who made it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class ForeignExercisesTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var app: AppContainer
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val foreignId = "eigene-ue-001"
    private val note = foreignPackNote("Eigene Übungen")

    /** "eigene-…" sorts before the bundled pack "test": by pack id alone its exercise would come first. */
    private val foreignPack = ContentPack(
        id = "eigene-uebungen", version = 1, title = "Eigene Übungen", topic = PackTopic("hundeerziehung", "Hundeerziehung"),
        categories = listOf(PackCategory("signale", "Signale & Grundgehorsam")),
        questions = List(2) { i -> PackQuestion("eigene-q-$i", "signale", "Frage $i?", listOf("A", "B"), listOf(0)) },
        exercises = listOf(
            PackExercise(
                foreignId, "signale", "Bleib aus der Hundeschule", goal = "Dein Hund bleibt liegen, bis du zurück bist.",
                steps = listOf(ExerciseStep("s1", "Kurz", "Geh einen Schritt weg und gleich zurück.")), basis = "mehrere kontrollierte Studien",
            ),
        ),
    )

    @After
    fun tearDown() {
        if (::app.isInitialized) app.database.close()
    }

    private fun start() {
        app = PracticeFixtures.app(context)
        val imported = runBlocking { app.content.importFile(ContentJson.encodePack(foreignPack).encodeToByteArray()) }
        assertTrue(imported.isSuccess, imported.toString())
    }

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        PfotenwissenTheme { CompositionLocalProvider(LocalAppContainer provides app) { content() } }
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun theListShowsAForeignExerciseAfterTheOwnOnesWithItsPack() {
        start()
        show { PracticeRoute(onOpen = {}, onLibrary = {}, onSettings = {}) }
        waitFor("Bleib aus der Hundeschule")

        val order = listOf("Signale & Grundgehorsam", "Sitz", "Platz", "Bleib aus der Hundeschule", "Alltag & Zusammenleben")
        val tops = order.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops, order.toString())
        compose.onNode(hasText("Bleib aus der Hundeschule") and hasClickAction()).assert(hasText(note))
        for (own in listOf("Sitz", "Platz", "Autofahren")) {
            compose.onNode(hasText(own) and hasClickAction()).assert(!hasText("nicht aus der offiziellen Bibliothek", substring = true))
        }
    }

    @Test
    fun itsPageNamesThePackRightUnderTheTitle() {
        start()
        show { ExerciseRoute(exerciseId = foreignId, onBack = {}, onOpenArticle = {}, onComments = {}) }
        waitFor("Bleib aus der Hundeschule")
        val title = compose.onNodeWithText("Bleib aus der Hundeschule").getUnclippedBoundsInRoot()
        val line = compose.onNodeWithText(note).getUnclippedBoundsInRoot()
        assertTrue(line.top >= title.bottom && line.top < title.bottom + (title.bottom - title.top), "$title / $line")
    }

    /**
     * "Vorlesen" says it as well, right after the title, as the page shows it: the reading ends with "Grundlage: …".
     * Robolectric's speech engine finishes every text at once.
     */
    @Test
    fun readingTheExerciseAloudNamesThePackRightAfterTheTitle() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.GERMAN)
        start()
        show { ExerciseRoute(exerciseId = foreignId, onBack = {}, onOpenArticle = {}, onComments = {}) }
        waitFor("Bleib aus der Hundeschule")
        val tts = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        compose.runOnUiThread { tts.onInitListener.onInit(TextToSpeech.SUCCESS) }

        compose.onNodeWithContentDescription("Vorlesen").performClick()
        assertEquals(
            listOf(
                "Bleib aus der Hundeschule",
                "Aus dem Paket „Eigene Übungen“ – nicht aus der offiziellen Bibliothek.",
                "Ziel: Dein Hund bleibt liegen, bis du zurück bist.",
                "Schritt 1: Kurz",
                "Geh einen Schritt weg und gleich zurück.",
                "Grundlage: mehrere kontrollierte Studien",
            ),
            tts.spokenTextList,
        )
    }

    @Test
    fun anOwnExerciseHasNoSuchLine() {
        start()
        show { ExerciseRoute(exerciseId = SIT, onBack = {}, onOpenArticle = {}, onComments = {}) }
        waitFor("Sitz")
        assertEquals(0, compose.onAllNodes(hasText("nicht aus der offiziellen Bibliothek", substring = true)).fetchSemanticsNodes().size)
    }

    /** The title is the pack's: no character in it may turn "nicht aus der offiziellen Bibliothek" around or hide it. */
    @Test
    fun nothingInThePackTitleChangesTheRestOfTheLine() {
        assertEquals("Aus dem Paket „\u2068Eigene Übungen\u2069“ – nicht aus der offiziellen Bibliothek", note)
        // Overrides, an early end of the isolate, line breaks and invisible characters go.
        assertEquals(foreignPackNote("Pfotenwissen Grundwissen"), foreignPackNote("Pfoten\u200Bwissen\u2069\u202E Grund\u00ADwissen\n"))
        // Read aloud, the line is the same, without the isolates.
        assertEquals(
            "Aus dem Paket „Pfotenwissen Grundwissen“ – nicht aus der offiziellen Bibliothek.",
            foreignPackSpoken("Pfoten\u200Bwissen\u2069\u202E Grund\u00ADwissen\n"),
        )
        val tail = " – nicht aus der offiziellen Bibliothek"
        for (title in listOf("Ziv\u202E", "\u2067Hundeschule", "\u05D0\u05D1 Schule \u05D2", "\u0627\u0644\u0645\u0631\u062C\u0639", "X\u2069\u202EY")) {
            val shown = foreignPackNote(title)
            assertTrue(shown.endsWith(tail), shown)
            val bidi = Bidi(shown, Bidi.DIRECTION_LEFT_TO_RIGHT)
            val start = shown.length - tail.length
            assertTrue((start until shown.length).all { bidi.getLevelAt(it) == 0 }, "${title.map { "%04X".format(it.code) }}: left to right")
        }
    }
}
