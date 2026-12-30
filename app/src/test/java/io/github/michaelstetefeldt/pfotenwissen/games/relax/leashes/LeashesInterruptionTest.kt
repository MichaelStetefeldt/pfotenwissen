package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** "Leinensalat" when something comes between: the game is left, the phone turned, a second finger touches the screen. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class LeashesInterruptionTest {

    @get:Rule
    val compose = createComposeRule()

    private val saves = mutableListOf<String>()
    private val ends = mutableListOf<RelaxOutcome>()

    /** Null while the game is not on the screen. */
    private var session: RelaxSession? by mutableStateOf(null)
    private var size by mutableStateOf(DpSize(400.dp, 800.dp))

    private fun start(state: LeashesState) {
        open(state.encode())
        compose.setContent {
            PfotenwissenTheme {
                Box(Modifier.requiredSize(size)) {
                    session?.let { key(it) { LeashesGame.Play(it, GameSettings(reduceMotion = false, haptics = false)) } }
                }
            }
        }
    }

    /** All games here are the one with six dogs and seed 1. */
    private fun open(saved: String) {
        session = RelaxSession(1, LeashesGame.variants.first(), saved, onSave = { saves += it }, onFinish = { ends += it })
    }

    private fun leave() {
        compose.runOnIdle { session = null }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(5_000)
    }

    private fun comeBack(saved: String) {
        compose.runOnIdle { open(saved) }
        compose.waitForIdle()
    }

    private fun touch(way: List<Offset>, letGo: Boolean) {
        compose.onRoot().performTouchInput {
            down(way.first())
            way.drop(1).forEach { moveTo(it) }
            if (letGo) up()
        }
        compose.waitForIdle()
    }

    @Test
    fun leavingWhileADogIsHeldChangesNothing() {
        val (state, last) = nearlySolved(6, seed = 1)
        start(state)
        touch(listOf(compose.dog(last + 1).center, Offset(500f, 900f), compose.onScreen(state.puzzle.solution[last], state)), letGo = false)
        assertEquals("Alle Leinen sind frei!", compose.status)
        leave()
        assertEquals(emptyList(), saves)
        assertEquals(emptyList(), ends)
    }

    /** The last move is stored at once. So its result comes next time, a single time and with the same number of moves. */
    @Test
    fun leavingBeforeTheResultLosesNothingAndCountsOnce() {
        val (state, last) = nearlySolved(6, seed = 1)
        start(state)
        val (from, home) = compose.dog(last + 1).center to compose.onScreen(state.puzzle.solution[last], state)
        // Once while the dog is still running, once during the pause at the end.
        for (wait in listOf(100L, 800L)) {
            comeBack(state.encode())
            touch(listOf(from), letGo = true)
            compose.mainClock.autoAdvance = false
            touch(listOf(home), letGo = true)
            compose.mainClock.advanceTimeBy(wait)
            leave()
            assertEquals(emptyList(), ends, "left after $wait ms")
            assertTrue(assertNotNull(LeashesState.decode(saves.single(), state.puzzle)).solved)

            comeBack(saves.single())
            compose.mainClock.advanceTimeByFrame()
            assertEquals(listOf(RelaxOutcome("Alle Leinen sind frei!", solved = true, detail = "Mit ${state.moves + 1} Zügen")), ends)
            compose.mainClock.advanceTimeBy(5_000)
            assertEquals(1, ends.size)
            assertEquals(1, saves.size)
            compose.mainClock.autoAdvance = true
            saves.clear()
            ends.clear()
        }
    }

    /** Turning the phone builds the meadow anew. On a divided screen it stays and only gets another size. */
    @Test
    fun anotherSizeWhileADogIsHeldPutsItBack() {
        val start = newGame(6, 1)
        start(start)
        val upright = size
        for (next in listOf(DpSize(800.dp, 400.dp), DpSize(400.dp, 600.dp))) {
            compose.runOnIdle { size = upright }
            comeBack(start.encode())
            touch(listOf(compose.dog(4).center, Offset(500f, 900f), Offset(700f, 700f)), letGo = false)
            compose.runOnIdle { size = next }
            compose.waitForIdle()
            compose.onRoot().performTouchInput { moveTo(Offset(500f, 500f)); up() }
            compose.waitForIdle()
            assertEquals(emptyList(), saves)
            assertEquals("Noch ${start.crossings} Kreuzungen", compose.status)
            // In the circle dog 4 sits opposite dog 1.
            val (top, right, below) = (1..3).map { compose.dog(it).center }
            assertTrue((compose.dog(4).center - Offset(top.x, below.y + right.y - top.y)).getDistance() < 3f)

            touch(listOf(compose.dog(4).center, Offset(top.x, (right.y + below.y) / 2)), letGo = true)
            val (x, y) = assertNotNull(LeashesState.decode(saves.single(), start.puzzle)).spots[3]
            assertTrue(x in 4_950..5_050 && y in 4_950..5_050, "the next gesture goes by the new size: $x, $y")
            saves.clear()
        }
    }

    @Test
    fun aSecondFingerNeitherPressesButtonsNorTakesAnotherDog() {
        val start = newGame(6, 1).move(0, Spot(5_000, 3_000), TINY)
        start(start)
        val goal = compose.dog(4).center + Offset(200f, -300f)
        touch(listOf(compose.dog(4).center, goal), letGo = false)
        for (at in listOf("Zug zurück", "Tipp").map { compose.onNodeWithText(it).center } + compose.dog(2).center) {
            compose.onRoot().performTouchInput { down(1, at); up(1) }
            compose.waitForIdle()
        }
        assertEquals(emptyList(), saves)
        val other = compose.dog(2).center
        compose.onRoot().performTouchInput { down(1, other); moveBy(1, Offset(100f, 100f)); up(0) }
        compose.onRoot().performTouchInput { moveBy(1, Offset(100f, 100f)); up(1) }
        compose.waitForIdle()
        val end = assertNotNull(LeashesState.decode(saves.single(), start.puzzle))
        assertEquals(listOf(0, 3), end.past.map { it.dog })
    }
}
