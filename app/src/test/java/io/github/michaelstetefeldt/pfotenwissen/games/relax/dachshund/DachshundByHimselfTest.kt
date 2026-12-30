package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.DOWN
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.LEFT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.RIGHT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.UP
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "Langer Dackel" where he walks by himself: his pace, breaks, and what is stored when. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class DachshundByHimselfTest : DachshundOnScreen() {

    @Test
    fun heWalksByHimselfFromTheFirstDirectionOn() {
        play("gemuetlich", haptics = true)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Pause").assertIsNotEnabled()
        time(2_000)
        assertEquals("Dackel, 3 Felder lang. Leckerli: 3 nach rechts, 2 nach oben. Belegt: links. Er wartet auf eine Richtung.", description())
        act(UP)
        time(100)
        assertEquals("Er läuft.", news())
        assertTrue("Leckerli: 3 nach rechts, 1 nach oben." in description(), "he sets out at once: ${description()}")
        time(380)
        assertTrue("Leckerli: 3 nach rechts. " in description(), description())
        compose.onNodeWithText("Pause").assertIsEnabled()
        assertEquals(emptyList(), stored, "not for every step")
        act(RIGHT)
        time(3 * 380)
        assertEquals("Gefressen! 4 Felder lang.", news())
        assertEquals(1, stored.size)
        assertEquals(1, vibrations.size)
    }

    @Test
    fun heKeepsHisPace() {
        play("gemuetlich", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        act(UP)
        time(4_000)
        tap("Pause")
        time(500)
        val fields = (0..30).first { garden("1|55|LL|00").walk("U".repeat(it)).encode() == stored.last() }
        assertTrue(fields in 10..11, "$fields fields in four seconds")
    }

    @Test
    fun twoQuickTurnsAreNotLost() {
        play("gemuetlich", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        act(RIGHT)
        time(100)
        act("UL")
        assertEquals("Er läuft.", news(), "behind him it is occupied now, but no longer when he gets there")
        time(3 * 380)
        tap("Pause")
        time(500)
        assertEquals(garden("1|55|LL|00").walk("RULL").encode(), stored.last())
    }

    @Test
    fun whereHeLiesHimselfHeWaits() {
        play("gemuetlich", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        act(RIGHT)
        time(100)
        act(LEFT)
        time(1_000)
        assertEquals("Nach links ist belegt.", news())
        compose.onNodeWithText("Pause").assertIsNotEnabled()
        val waiting = garden("1|55|LL|00").walk("R").encode()
        assertEquals(listOf(waiting), stored)
        act(DOWN)
        time(100)
        assertEquals("Er läuft.", news())
        compose.onNodeWithText("Pause").assertIsEnabled()
    }

    @Test
    fun aGameThatWasLeftBeginsWithABreak() {
        play("gemuetlich", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        time(2_000)
        assertEquals("Dackel, 3 Felder lang. Leckerli: 5 nach rechts, 5 nach unten. Belegt: links. Pause.", description())
        val button = compose.onNodeWithText("Weiter").fetchSemanticsNode().id
        tap("Weiter")
        time(500)
        compose.onNodeWithText("Pause").assertIsEnabled()
        assertEquals(button, compose.onNodeWithText("Pause").fetchSemanticsNode().id, "TalkBack must not lose the button just pressed")
        tap("Pause")
        time(500)
        assertEquals("Pause.", news())
        compose.onNodeWithText("Weiter").assertIsEnabled()
        val resting = stored.last()
        assertEquals(garden("1|55|LL|00").walk("RR").encode(), resting, "he goes on where he looks")
        time(3_000)
        assertEquals(resting, stored.last())
        // A direction ends the break as well.
        act(UP)
        time(100)
        compose.onNodeWithText("Pause").assertIsEnabled()
    }

    @Test
    fun leavingTheAppIsABreak() {
        play("gemuetlich", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        act(RIGHT)
        time(900)
        appIs(Lifecycle.State.CREATED)
        assertEquals(garden("1|55|LL|00").walk("RRR").encode(), stored.last())
        time(3_000)
        appIs(Lifecycle.State.RESUMED)
        time(3_000)
        assertEquals(1, stored.size)
        compose.onNodeWithText("Weiter").assertIsEnabled()
    }

    /** The screen is locked with the thumb on an arrow, say: a held arrow goes on for a moment, but he must not. */
    @Test
    fun aFingerStillOnAnArrowDoesNotEndThisBreak() {
        play("gemuetlich", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        val arrow = compose.onNodeWithContentDescription("Nach rechts")
        arrow.performTouchInput { down(center) }
        time(900)
        appIs(Lifecycle.State.STARTED)
        val left = stored.last()
        time(1_000)
        assertEquals("Pause.", news())
        arrow.performTouchInput { cancel() }
        appIs(Lifecycle.State.RESUMED)
        time(1_000)
        compose.onNodeWithText("Weiter").assertIsEnabled()
        assertEquals(left, stored.last())
        act(RIGHT)
        time(100)
        assertEquals("Er läuft.", news(), "back again a direction counts")
    }

    @Test
    fun closingTheGameStoresTheNewestStep() {
        play("gemuetlich", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        act(RIGHT)
        time(900)
        show(null)
        assertEquals(listOf(garden("1|55|LL|00").walk("RRR").encode()), stored)
    }

    @Test
    fun aNewGameThatNeverBeganIsNotStored() {
        play("gemuetlich")
        appIs(Lifecycle.State.CREATED)
        show(null)
        assertEquals(emptyList(), stored)
    }

    @Test
    fun heCurlsUpByHimself() {
        play("gemuetlich", "1|54|LDDRRUUU|00")
        compose.mainClock.autoAdvance = false
        act(DOWN)
        time(300)
        assertEquals(1, stored.size)
        assertEquals(emptyList(), outcomes)
        compose.onNodeWithText("Pause").assertIsNotEnabled()
        time(1_100)
        assertEquals("Er hat sich eingerollt und macht ein Nickerchen.", outcomes.single().detail)
    }

    @Test
    fun turningThePhoneChangesNothing() {
        play("gemuetlich", "1|55|LLLDDDD|80")
        compose.mainClock.autoAdvance = false
        act(UP)
        time(100)
        val before = description()
        size = DpSize(400.dp, 300.dp)
        time(32)
        val status = compose.onNodeWithText("Länge: 8 Felder").fetchSemanticsNode().boundsInRoot
        assertTrue(status.left > compose.onNode(gardenNode).fetchSemanticsNode().boundsInRoot.right, "beside the garden now")
        assertEquals(before, description())
        compose.onNodeWithText("Pause").assertIsEnabled()
        time(380)
        assertFalse(before == description(), "he is still walking")
    }
}
