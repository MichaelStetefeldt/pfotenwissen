package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toComposeRect
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** "Leinensalat" the way it is played: with a finger, by tapping, and only with the actions TalkBack offers. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class LeashesGameTest {

    @get:Rule
    val compose = createComposeRule()

    private val saves = mutableListOf<String>()
    private val ends = mutableListOf<RelaxOutcome>()

    private fun start(
        state: LeashesState,
        seed: Long,
        saved: String? = state.encode(),
        calm: Boolean = false,
        size: () -> DpSize? = { null },
    ) {
        val variant = LeashesGame.variants.first { it.id == state.puzzle.dogs.toString() }
        val session = RelaxSession(seed, variant, saved, onSave = { saves += it }, onFinish = { ends += it })
        val settings = GameSettings(reduceMotion = calm, haptics = false)
        compose.setContent {
            PfotenwissenTheme {
                Box(size()?.let { Modifier.requiredSize(it) } ?: Modifier) { LeashesGame.Play(session, settings) }
            }
        }
    }

    private fun newest(before: LeashesState): LeashesState = assertNotNull(LeashesState.decode(saves.last(), before.puzzle))

    // What is on the screen

    private fun dog(number: Int) = compose.dog(number)
    private val ring get() = compose.onNode(described("Neuer Platz für Hund"))
    private fun hasRing() = compose.onAllNodes(described("Neuer Platz für Hund")).fetchSemanticsNodes().isNotEmpty()

    private val SemanticsNodeInteraction.words get() = fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
    private val SemanticsNodeInteraction.place get() = fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private val status get() = compose.status

    private fun crossingWords(state: LeashesState) = if (state.crossings == 1) "Noch 1 Kreuzung" else "Noch ${state.crossings} Kreuzungen"

    private fun onScreen(spot: Spot, state: LeashesState) = compose.onScreen(spot, state)

    private fun dp(value: Float) = value * compose.density.density

    private fun assertNear(expected: Offset, actual: Offset) = assertTrue((expected - actual).getDistance() < dp(1f), "$actual instead of $expected")

    // What one can do

    private fun SemanticsNodeInteraction.act(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == label }
        compose.runOnIdle { assertTrue(action.action()) }
        compose.waitForIdle()
    }

    private fun tap(at: Offset) {
        compose.onRoot().performTouchInput { down(at); up() }
        compose.waitForIdle()
    }

    private fun drag(from: Offset, to: Offset, letGo: Boolean = true) {
        compose.onRoot().performTouchInput {
            down(from)
            moveTo((from + to) / 2f)
            moveTo(to)
            if (letGo) up()
        }
        compose.waitForIdle()
    }

    /** The searches run beside the main thread, so the test clock knows nothing of them. */
    private fun waitForAnswer(ask: () -> Unit) {
        val before = status
        ask()
        compose.waitUntil(5_000) { status != before }
        compose.waitForIdle()
    }

    private fun askForHint() {
        waitForAnswer { compose.onNodeWithText("Tipp").performClick() }
        assertTrue(hasRing())
    }

    private fun improve(number: Int) = waitForAnswer { dog(number).act("An eine bessere Stelle setzen") }

    // TalkBack

    @Test
    fun aPuzzleIsSolvedWithTheActionsForTalkBackAlone() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null)
        dog(1).act("Nach unten schieben")
        dog(4).act("Nach links schieben")
        var turns = 0
        while (status != "Alle Leinen sind frei!") {
            assertTrue(++turns <= 20, "still $status")
            val tangled = (1..6).first { "gekreuzt" in dog(it).words && turns % 6 <= it }
            improve(tangled)
        }
        val end = newest(start)
        assertTrue(end.solved)
        assertEquals(saves.size, end.moves)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(RelaxOutcome("Alle Leinen sind frei!", solved = true, detail = "Mit ${end.moves} Zügen")), ends)
    }

    @Test
    fun everyDogSaysWhoItIsAndWhereItSits() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null)
        // Checked by hand on the picture of this puzzle.
        assertEquals("Hund 3, weiß mit Locken, gekreuzte Leinen zu Hund 5 und 6, freie zu Hund 2", dog(3).words)
        assertEquals("Reihe 7, Spalte 8", dog(3).place)
        assertEquals("Noch ${start.crossings} Kreuzungen", status)
    }

    /** Where a swipe with TalkBack leads, one after the other, as Compose tells Android. */
    private fun readingOrder(): List<String> {
        val root = compose.onRoot().fetchSemanticsNode()
        fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
        val words = all(root).associate { node ->
            node.id to node.config.run { getOrNull(SemanticsProperties.ContentDescription) ?: getOrNull(SemanticsProperties.Text) }?.first().toString()
        }
        val provider = (root.root as ViewRootForTest).view.accessibilityNodeProvider
        val next = words.keys.associateWith { id ->
            val extras = provider.createAccessibilityNodeInfo(id)?.extras
            extras?.getInt("android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL", -1).takeIf { it != -1 }
        }
        val first = next.keys.single { next[it] != null && it !in next.values }
        return generateSequence(first) { next[it] }.map { words.getValue(it) }.toList()
    }

    @Test
    fun theDogsAreReadInTheOrderOfTheirNumbersAndTheNewPlaceRightAfterItsDog() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        start(newGame(6, 1), seed = 1, saved = null)
        askForHint()
        val hinted = (1..6).single { "Neuer Platz für Hund $it, " in ring.words }
        val expected = buildList {
            addAll(listOf(status, "Züge: 0", "Wiese "))
            for (number in 1..6) {
                add("Hund $number, ")
                if (number == hinted) add("Neuer Platz für Hund $number, ")
            }
            addAll(listOf("Tipp", "Zug zurück"))
        }
        val order = readingOrder()
        assertEquals(expected.size, order.size, "$order")
        for ((beginning, words) in expected zip order) assertTrue(words.startsWith(beginning), "$beginning in $order")
    }

    @Test
    fun aShiftLeadsToTheNextRowUntilTheMeadowEnds() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null)
        assertEquals("Reihe 2, Spalte 5", dog(1).place)
        dog(1).act("Nach unten schieben")
        assertEquals("Reihe 3, Spalte 5", dog(1).place)
        dog(1).act("Nach rechts schieben")
        assertEquals("Reihe 3, Spalte 6", dog(1).place)
        dog(1).act("Nach links schieben")
        dog(1).act("Nach oben schieben")
        assertEquals("Reihe 2, Spalte 5", dog(1).place)
        dog(1).act("Nach oben schieben")
        assertEquals("Reihe 1, Spalte 5", dog(1).place)
        assertEquals(5, saves.size)
        dog(1).act("Nach oben schieben")
        assertEquals("Reihe 1, Spalte 5", dog(1).place)
        assertTrue(status.endsWith("Hier ist die Wiese zu Ende."), status)
        assertEquals(5, saves.size, "no move")
    }

    // With a finger

    @Test
    fun aDogCanBeDraggedAndTheCrossingsAreCountedOnTheWay() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null)
        val goal = onScreen(Spot(9_500, 500), start)
        drag(dog(4).center, goal, letGo = false)
        val onTheWay = status
        assertEquals(emptyList(), saves, "nothing has happened yet")
        assertEquals("Reihe 8, Spalte 5", dog(4).place)

        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertNear(goal, dog(4).center)
        val state = newest(start)
        assertEquals(1, saves.size)
        assertEquals(1, state.moves)
        assertNotEquals(start.crossings, state.crossings)
        assertEquals(crossingWords(state), onTheWay)
        assertEquals(onTheWay, status)
        compose.onNodeWithText("Züge: 1").assertIsDisplayed()
    }

    @Test
    fun aBrokenOffGestureChangesNothing() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null)
        val before = dog(4).center
        drag(before, onScreen(Spot(9_500, 500), start), letGo = false)
        compose.onRoot().performTouchInput { cancel() }
        compose.waitForIdle()
        assertNear(before, dog(4).center)
        assertEquals(emptyList(), saves)
        assertEquals(crossingWords(start), status)
    }

    @Test
    fun thePuzzleIsSolvedByLettingGo() {
        val (state, last) = nearlySolved(6, seed = 1)
        start(state, seed = 1)
        drag(dog(last + 1).center, onScreen(state.puzzle.solution[last], state), letGo = false)
        assertEquals("Alle Leinen sind frei!", status)
        compose.mainClock.advanceTimeBy(5_000)
        assertEquals(emptyList(), saves)
        assertEquals(emptyList(), ends)

        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertTrue(newest(state).solved, "stored before the result is shown")
        assertEquals(emptyList(), ends, "first one may look at it")
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(RelaxOutcome("Alle Leinen sind frei!", solved = true, detail = "Mit ${state.moves + 1} Zügen")), ends)
    }

    @Test
    fun aDogCanBeChosenAndSentAwayByTapping() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null)
        val free = onScreen(Spot(5_000, 5_000), start)
        tap(free)
        assertEquals(emptyList(), saves, "nobody is chosen")

        tap(dog(2).center)
        dog(2).assertIsSelected()
        // TalkBack reads the state in words and leaves out what else is known about the selection.
        assertEquals("ausgewählt, Reihe 3, Spalte 8", dog(2).place)
        tap(dog(5).center)
        dog(2).assertIsNotSelected()
        assertEquals("Reihe 3, Spalte 8", dog(2).place)
        dog(5).assertIsSelected()
        tap(dog(5).center)
        dog(5).assertIsNotSelected()

        // A finger is not that exact.
        tap(dog(2).center + Offset(dp(18f), dp(-18f)))
        dog(2).assertIsSelected()
        assertEquals(emptyList(), saves)
        tap(free)
        assertNear(free, dog(2).center)
        dog(2).assertIsNotSelected()
        assertEquals(1, newest(start).moves)
    }

    @Test
    fun aDogDroppedOnAnotherOneSitsBesideItAndBothCanBeTaken() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null)
        val other = dog(5).center
        drag(dog(2).center, other)
        assertNear(other, dog(5).center)
        val distance = (dog(2).center - other).getDistance()
        assertTrue(distance in dp(23f)..dp(30f), "$distance px")
        tap(dog(2).center)
        dog(2).assertIsSelected()
        tap(dog(5).center)
        dog(5).assertIsSelected()
    }

    /** Near the edge of the screen Android takes a finger for "back", unless it is told not to. The rest of the edge stays free. */
    @Test
    fun aDogAtTheEdgeCanBeDraggedAwayWithoutLeavingTheGame() {
        val start = newGame(6, 1).move(0, Spot(0, 3_000), TINY)
        start(start, seed = 1)
        val kept = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view.systemGestureExclusionRects.map { it.toComposeRect() }
        assertEquals((1..6).map { dog(it).fetchSemanticsNode().boundsInRoot }.toSet(), kept.toSet())
    }

    // Buttons

    @Test
    fun aMoveCanBeTakenBack() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null)
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        val before = dog(1).center
        drag(before, onScreen(Spot(5_000, 5_000), start))
        compose.onNodeWithText("Züge: 1").assertIsDisplayed()
        compose.onNodeWithText("Zug zurück").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertNear(before, dog(1).center)
        compose.onNodeWithText("Züge: 0").assertIsDisplayed()
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        assertEquals(start, newest(start))
    }

    @Test
    fun theHintShowsAMoveAndLeavesItToThePlayer() {
        val start = newGame(10, 2)
        start(start, seed = 2, saved = null)
        askForHint()
        assertEquals(emptyList(), saves, "nothing moves by itself")
        val number = (1..10).single { "Neuer Platz für Hund $it, " in ring.words }
        dog(number).assertIsSelected()
        val place = ring.words.substringAfter(", ")
        assertEquals("${crossingWords(start)}. Tipp: Hund $number sitzt besser in $place.", status)

        ring.performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        val helped = newest(start)
        assertTrue(helped.crossings < start.crossings)
        assertEquals(place, dog(number).place)
        assertTrue(!hasRing())

        // A tap somewhere into the ring leads to the very same spot: only there it is as good as promised.
        compose.onNodeWithText("Zug zurück").performClick()
        askForHint()
        tap(ring.center + Offset(dp(9f), dp(-12f)))
        assertEquals(helped.spots, newest(start).spots)

        // So does dropping the dog there.
        compose.onNodeWithText("Zug zurück").performClick()
        askForHint()
        drag(dog(number).center, ring.center + Offset(dp(-10f), dp(8f)))
        assertEquals(helped.spots, newest(start).spots)
    }

    @Test
    fun whereNoSingleMoveHelpsTheHintSaysWhatDoes() {
        val (state, seed) = stuckGame(10)
        start(state, seed)
        waitForAnswer { compose.onNodeWithText("Tipp").performClick() }
        assertEquals("${crossingWords(state)}. Gerade hilft kein einzelner Zug. Setz Hunde mit gekreuzten Leinen ganz woandershin.", status)
        assertTrue(!hasRing())
        val tangled = (1..10).first { "gekreuzt" in dog(it).words }
        improve(tangled)
        assertEquals("${crossingWords(state)}. Für diesen Hund gibt es gerade keine bessere Stelle.", status)
        assertEquals(emptyList(), saves)
    }

    // Going on, and the end

    @Test
    fun aStoredGameGoesOn() {
        val (state) = nearlySolved(10, seed = 3)
        start(state, seed = 3)
        for (dog in 0 until 10) assertEquals(LeashesPlay.place(state.spots[dog]), dog(dog + 1).place)
        compose.onNodeWithText("Züge: ${state.moves}").assertIsDisplayed()
        assertEquals(emptyList(), saves)
        compose.onNodeWithText("Zug zurück").performClick()
        compose.waitForIdle()
        assertEquals(state.undo(), newest(state))
    }

    @Test
    fun anUnreadableStateMeansANewGameThatIsNotStoredYet() {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = newGame(6, 2).encode())
        for (dog in 0 until 6) assertEquals(LeashesPlay.place(start.spots[dog]), dog(dog + 1).place)
        compose.onNodeWithText("Züge: 0").assertIsDisplayed()
        assertEquals(emptyList(), saves)
    }

    @Test
    fun aGameLeftAfterItsLastMoveShowsItsResultAtOnce() {
        val state = nearlySolved(6, seed = 1).let { (state, last) -> state.move(last, state.puzzle.solution[last], TINY) }
        compose.mainClock.autoAdvance = false
        start(state, seed = 1)
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf(RelaxOutcome("Alle Leinen sind frei!", solved = true, detail = "Mit ${state.moves} Zügen")), ends)
        compose.mainClock.advanceTimeBy(5_000)
        assertEquals(1, ends.size)
    }

    @Test
    fun oneMoveIsOneMoveAndAfterItNothingCanBeChangedAnyMore() {
        // Everything but one dog is solved, as if that had been the start.
        val (nearly, last) = nearlySolved(6, seed = 1)
        val state = LeashesState(nearly.puzzle, nearly.spots)
        val play = LeashesPlay(state) { saves += it.encode() }
        val session = RelaxSession(1, LeashesGame.variants.first(), onFinish = { ends += it })
        compose.setContent { PfotenwissenTheme { LeashesScreen(session, GameSettings(reduceMotion = true, haptics = false), play) } }
        drag(dog(last + 1).center, onScreen(state.puzzle.solution[last], state))
        assertEquals("Alle Leinen sind frei!", status)
        assertEquals(1, saves.size)

        compose.onNodeWithText("Tipp").assertIsNotEnabled()
        compose.onNodeWithText("Zug zurück").assertIsNotEnabled()
        assertEquals(null, dog(1).fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions))
        val before = dog(1).center
        drag(before, onScreen(Spot(5_000, 5_000), play.state), letGo = false)
        assertNear(before, dog(1).center)
        assertEquals("Alle Leinen sind frei!", status)
        compose.onRoot().performTouchInput { up() }
        tap(dog(2).center)
        dog(2).assertIsNotSelected()
        assertEquals(1, saves.size)

        assertEquals(emptyList(), ends)
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf(RelaxOutcome("Alle Leinen sind frei!", solved = true, detail = "Mit 1 Zug")), ends)
    }

    // Motion, and turning the phone

    private fun shortlyAfterAMove(calm: Boolean): Pair<Offset, Offset> {
        val start = newGame(6, 1)
        start(start, seed = 1, saved = null, calm = calm)
        val goal = onScreen(Spot(5_000, 5_000), start)
        tap(dog(1).center)
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(goal); up() }
        compose.mainClock.advanceTimeBy(100)
        return goal to dog(1).center
    }

    @Test
    fun aDogGlidesToItsNewPlace() {
        val (goal, soon) = shortlyAfterAMove(calm = false)
        assertTrue((goal - soon).getDistance() > dp(20f), "already there")
        compose.mainClock.advanceTimeBy(400)
        assertNear(goal, dog(1).center)
    }

    @Test
    fun withReducedMotionItIsThereAtOnce() {
        val (goal, soon) = shortlyAfterAMove(calm = true)
        assertNear(goal, soon)
    }

    @Test
    fun turningThePhoneKeepsEverything() {
        var size by mutableStateOf(DpSize(400.dp, 800.dp))
        val start = newGame(10, 2)
        start(start, seed = 2, saved = null, size = { size })
        tap(dog(7).center)
        dog(7).act("Nach unten schieben")
        askForHint()
        val (hint, places) = ring.words to (1..10).map { dog(it).place }

        size = DpSize(800.dp, 400.dp)
        compose.waitForIdle()
        assertEquals(hint, ring.words)
        assertEquals(places, (1..10).map { dog(it).place })
        compose.onNodeWithText("Züge: 1").assertExists()
    }
}
