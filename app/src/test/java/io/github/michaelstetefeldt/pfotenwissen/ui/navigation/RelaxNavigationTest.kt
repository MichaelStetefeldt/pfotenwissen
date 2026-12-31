package io.github.michaelstetefeldt.pfotenwissen.ui.navigation

import android.content.Context
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.data.repo.RelaxRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SavedRelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGames
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.piles.storedMeadow
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The way through "Zum Abschalten" in the whole app: from the chips to every game, to the licence texts, and a fresh start. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class RelaxNavigationTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var app: AppContainer
    private var vibrations = 0
    private val feedback = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            vibrations++
        }
    }

    @Before
    fun setUp() {
        context.getSharedPreferences("relax", Context.MODE_PRIVATE).edit().clear().commit()
        app = PracticeFixtures.app(context)
        compose.setContent {
            PfotenwissenTheme {
                CompositionLocalProvider(LocalAppContainer provides app, LocalHapticFeedback provides feedback) { AppNavigation() }
            }
        }
        waitFor("Lernen")
    }

    @After
    fun tearDown() = app.database.close()

    private fun shown(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(timeoutMillis = 10_000) { shown(text) }

    private fun tabBarShown() = shown("Fortschritt")

    /** A tab or a chip, not the title of the page it opens. */
    private fun choice(label: String) = compose.onNode(hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))

    private fun systemBack() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

    private fun openRelax() {
        choice("Spiele").performClick()
        waitFor("Zum Abschalten")
        choice("Zum Abschalten").performClick()
        waitFor(RelaxGames.all.first().title)
    }

    private fun openSettings() {
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        waitFor("Fragen pro Runde")
    }

    @Test
    fun everyCardLeadsToItsGameAndBack() {
        openRelax()
        for (game in RelaxGames.all) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(game.title))
            compose.onNodeWithText(game.title).performClick()
            waitFor("Los geht’s")
            assertTrue(shown(game.origin.work), "${game.id}: its own start page")
            assertEquals(false, tabBarShown(), "${game.id}: no tab bar beside a game")
            systemBack()
            waitFor("Diese Spiele zählen nicht")
            choice("Zum Abschalten").assertIsSelected()
        }
    }

    @Test
    fun theChosenKindStaysWhateverWasOpenInBetween() {
        openRelax()
        choice("Lernen").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { !shown("Zum Abschalten") }
        choice("Spiele").performClick()
        waitFor("Zum Abschalten")
        choice("Zum Abschalten").assertIsSelected()
        openSettings()
        systemBack()
        waitFor("Zum Abschalten")
        choice("Zum Abschalten").assertIsSelected()
    }

    /** Its start page would only offer a new game. */
    @Test
    fun aGameWhoseVariantNoLongerExistsIsNotCalledStarted() {
        app.relax.save("leinensalat", SavedRelaxGame("alt", 5, "99"))
        openRelax()
        assertEquals(false, shown("Angefangen"))
    }

    private fun goOnWith(title: String) {
        openRelax()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title))
        compose.onNodeWithText(title).performClick()
        waitFor("Weiterspielen")
        compose.onNodeWithText("Weiterspielen", substring = true).performClick()
        compose.waitForIdle()
    }

    /** The game still fades out then, but the tap is meant for the list. */
    @Test
    fun aTapRightAfterBackIsNoMove() {
        val left = SavedRelaxGame(storedMeadow("CCCCCCCC", *Array(7) { "cccccccc" }), 5, "vorgarten")
        app.relax.save("haeufchen", left)
        goOnWith("Vorsicht, Häufchen!")
        compose.mainClock.advanceTimeBy(500)
        // In the middle: a page that goes shrinks to there.
        val field = compose.onNodeWithContentDescription("Reihe 5, Spalte 5").fetchSemanticsNode().boundsInRoot.center
        compose.mainClock.autoAdvance = false
        systemBack()
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithContentDescription("Reihe 5, Spalte 5").assertExists()
        compose.onRoot().performTouchInput { click(field) }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(left, app.relax.entry("haeufchen").saved)
    }

    /** A back gesture can rest before it lets the page go. Only then it fades out. */
    @Test
    fun aTapRightAfterALongBackGestureIsNoMove() {
        val left = SavedRelaxGame(storedMeadow("CCCCCCCC", *Array(7) { "cccccccc" }), 5, "vorgarten")
        app.relax.save("haeufchen", left)
        goOnWith("Vorsicht, Häufchen!")
        compose.mainClock.advanceTimeBy(500)
        val field = compose.onNodeWithContentDescription("Reihe 5, Spalte 5").fetchSemanticsNode().boundsInRoot.center
        val back = compose.activity.onBackPressedDispatcher
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { back.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT)) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_500)
        systemBack()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithContentDescription("Reihe 5, Spalte 5").assertExists()
        compose.onRoot().performTouchInput { click(field) }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(left, app.relax.entry("haeufchen").saved)
    }

    /** The step onto a treat in "Langer Dackel": does he glide there, and how often does the phone vibrate? */
    private fun stepOntoATreat(reduceMotion: Boolean, haptics: Boolean): Pair<Boolean, Int> {
        app.settings.update { it.copy(reduceMotion = reduceMotion, haptics = haptics) }
        app.relax.save("dackel", SavedRelaxGame("1|55|LL|65", 7, "schritt"))
        goOnWith("Langer Dackel")
        fun picture() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).captureToImage().asAndroidBitmap()

        compose.mainClock.autoAdvance = false
        // Before, a tap could still be the second half of a double tap.
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Nach rechts").performClick()
        compose.mainClock.advanceTimeBy(32)
        val first = picture()
        compose.mainClock.advanceTimeBy(500)
        return !first.sameAs(picture()) to vibrations
    }

    @Test
    fun theseGamesKeepStillIfTheSettingsSaySo() = assertEquals(false to 0, stepOntoATreat(reduceMotion = true, haptics = false))

    @Test
    fun theseGamesMoveAndVibrateIfTheSettingsSaySo() = assertEquals(true to 1, stepOntoATreat(reduceMotion = false, haptics = true))

    @Test
    fun resettingTheProgressForgetsTheseGamesToo() {
        val (first, second) = RelaxGames.all
        app.relax.save(first.id, SavedRelaxGame("stand", 5, first.variants.firstOrNull()?.id))
        app.relax.record(second.id, RelaxOutcome("Fertig", solved = true, value = 3))
        openRelax()
        waitFor("Angefangen")
        openSettings()
        compose.onNodeWithText("Lernfortschritt zurücksetzen").performScrollTo().performClick()
        compose.onNodeWithText("Zurücksetzen").performClick()
        waitFor("Fortschritt wurde zurückgesetzt.")
        assertTrue(app.relax.entries.value.isEmpty())
        assertTrue(RelaxRepository(context).entries.value.isEmpty(), "also after a restart")
        systemBack()
        waitFor("Zum Abschalten")
        assertEquals(false, shown("Angefangen"))
    }

    @Test
    fun theLicenceTextsOpenFromTheSettings() {
        openRelax()
        openSettings()
        compose.onNodeWithText("Lizenztexte anzeigen").performScrollTo().performClick()
        waitFor("Fremde Bestandteile und ihre Lizenzen")
        assertEquals(false, tabBarShown())
        systemBack()
        waitFor("Lizenztexte anzeigen")
    }
}
