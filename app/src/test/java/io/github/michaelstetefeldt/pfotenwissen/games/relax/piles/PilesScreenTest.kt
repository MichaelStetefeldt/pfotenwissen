package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostState
import io.github.michaelstetefeldt.pfotenwissen.ui.noop
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The game as players meet it: what the fields say and offer, what is stored and how it ends. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PilesScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val saves = mutableListOf<String>()
    private val outcomes = mutableListOf<RelaxOutcome>()
    private val vibrations = mutableListOf<HapticFeedbackType>()

    private var session by mutableStateOf<RelaxSession?>(null)
    /** Another number builds the whole screen anew. */
    private var visit by mutableIntStateOf(0)
    private var settings by mutableStateOf(GameSettings(reduceMotion = false, haptics = true))
    private var window by mutableStateOf<Modifier>(Modifier.fillMaxSize())

    /** Starts a game, also after another one in the same test. */
    private fun play(saved: String? = null, size: MeadowSize = MeadowSize.FRONT_GARDEN) {
        saves.clear()
        outcomes.clear()
        vibrations.clear()
        session = RelaxSession(SEED, PilesGame.variants.single { it.id == size.id }, saved, onSave = { saves += it }, onFinish = { outcomes += it })
        if (visit++ == 0) {
            val haptics = object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    vibrations += hapticFeedbackType
                }
            }
            compose.setContent {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    PfotenwissenTheme {
                        key(visit) {
                            Box(window) { RelaxHostScreen(PilesGame, RelaxHostState.Playing(session!!), settings, {}, noop, noop, noop) }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun field(row: Int, column: Int) = compose.onNodeWithContentDescription("Reihe $row, Spalte $column")

    private fun stateOf(row: Int, column: Int): String = field(row, column).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    /** The names of what TalkBack offers on a field: tapping, holding and the actions of its menu. */
    private fun offers(row: Int, column: Int): List<String?> = field(row, column).fetchSemanticsNode().config.let { config ->
        listOf(config.getOrNull(SemanticsActions.OnClick)?.label, config.getOrNull(SemanticsActions.OnLongClick)?.label) +
            config.getOrNull(SemanticsActions.CustomActions).orEmpty().map { it.label }
    }

    private fun tap(row: Int, column: Int) {
        field(row, column).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun choose(row: Int, column: Int, action: String) {
        field(row, column).performCustomAccessibilityActionWithLabel(action)
        compose.waitForIdle()
    }

    private fun shown(text: String) = compose.onNodeWithText(text).assertIsDisplayed()

    /** The texts TalkBack reads out by itself. */
    private fun announced(): List<String> =
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].single().text }

    private fun waitForTheResult() = compose.mainClock.advanceTimeBy(1_000)

    // --- Playing -----------------------------------------------------------------------------------------------------

    /** Like somebody who only hears the meadow: what the fields say decides, and only what they offer is used. */
    @Test
    fun aWholeMeadowThroughTalkBack() {
        play()
        assertEquals((1..8).flatMap { row -> (1..8).map { "Reihe $row, Spalte $it" } }, everyField { it[SemanticsProperties.ContentDescription].single() })
        tap(4, 4)
        var moves = 1
        while (true) {
            val states = everyField { it[SemanticsProperties.StateDescription] }
            if ("zu" !in states) break
            val (index, action) = assertNotNull(sureMove(states), "no sure move left: $states")
            val row = index / 8 + 1
            val column = index % 8 + 1
            if (action in offers(row, column).drop(2)) choose(row, column, action) else {
                assertEquals(action, offers(row, column).first())
                tap(row, column)
            }
            assertEquals(++moves, saves.size)
        }
        waitForTheResult()
        assertEquals(listOf(RelaxOutcome("Geschafft – und die Schuhe sind sauber!", solved = true)), outcomes)
    }

    private fun <T> everyField(value: (SemanticsConfiguration) -> T): List<T> =
        compose.onAllNodes(hasContentDescription("Reihe", substring = true)).fetchSemanticsNodes().map { value(it.config) }

    /** Around a number either everything is found, or everything that is still closed hides a pile. */
    private fun sureMove(states: List<String>): Pair<Int, String>? {
        for ((index, state) in states.withIndex()) {
            val number = Regex("offen, (\\d) Häufchen rundherum").matchEntire(state)?.groupValues?.get(1)?.toInt() ?: continue
            val around = MeadowSize.FRONT_GARDEN.around(index)
            val closed = around.filter { states[it] == "zu" }
            val found = around.count { states[it] == "Beutel" }
            if (closed.isEmpty()) continue
            if (found == number) return index to "Rundherum nachsehen"
            if (found + closed.size == number) return closed.first() to "Beutel hinlegen"
        }
        return null
    }

    @Test
    fun everyFieldSaysWhatItIsAndWhatCanBeDone() {
        play(storedMeadow("OCcccccc", "ooBccccc", "oooccccc", "oooccccc", "cccccccc", "cccccccc", "cccccccc", "CCCCCccc"))
        shown("Noch 6 Häufchen")
        shown("Reingetreten: 1")
        compose.onNodeWithText("Nachsehen").assertIsSelected()
        assertEquals("Häufchen, hineingetreten" to NOTHING, stateOf(1, 1) to offers(1, 1))
        assertEquals("zu" to listOf("Nachsehen", "Beutel hinlegen", "Beutel hinlegen"), stateOf(1, 2) to offers(1, 2))
        assertEquals("Beutel" to listOf("Nachsehen", "Beutel wegnehmen", "Beutel wegnehmen"), stateOf(2, 3) to offers(2, 3))
        assertEquals("offen, nichts rundherum" to NOTHING, stateOf(3, 1) to offers(3, 1))
        assertEquals("offen, 3 Häufchen rundherum" to NOTHING, stateOf(2, 2) to offers(2, 2), "only two of the three are found")
        assertEquals("offen, 1 Häufchen rundherum" to listOf("Rundherum nachsehen", null), stateOf(3, 3) to offers(3, 3))

        shown("Gedrückt halten: Beutel hinlegen")
        compose.onNodeWithText("Beutel").performClick()
        shown("Gedrückt halten: nachsehen")
        assertEquals(emptyList(), announced())
        assertEquals(listOf("Beutel hinlegen", "Nachsehen", "Nachsehen"), offers(1, 2))
        assertEquals(listOf("Beutel wegnehmen", "Nachsehen", "Nachsehen"), offers(2, 3))
        assertEquals(listOf("Rundherum nachsehen", null), offers(3, 3))
        assertEquals(emptyList(), saves, "the switch is no move")
    }

    @Test
    fun aNumberOpensTheRestAroundIt() {
        play(storedMeadow("BBCCCCCC", "cooooooc"))
        assertEquals(NOTHING, offers(2, 2))
        choose(1, 3, "Beutel hinlegen")
        assertEquals(emptyList(), announced())
        assertEquals("Rundherum nachsehen", offers(2, 2).first())
        tap(2, 2)
        assertEquals("offen, 2 Häufchen rundherum", stateOf(2, 1))
        assertEquals(listOf("1 Feld geöffnet."), announced())
        assertEquals(NOTHING, offers(2, 2))
    }

    @Test
    fun aBagIsNotSteppedOnByMistake() {
        play(storedMeadow("BCCCCCCC", "cooooooo"))
        tap(1, 1)
        assertEquals("Beutel", stateOf(1, 1))
        assertEquals(listOf("Hier liegt ein Beutel. Halten nimmt ihn weg."), announced())
        compose.onNodeWithText("Beutel").performClick()
        assertEquals(emptyList(), announced())
        choose(1, 1, "Nachsehen")
        assertEquals(listOf("Hier liegt ein Beutel. Antippen nimmt ihn weg."), announced())
        assertEquals(emptyList(), saves)
        tap(1, 1)
        assertEquals("zu", stateOf(1, 1))
    }

    @Test
    fun moreBagsThanPiles() {
        play()
        for (column in 1..7) choose(1, column, "Beutel hinlegen")
        shown("Noch 1 Häufchen")
        assertEquals(emptyList(), announced(), "everybody expects a bag to count")
        for (column in 1..2) choose(2, column, "Beutel hinlegen")
        shown("1 Beutel zu viel")
        choose(2, 3, "Beutel hinlegen")
        shown("2 Beutel zu viel")
        assertEquals(listOf("2 Beutel zu viel"), announced())
        for (column in 1..3) choose(1, column, "Beutel wegnehmen")
        shown("Noch 1 Häufchen")
    }

    @Test
    fun theLastBagIsNotTheEnd() {
        play(storedMeadow("BBBBBBBC", "cccooooo"))
        choose(1, 8, "Beutel hinlegen")
        shown("Noch 0 Häufchen")
        assertEquals(listOf("Öffne noch 3 saubere Felder, dann ist alles abgesucht."), announced())
        tap(2, 1)
        shown("Öffne noch 2 saubere Felder, dann ist alles abgesucht.")
        assertEquals(emptyList(), announced(), "nobody needs to hear every number")
        assertEquals(emptyList(), outcomes)
    }

    // --- Stepping in and the end -------------------------------------------------------------------------------------

    @Test
    fun steppingInGoesOnAndIsCounted() {
        play(storedMeadow("CCCCCCCC", "cooooooo"))
        assertTrue(compose.onAllNodes(hasText("Reingetreten", substring = true)).fetchSemanticsNodes().isEmpty())
        tap(1, 1)
        assertEquals("Häufchen, hineingetreten", stateOf(1, 1))
        shown("Noch 7 Häufchen")
        shown("Reingetreten: 1")
        val first = announced().single()
        assertEquals("Ups, reingetreten. Schuhe abwischen, weiter geht’s.", first)
        assertEquals(listOf(HapticFeedbackType.Reject), vibrations)
        tap(1, 2)
        assertEquals(first, announced().single().trim())
        assertNotEquals(first, announced().single(), "TalkBack reads it again only if it is another text")
        tap(2, 1)
        waitForTheResult()
        assertEquals(listOf(RelaxOutcome("Geschafft!", solved = true, detail = "2-mal reingetreten")), outcomes)

        play(storedMeadow("OCCCCCCC", "cooooooo"))
        tap(2, 1)
        waitForTheResult()
        assertEquals(listOf(RelaxOutcome("Geschafft!", solved = true, detail = "1-mal reingetreten")), outcomes)
    }

    @Test
    fun theEndStandsStillForAMoment() {
        play(storedMeadow("CCCCCCCC", "cooooooo"))
        compose.mainClock.autoAdvance = false
        tap(2, 1)
        compose.mainClock.advanceTimeBy(800)
        // Stored before the pause: whoever leaves now finds the result later.
        assertEquals(listOf(storedMeadow("BBBBBBBB")), saves)
        assertEquals(emptyList(), outcomes)
        assertEquals(listOf("Alles abgesucht!"), announced())
        assertEquals("Beutel", stateOf(1, 1))
        assertTrue((1..8).all { offers(1, it) == NOTHING && offers(2, it) == NOTHING })
        compose.onNodeWithText("Beutel").performClick()
        compose.mainClock.advanceTimeBy(32)
        compose.onNodeWithText("Nachsehen").assertIsSelected()
        assertEquals(listOf("Alles abgesucht!"), announced(), "the switch does nothing either")
        assertEquals(emptyList(), outcomes)
        compose.mainClock.advanceTimeBy(200)
        assertEquals(1, outcomes.size)
        compose.mainClock.advanceTimeBy(5_000)
        assertEquals(1, outcomes.size)
        assertEquals(1, saves.size)
    }

    @Test
    fun aGameThatWasOverEndsAtOnce() {
        compose.mainClock.autoAdvance = false
        play(storedMeadow("BBBBBBBO"))
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf(RelaxOutcome("Geschafft!", solved = true, detail = "1-mal reingetreten")), outcomes)
        assertEquals(emptyList(), saves)
    }

    // --- Storing -----------------------------------------------------------------------------------------------------

    @Test
    fun theFirstMoveIsTheFirstToBeStored() {
        for (unreadable in listOf(null, "", "2|x", storedMeadow("CCCCCCCO").replace('O', 'x'))) {
            play(unreadable)
            compose.onNodeWithText("Beutel").performClick()
            assertEquals(emptyList(), saves, "$unreadable")
            tap(8, 8)
            assertEquals(listOf("1|" + "c".repeat(63) + "b"), saves)
        }
    }

    @Test
    fun goingOnFindsTheSameMeadow() {
        play(size = MeadowSize.CITY_PARK)
        tap(3, 3)
        choose(16, 8, "Beutel hinlegen")
        val left = everyField { it[SemanticsProperties.StateDescription] }
        assertEquals("Beutel", left.last())
        // The same session on a new screen.
        visit++
        assertEquals(left, everyField { it[SemanticsProperties.StateDescription] })
        assertEquals(2, saves.size)
        // Later: a new session with what was stored.
        play(saves.last(), MeadowSize.CITY_PARK)
        assertEquals(left, everyField { it[SemanticsProperties.StateDescription] })
        compose.onNodeWithText("Nachsehen").assertIsSelected()
        shown("Noch 23 Häufchen")
        assertEquals(emptyList(), saves)
    }

    // --- Fingers and screens -----------------------------------------------------------------------------------------

    @Test
    fun tappingAndHoldingDoOneThingEach() {
        play(storedMeadow("CCCCCCCC", "cccccccc"))
        field(1, 1).performTouchInput { longClick() }
        assertEquals("Beutel", stateOf(1, 1))
        assertEquals(1, saves.size, "letting go is no tap")
        assertEquals(listOf(HapticFeedbackType.Confirm), vibrations)
        field(2, 1).performClick()
        assertEquals("offen, 2 Häufchen rundherum", stateOf(2, 1))
        compose.onNodeWithText("Beutel").performClick()
        field(1, 2).performClick()
        assertEquals("Beutel", stateOf(1, 2))
        // Now the number beside it could be tapped, and holding opens such a number: letting go must not tap it.
        field(2, 2).performTouchInput { longClick() }
        assertEquals("offen, 3 Häufchen rundherum", stateOf(2, 2))
        assertEquals(4, saves.size)
        assertEquals(2, vibrations.size, "taps show by themselves what they did")
    }

    @Test
    fun withoutVibration() {
        settings = GameSettings(reduceMotion = false, haptics = false)
        play(storedMeadow("CCCCCCCC", "cccccccc"))
        field(1, 1).performTouchInput { longClick() }
        field(1, 2).performClick()
        assertEquals(2, saves.size)
        assertEquals(emptyList(), vibrations)
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun scrollingIsNoMoveOnASmallPhone() = scrollingIsNoMove(MeadowSize.DOG_MEADOW)

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun scrollingIsNoMoveInLandscape() = scrollingIsNoMove(MeadowSize.FRONT_GARDEN)

    private fun scrollingIsNoMove(size: MeadowSize) {
        play(size = size)
        field(1, 4).assertIsDisplayed()
        field(size.rows, 4).assertIsNotDisplayed()
        repeat(4) {
            compose.onRoot().performTouchInput {
                val start = Offset(width / 3f, height * 0.6f)
                swipe(start, start.copy(y = height * 0.3f), durationMillis = 300)
            }
            compose.waitForIdle()
        }
        field(1, 4).assertIsNotDisplayed()
        field(size.rows, 4).assertIsDisplayed()
        assertEquals(emptyList(), saves)
        field(size.rows, 4).performTouchInput { longClick() }
        assertEquals("Beutel", stateOf(size.rows, 4))
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun turningTheScreenKeepsEverything() {
        window = Modifier.size(360.dp, 640.dp)
        play()
        compose.onNodeWithText("Beutel").performClick()
        tap(5, 5)
        window = Modifier.size(640.dp, 360.dp)
        compose.waitForIdle()
        assertTrue(field(1, 1).getUnclippedBoundsInRoot().right < compose.onNodeWithText("Nachsehen").getUnclippedBoundsInRoot().left)
        assertEquals("Beutel", stateOf(5, 5))
        compose.onNodeWithText("Beutel").assertIsSelected()
        shown("Noch 7 Häufchen")
        // Upright the whole meadow was to be seen, so there was nothing to scroll.
        field(8, 4).assertIsNotDisplayed()
        field(4, 4).performTouchInput { swipe(center, center - Offset(0f, height * 6f), durationMillis = 300) }
        field(8, 4).assertIsDisplayed()
        assertEquals(1, saves.size)
    }

    // --- Motion ------------------------------------------------------------------------------------------------------

    @Test
    fun withReducedMotionTheFieldIsOpenAtOnce() {
        settings = GameSettings(reduceMotion = true, haptics = false)
        val looks = looksWhileOpening()
        assertEquals(setOf(look(5, 5)), looks.toSet())
        // Motion is wanted again: no grass comes back to be faded.
        settings = GameSettings(reduceMotion = false, haptics = false)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(look(5, 5), look(4, 7))
    }

    @Test
    fun otherwiseTheGrassFadesAway() {
        val looks = looksWhileOpening()
        assertTrue(looks.toSet().size > 2, "$looks")
        assertEquals(look(5, 5), looks.last())
    }

    private fun look(row: Int, column: Int): Color = field(row, column).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }

    /** How a field without a number looks from the first frame after the tap until it surely is as open as that in the middle. */
    private fun looksWhileOpening(): List<Color> {
        play(storedMeadow("oooooooo", "oooooooo", "oooooooo", "ooooooco", "oooooooo", "oooooooo", "cooooooo", "CCCCCCCC"))
        compose.mainClock.autoAdvance = false
        tap(4, 7)
        compose.mainClock.advanceTimeByFrame()
        assertEquals("offen, nichts rundherum", stateOf(4, 7))
        // A quick player: the next move comes before the grass is gone.
        choose(8, 1, "Beutel hinlegen")
        return List(12) { look(4, 7).also { compose.mainClock.advanceTimeBy(32) } }
    }

    private companion object {
        /** With it the front garden opened in the middle can be searched without guessing. */
        const val SEED = 2L
        val NOTHING = listOf<String?>(null, null)
    }
}
