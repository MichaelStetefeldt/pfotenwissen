package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackProfile
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures.ARTICLE
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures.ARTICLE_TITLE
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures.CAR
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures.DOWN
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures.SIT
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "Üben": the list and the exercise page on the app's own data, from the bundled pack to the ticks in the database. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PracticeScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var app: AppContainer
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val opened = mutableListOf<String>()
    private val openedArticles = mutableListOf<String>()
    private var libraryOpened = 0
    private var commentsOpened = 0

    /** A new value builds the page anew, with a new ViewModel, as after leaving it and coming back. */
    private var page by mutableIntStateOf(0)

    /** false: the page is left. */
    private var shown by mutableStateOf(true)

    /** The view the page sits in (its window keeps the screen on). */
    private var view: View? = null

    @After
    fun tearDown() {
        if (::app.isInitialized) app.database.close()
    }

    private fun start(bundled: ContentPack? = PracticeFixtures.pack()) {
        app = PracticeFixtures.app(context, bundled)
    }

    private fun showList() = compose.setContent {
        PfotenwissenTheme {
            CompositionLocalProvider(LocalAppContainer provides app) {
                PracticeRoute(onOpen = { opened += it }, onLibrary = { libraryOpened++ }, onSettings = {})
            }
        }
    }

    private fun showExercise(id: String = SIT, title: String = "Sitz") {
        compose.setContent {
            view = LocalView.current
            PfotenwissenTheme {
                CompositionLocalProvider(LocalAppContainer provides app) {
                    if (shown) {
                        key(page) {
                            val owner = remember { PageOwner() }
                            DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
                            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                                ExerciseRoute(exerciseId = id, onBack = {}, onOpenArticle = { openedArticles += it }, onComments = { commentsOpened++ })
                            }
                        }
                    }
                }
            }
        }
        waitFor(title)
    }

    private class PageOwner : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitUntilDone(id: String, expected: Set<String>) = compose.waitUntil(timeoutMillis = 10_000) {
        runBlocking { app.exercises.observeDoneSteps(id).first() } == expected
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    /** The database has a tick first; the page shows it with the next value of its flow, a moment later. */
    private fun waitUntilShownAsDone(title: String) {
        scrollTo(title)
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasText(title) and SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** The line of a step: number, title and checkbox are one control. */
    private fun stepLine(title: String): SemanticsNodeInteraction {
        scrollTo(title)
        return compose.onNode(hasText(title) and SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState))
    }

    /** In the unmerged tree: a live region inside a merged line counts too. */
    private fun liveRegions() =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion), useUnmergedTree = true).fetchSemanticsNodes()

    @Test
    fun theListShowsTheChaptersWithTheirExercisesAndHowFarTheUserIs() {
        start()
        runBlocking {
            app.exercises.setStepDone(SIT, "s1", true)
            app.exercises.setStepDone(DOWN, "s1", true)
            app.exercises.setStepDone(DOWN, "s2", true)
        }
        showList()
        waitFor("1 von 3 Schritten")
        // M9, word for word.
        compose.onNodeWithText(
            "Übungspläne zum Mitmachen, Schritt für Schritt. Hak ab, was klappt. Die Pläne hat Pfotenwissen selbst zusammengestellt " +
                "und mit Fachliteratur abgeglichen. Fachlich gegengelesen sind sie noch nicht.",
        ).assertExists()
        compose.onNodeWithText(ALL_STEPS_DONE).assertExists()
        compose.onNodeWithText("Noch nicht begonnen").assertExists()
        assertEquals(0, compose.onAllNodes(hasText("Leine & Spaziergang")).fetchSemanticsNodes().size, "a chapter without exercises")

        // The chapters in the pack's order, each with its exercises in the authors' order.
        val order = listOf("Signale & Grundgehorsam", "Sitz", "Platz", "Alltag & Zusammenleben", "Autofahren")
        val tops = order.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
        assertEquals(tops.sorted(), tops, order.toString())

        compose.onNodeWithText("Autofahren").performClick()
        assertEquals(listOf(CAR), opened)
    }

    @Test
    fun withoutExercisesTheListLeadsToTheLibrary() {
        start(PracticeFixtures.pack(withExercises = false))
        showList()
        waitFor("Noch keine Übungen")
        compose.onNodeWithText("Zur Bibliothek").performClick()
        assertEquals(1, libraryOpened)
    }

    @Test
    fun withoutAnyContentTheListLeadsToTheLibrary() {
        start(bundled = null)
        showList()
        waitFor("Noch keine Übungen")
        compose.onNodeWithText("Zur Bibliothek").performClick()
        assertEquals(1, libraryOpened)
    }

    @Test
    fun aTickIsSavedAtOnceAndIsStillThereWhenThePageIsBuiltAgain() {
        start()
        showExercise()
        stepLine("Handzeichen").assertIsOff().performClick()
        waitUntilDone(SIT, setOf("s2"))

        page++
        waitFor("Sitz")
        stepLine("Handzeichen").assertIsOn()
        stepLine("Locken").assertIsOff()

        stepLine("Handzeichen").performClick()
        waitUntilDone(SIT, emptySet())
    }

    @Test
    fun aStepLineIsOneCheckboxAndItsReadButtonIsAControlOfItsOwn() {
        start()
        showExercise()
        stepLine("Locken")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assert(hasText("Schritt 1"))
            .assertHeightIsAtLeast(48.dp)
            .assert(!hasContentDescription("Schritt 1 vorlesen"))
            // "Jetzt dran" is read as text with the title; the state TalkBack hears stays the checkbox's.
            .assert(hasText("Jetzt dran"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        compose.onNodeWithContentDescription("Schritt 1 vorlesen").assertHasClickAction()
    }

    @Test
    fun theFirstOpenStepIsNowAndNoStepIsLocked() {
        start()
        showExercise()
        stepLine("Locken").assert(hasText("Jetzt dran"))

        stepLine("Wort dazu").performClick()
        waitUntilDone(SIT, setOf("s3"))
        waitUntilShownAsDone("Wort dazu")
        stepLine("Wort dazu").assertIsOn()
        stepLine("Locken").assert(hasText("Jetzt dran"))

        stepLine("Locken").performClick()
        waitUntilDone(SIT, setOf("s1", "s3"))
        scrollTo("Handzeichen")
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasText("Handzeichen") and hasText("Jetzt dran")).fetchSemanticsNodes().isNotEmpty()
        }
        stepLine("Locken").assert(!hasText("Jetzt dran"))
    }

    /**
     * The checkbox announces each tick itself, so the page adds no live region, not even for the last tick: in the
     * list it would only speak while the heading is on screen. The heading says it in words instead.
     */
    @Test
    fun theCheckboxAloneAnnouncesATickAndTheHeadingSaysWhenAllAreDone() {
        start()
        showExercise()
        scrollTo("0 von 3 Schritten geschafft")
        assertTrue(liveRegions().isEmpty())

        stepLine("Locken").performClick()
        waitFor("1 von 3 Schritten geschafft")
        assertTrue(liveRegions().isEmpty(), "no announcement after a tick")

        stepLine("Handzeichen").performClick()
        stepLine("Wort dazu").performClick()
        waitUntilDone(SIT, setOf("s1", "s2", "s3"))
        compose.waitForIdle()
        assertTrue(liveRegions().isEmpty(), "none after the last tick either")

        scrollTo(ALL_STEPS_DONE)
        compose.onNodeWithText(ALL_STEPS_DONE).assertExists()
        assertTrue(liveRegions().isEmpty(), "the heading is plain text")
        assertEquals(0, compose.onAllNodes(hasText("Jetzt dran")).fetchSemanticsNodes().size)
    }

    @Test
    fun onlyTheArticlesTheAppHasAreLinkedAndATapOpensOne() {
        start()
        showExercise()
        scrollTo(ARTICLE_TITLE)
        compose.onNodeWithText(ARTICLE_TITLE).performClick()
        assertEquals(listOf(ARTICLE), openedArticles)
    }

    @Test
    fun anExerciseWhoseArticlesAreMissingHasNoArticleList() {
        start()
        showExercise(DOWN, title = "Platz")
        scrollTo("Übungs-ID: $DOWN")
        compose.onNodeWithText("Passende Artikel").assertDoesNotExist()
    }

    /** Like under an article: off, the source is plain text; on, its link gets a row that opens in the browser. */
    @Test
    fun theSourcesFollowTheSettingQuellenAlsLinks() {
        start()
        showExercise()
        scrollTo(PracticeFixtures.SOURCE)
        assertEquals(0, compose.onAllNodes(hasText("doi.org")).fetchSemanticsNodes().size, "off: nothing to tap")

        app.settings.update { it.copy(sourceLinks = true) }
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasText("doi.org")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("doi.org")).assert(
            SemanticsMatcher("opens in the browser") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "im Browser öffnen" },
        )
    }

    @Test
    fun resetAsksFirstAndClearsOnlyThisExercise() {
        start()
        runBlocking {
            app.exercises.setStepDone(SIT, "s1", true)
            app.exercises.setStepDone(DOWN, "s1", true)
        }
        showExercise()
        scrollTo("Übung zurücksetzen")
        compose.onNodeWithText("Übung zurücksetzen").performClick()
        compose.onNodeWithText("Übung zurücksetzen?").assertExists()
        compose.onNodeWithText("Abbrechen").performClick()
        assertEquals(setOf("s1"), runBlocking { app.exercises.observeDoneSteps(SIT).first() })

        compose.onNodeWithText("Übung zurücksetzen").performClick()
        compose.onNodeWithText("Zurücksetzen").performClick()
        waitUntilDone(SIT, emptySet())
        assertEquals(setOf("s1"), runBlocking { app.exercises.observeDoneSteps(DOWN).first() }, "the other exercise keeps its ticks")
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasText("Übung zurücksetzen")).fetchSemanticsNodes().isEmpty() }
    }

    /** On Robolectric's default screen: on a wider one it keeps resizing a dialog window with a text field. */
    @Test
    @Config(qualifiers = "w320dp-h711dp-420dpi")
    fun aCommentIsSavedForTheExerciseAndThePageLeadsToIt() {
        start()
        // Name and experience were asked for before.
        app.settings.setFeedbackProfile(FeedbackProfile.None)
        showExercise()
        scrollTo("Kommentar oder andere Meinung zu dieser Übung")
        compose.onNodeWithText("Kommentar oder andere Meinung zu dieser Übung").performClick()
        compose.onNodeWithText("Kommentar zur Übung").assertExists()
        compose.onNode(hasSetTextAction()).performTextInput("Bei uns hat Schritt 2 länger gedauert.")
        compose.onNodeWithText("Speichern").performClick()

        compose.waitUntil(timeoutMillis = 10_000) { runBlocking { app.comments.observeAll().first() }.isNotEmpty() }
        val comment = runBlocking { app.comments.observeAll().first() }.single()
        assertEquals(listOf(CommentTarget.EXERCISE, SIT, "Sitz"), listOf(comment.target, comment.targetId, comment.context))
        assertEquals("Bei uns hat Schritt 2 länger gedauert.", comment.text)

        val hint = "Dein Kommentar hierzu: unter „Meine Kommentare“"
        scrollTo(hint)
        compose.onNodeWithText(hint).performClick()
        assertEquals(1, commentsOpened)
    }

    @Test
    fun theScreenStaysOnWhileTheExerciseIsOpen() {
        start()
        showExercise()
        assertTrue(view!!.keepScreenOn)
        shown = false
        compose.waitForIdle()
        assertFalse(view!!.keepScreenOn)
    }

    /** Robolectric's speech engine finishes every text at once: each reading is over before the next tap. */
    @Test
    fun aStepIsReadOnItsOwnAndLeavingThePageEndsTheReading() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.GERMAN)
        start()
        showExercise()
        val tts = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        compose.runOnUiThread { tts.onInitListener.onInit(TextToSpeech.SUCCESS) }

        scrollTo("Handzeichen")
        compose.onNodeWithContentDescription("Schritt 2 vorlesen").performClick()
        assertEquals(
            listOf("Schritt 2: Handzeichen", "Mach dieselbe Bewegung mit leerer Hand.", "Weiter, wenn: Klappt 8 von 10 Mal ohne Futter"),
            tts.spokenTextList,
        )

        compose.onNodeWithContentDescription("Vorlesen").performClick()
        val exercise = runBlocking { app.exercises.observeExercise(SIT).first() }!!
        assertEquals(ExerciseSpeech.partsFor(exercise), tts.spokenTextList.drop(3), "the button in the top bar reads it all")

        shown = false
        compose.waitForIdle()
        assertTrue(tts.isShutdown, "leaving the page ends the reading")
    }
}
