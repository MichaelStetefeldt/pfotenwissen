package io.github.michaelstetefeldt.pfotenwissen.ui.games

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.data.repo.RelaxEntry
import io.github.michaelstetefeldt.pfotenwissen.data.repo.RelaxRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SavedRelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGames
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.piles.storedMeadow
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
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

    private fun show(vm: RelaxHostViewModel) = compose.setContent { Screen(vm) }

    @Composable
    private fun Screen(vm: RelaxHostViewModel) {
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

    /** Some rules are longer than a small phone is high: nobody would look for the button below the edge. */
    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun theFirstTimeTheStartStaysInSight() {
        val games = RelaxGames.all.map { viewModel(it.id) }
        var index by mutableIntStateOf(0)
        compose.setContent {
            val vm = games[index]
            val state by vm.state.collectAsState()
            key(index) {
                PfotenwissenTheme { RelaxHostScreen(vm.game, state, GameSettings(reduceMotion = false, haptics = false), vm::choose, vm::start, vm::resume, onClose = {}) }
            }
        }
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        for (i in games.indices) {
            index = i
            compose.waitForIdle()
            val button = compose.onNodeWithText("Los geht’s").getUnclippedBoundsInRoot()
            assertTrue(button.bottom <= screen.bottom, "${games[i].game?.title}: $button in $screen")
        }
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
        compose.onNodeWithText("Los geht’s").performClick()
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

    /** In "Leckerli 2048" only a board on which nothing moves any more has a result. Whoever leaves before has points all the same. */
    @Test
    fun whatWasReachedInTheReplacedGameStillCounts() {
        val id = "leckerli2048"
        relax.save(id, SavedRelaxGame("1|1023|20480:b100000000000000", 5, null))
        val vm = viewModel(id).apply { start() }
        assertEquals(RelaxRecord(), relax.entry(id).record, "it can still go on")
        vm.session.save("neu")
        vm.session.save("weiter")
        assertEquals(RelaxEntry(RelaxRecord(solved = 1, best = 20480), saved = SavedRelaxGame("weiter", vm.session.seed, null)), relax.entry(id))
        assertEquals("Bestwert: 20480 Punkte", viewModel(id).intro.recordLine)
    }

    /** In "Langer Dackel", "Gemütlich" stores nothing while he walks: "Feierabend" may come before the first stored move. */
    @Test
    fun whatWasReachedCountsEvenIfTheNewGameEndsBeforeItIsStored() {
        relax.save("dackel", SavedRelaxGame("1|55|LLLLLLLLLDL|00", 5, "schritt"))
        val vm = viewModel("dackel").apply { start() }
        vm.session.finish(RelaxOutcome("Dein Dackel ist 3 Felder lang!", solved = false, value = 3))
        assertEquals(RelaxEntry(RelaxRecord(best = 12)), relax.entry("dackel"))
        val result = vm.state.value as RelaxHostState.Result
        assertEquals("Längster Dackel: 12 Felder", result.recordLine)
        assertFalse(result.newBest, "3 fields are no record")
    }

    /** In "Vorsicht, Häufchen!" no move can be taken back, and the first one of a new game drops the one that was left. */
    @Test
    fun aDoubleTapOnTheStartIsNoMove() {
        val left = SavedRelaxGame(storedMeadow("CCCCCCCC", "cooooooo"), 5, "vorgarten")
        relax.save("haeufchen", left)
        show(viewModel("haeufchen"))
        val button = compose.onNodeWithText("Neues Spiel").performScrollTo()
        val finger = button.fetchSemanticsNode().boundsInRoot.center
        fun tap() = compose.onRoot().performTouchInput { click(finger) }

        compose.mainClock.autoAdvance = false
        tap()
        compose.mainClock.advanceTimeBy(150)
        compose.onNodeWithText("Noch 8 Häufchen").assertIsDisplayed()
        tap()
        compose.mainClock.advanceTimeBy(100)
        assertEquals(left, relax.entry("haeufchen").saved)

        compose.mainClock.advanceTimeBy(300)
        tap()
        compose.mainClock.advanceTimeBy(100)
        assertNotEquals(left, relax.entry("haeufchen").saved, "a tap a little later is a move")
    }

    /** The navigation can leave a page behind that is in sight but never resumed again: a back gesture that ends at once does it. */
    @Test
    fun aPageThatIsNoLongerResumedCanStillBePlayed() {
        val page = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        page.lifecycle.currentState = Lifecycle.State.RESUMED
        val left = SavedRelaxGame(storedMeadow("CCCCCCCC", "cooooooo"), 5, "vorgarten")
        relax.save("haeufchen", left)
        val vm = viewModel("haeufchen").apply { resume() }
        compose.setContent { CompositionLocalProvider(LocalLifecycleOwner provides page) { Screen(vm) } }
        fun tap() = compose.onNodeWithContentDescription("Reihe 2, Spalte 1").performTouchInput { click() }

        compose.mainClock.autoAdvance = false
        page.lifecycle.currentState = Lifecycle.State.STARTED
        compose.mainClock.advanceTimeBy(700)
        tap()
        compose.mainClock.advanceTimeBy(100)
        assertEquals(left, relax.entry("haeufchen").saved, "it may still be fading out")

        compose.mainClock.advanceTimeBy(300)
        tap()
        compose.mainClock.advanceTimeBy(100)
        assertNotEquals(left, relax.entry("haeufchen").saved)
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
