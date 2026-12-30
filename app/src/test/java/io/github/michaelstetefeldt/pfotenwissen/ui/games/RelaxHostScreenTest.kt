package io.github.michaelstetefeldt.pfotenwissen.ui.games

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.data.repo.RelaxRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SavedRelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGames
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The frame around the games "Zum Abschalten": choosing, starting, leaving, going on and the result. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class RelaxHostScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val game = RelaxGames.byId("leinensalat")!!
    private lateinit var relax: RelaxRepository
    private var seeds = 100L
    private var closed = 0

    @Before
    fun setUp() {
        context.getSharedPreferences("relax", Context.MODE_PRIVATE).edit().clear().commit()
        relax = RelaxRepository(context)
    }

    private fun viewModel(id: String = game.id) = RelaxHostViewModel(relax, id) { seeds++ }

    private val RelaxHostViewModel.intro get() = state.value as RelaxHostState.Intro
    private val RelaxHostViewModel.session: RelaxSession get() = (state.value as RelaxHostState.Playing).session

    private fun show(vm: RelaxHostViewModel) = compose.setContent {
        val state by vm.state.collectAsState()
        PfotenwissenTheme { RelaxHostScreen(vm.game, state, GameSettings(reduceMotion = false, haptics = false), vm::choose, vm::start, vm::resume, onClose = { closed++ }) }
    }

    private fun count(text: String) = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().size
    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    @Test
    fun theFirstTimeTheRulesComeBeforeTheStart() {
        show(viewModel())
        compose.onNodeWithText(game.howTo).assertIsDisplayed()
        compose.onNodeWithText("6 Hunde").performScrollTo().assertIsSelected()
        assertTrue(top(game.howTo) < top("Los geht’s"))
        assertEquals(0, count("Weiterspielen"))
        assertEquals(0, count(game.emoji), "decoration, not for TalkBack")
        compose.onNodeWithText("Spielregeln nach „Untangle“ von Simon Tatham (MIT-Lizenz).").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whoKnowsTheGameSeesTheButtonsFirst() {
        relax.record(game.id, RelaxOutcome("Fertig", solved = true))
        relax.save(game.id, SavedRelaxGame("stand", 5, "15"))
        show(viewModel())
        compose.onNodeWithText("Entwirrt: 1").assertIsDisplayed()
        compose.onNodeWithText("Weiterspielen: 15 Hunde").assertIsDisplayed()
        compose.onNodeWithText("Neues Spiel").performScrollTo().assertIsDisplayed()
        assertTrue(top("Neues Spiel") < top(game.howTo))
        assertEquals(0, count("Los geht’s"))
    }

    @Test
    fun theChoiceIsKeptForTheNextTime() {
        val vm = viewModel()
        show(vm)
        compose.onNodeWithText("10 Hunde").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Los geht’s").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("10", vm.session.variant?.id)
        assertEquals("10", viewModel().intro.variant?.id)
        assertEquals("10", RelaxHostViewModel(RelaxRepository(context), game.id).intro.variant?.id)
    }

    @Test
    fun aGameThatWasLeftGoesOn() {
        val first = viewModel().apply { start() }
        assertNull(first.session.saved)
        first.session.save("eins")
        first.session.save("zwei")
        assertEquals("zwei", first.session.saved, "a rotated screen starts from here")

        val second = viewModel()
        assertTrue(second.intro.started)
        second.resume()
        assertEquals("zwei", second.session.saved)
        assertEquals(first.session.seed, second.session.seed)
        assertEquals(first.session.variant, second.session.variant)
    }

    /** "Neues Spiel" tapped by mistake: until the first move the old game can still go on. */
    @Test
    fun aNewGameReplacesTheOldOneWithItsFirstMove() {
        relax.save(game.id, SavedRelaxGame("alt", 5, "15"))
        val vm = viewModel().apply { start() }
        assertEquals("6", vm.session.variant?.id)
        assertEquals("alt", relax.entry(game.id).saved?.state)
        vm.session.save("neu")
        assertEquals(SavedRelaxGame("neu", vm.session.seed, "6"), relax.entry(game.id).saved)
    }

    @Test
    fun theEndShowsTheResultAndCountsOnce() {
        val vm = viewModel().apply { start() }
        show(vm)
        val session = vm.session
        session.save("fast")
        compose.runOnIdle {
            session.finish(RelaxOutcome("Alle Leinen sind frei!", solved = true, detail = "Mit 24 Zügen"))
            session.finish(RelaxOutcome("Noch einmal", solved = true))
            session.save("zu spät")
        }
        compose.onNodeWithText("Alle Leinen sind frei!").assertIsDisplayed()
        compose.onNodeWithText("Mit 24 Zügen").assertIsDisplayed()
        compose.onNodeWithText("Entwirrt: 1").assertIsDisplayed()
        assertEquals(0, count("Wochenziel"))
        assertEquals(0, count("🎉"), "decoration, not for TalkBack")
        assertEquals(1, relax.entry(game.id).record.solved)
        assertNull(relax.entry(game.id).saved)

        // The second half of a double tap on the last button of the game must not skip the result.
        assertEquals(1, compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Ergebnis")).fetchSemanticsNodes().size)
        compose.onNodeWithText("Nochmal").performClick()
        compose.onNodeWithText("Fertig").performClick()
        compose.waitForIdle()
        assertTrue(vm.state.value is RelaxHostState.Result)
        assertEquals(0, closed)

        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Nochmal").performClick()
        compose.waitForIdle()
        assertTrue(vm.session !== session)
    }

    /** Going on with the 15 dogs, although another size is selected for the next new game. */
    @Test
    fun againStaysWithTheVariantJustPlayed() {
        relax.save(game.id, SavedRelaxGame("stand", 5, "15"))
        val vm = viewModel().apply { resume() }
        vm.session.finish(RelaxOutcome("Fertig", solved = true))
        vm.start()
        assertEquals("15", vm.session.variant?.id)
        assertEquals("6", viewModel().intro.variant?.id)
    }

    @Test
    fun pickingAVariantIsNotPlayingYet() {
        viewModel().choose(game.variants.last())
        assertFalse(viewModel().intro.known, "the rules still come first")
        relax.save(game.id, SavedRelaxGame("stand", 5, "15"))
        assertTrue(viewModel().intro.known)
    }

    @Test
    fun aStoredVariantThatNoLongerExistsStartsANewGame() {
        relax.chooseVariant(game.id, "99")
        relax.save(game.id, SavedRelaxGame("alt", 5, "99"))
        val vm = viewModel()
        assertEquals("6", vm.intro.variant?.id)
        assertFalse(vm.intro.started, "nothing to go on with")
        vm.resume()
        assertNull(vm.session.saved)
        assertEquals("6", vm.session.variant?.id)
    }

    @Test
    fun anUnknownGameSaysSo() {
        val vm = viewModel("gibt-es-nicht")
        vm.start()
        vm.resume()
        show(vm)
        compose.onNodeWithText("Dieses Spiel gibt es (noch) nicht.").assertIsDisplayed()
    }
}
