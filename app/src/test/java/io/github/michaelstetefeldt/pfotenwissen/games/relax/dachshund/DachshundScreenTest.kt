package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.DOWN
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.LEFT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.RIGHT
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction.UP
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** "Langer Dackel" step by step: playing it by ear, storing, going on and the end. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class DachshundScreenTest : DachshundOnScreen() {

    @Test
    fun itCanBePlayedToTheEndByEar() {
        play("schritt")
        assertEquals("Dackel, 3 Felder lang. Leckerli: 3 nach rechts, 2 nach oben. Belegt: links.", description())
        var eaten = 0
        var steps = 0
        while (news() != "Er hat sich eingerollt." && steps < 100) {
            act(wayByEar(description()))
            steps++
            if (news().startsWith("Gefressen!")) eaten++
        }
        assertEquals(8, eaten)
        assertEquals(steps, stored.size, "every step is stored")
        time(1_000)
        assertEquals(
            listOf(RelaxOutcome("Dein Dackel ist 11 Felder lang!", solved = false, detail = "Er hat sich eingerollt und macht ein Nickerchen.", value = 11)),
            outcomes,
        )
        assertEquals(Garden.End.CURLED_UP, Garden.decode(stored.last(), 7)?.end)
    }

    @Test
    fun everyStepSaysWhatIsNew() {
        play("schritt", "1|55|LLURRRRR|75")
        assertEquals("Wähl eine Richtung.", news(), "nothing has happened yet")
        act(RIGHT)
        assertEquals("Leckerli: 1 nach rechts. Belegt: oben.", news())
        act(LEFT)
        assertEquals("Nach links ist belegt.", news())
        act(LEFT)
        assertEquals("Nach links ist immer noch belegt.", news(), "TalkBack says nothing if the words stay the same")
        act(RIGHT)
        assertTrue(news().startsWith("Gefressen! 10 Felder lang. Leckerli: "), news())
        assertEquals(Garden.decode("1|55|LLURRRRR|75", 7)?.walk("RR")?.encode(), stored.last(), "the next treat is the one of this game")
    }

    /** "Neues Spiel" by mistake: the game that was left stays stored until the first step. */
    @Test
    fun onlyAStepIsStored() {
        play("schritt")
        act(LEFT)
        assertEquals(emptyList(), stored)
        compose.onNodeWithText("Feierabend").assertIsNotEnabled()
        act("RU")
        assertEquals(listOf(Garden.start(7).walk("R").encode(), Garden.start(7).walk("RU").encode()), stored)
        act(DOWN)
        assertEquals(2, stored.size, "occupied")
        compose.onNodeWithText("Feierabend").assertIsEnabled()
    }

    @Test
    fun aGameThatWasLeftGoesOn() {
        play("schritt", "1|55|LLLDDDD|80")
        compose.onNodeWithText("Länge: 8 Felder").assertIsDisplayed()
        compose.onNodeWithText("Leckerlis: 5").assertIsDisplayed()
        assertEquals("Dackel, 8 Felder lang. Leckerli: 3 nach rechts, 5 nach unten. Belegt: links.", description())
        compose.onNodeWithText("Feierabend").assertIsEnabled()
        assertEquals(emptyList(), stored)
    }

    @Test
    fun feierabendShowsTheResultAtOnce() {
        play("schritt", "1|55|LLLDDDD|80")
        compose.mainClock.autoAdvance = false
        // Twice: a thumb can be quick.
        repeat(2) { tap("Feierabend") }
        time(50)
        assertEquals(listOf(RelaxOutcome("Dein Dackel ist 8 Felder lang!", solved = false, detail = "Zeit für ein Nickerchen.", value = 8)), outcomes)
    }

    @Test
    fun theLastPictureStaysForAMoment() {
        play("schritt", "1|54|LDDRRUUU|00")
        compose.mainClock.autoAdvance = false
        act(DOWN)
        time(850)
        assertEquals("Er hat sich eingerollt.", news())
        compose.onNodeWithText("Feierabend").assertIsNotEnabled()
        act("UDLR")
        assertEquals(1, stored.size, "no more input")
        assertEquals("Er hat sich eingerollt.", news(), "and no answer to it")
        assertEquals(emptyList(), outcomes)
        time(400)
        assertEquals("Dein Dackel ist 9 Felder lang!", outcomes.single().headline)
        time(5_000)
        assertEquals(1, outcomes.size)
    }

    /** Left while the last picture still stands: the result comes when the game goes on, and only once. */
    @Test
    fun leavingBeforeTheResultDoesNotLoseIt() {
        play("schritt", "1|54|LDDRRUUU|00")
        compose.mainClock.autoAdvance = false
        act(DOWN)
        time(600)
        show(null)
        time(2_000)
        assertEquals(emptyList(), outcomes)
        show(game("schritt", stored.last()))
        time(2_000)
        assertEquals(9, outcomes.single().value)
    }

    /** A tap may come at any moment, also in the very frame in which he arrives. */
    @Test
    fun atWhateverMomentTheLastStepComesTheResultFollows() {
        play("schritt")
        compose.mainClock.autoAdvance = false
        for (frames in 0L..20L) {
            show(game("schritt", "1|44|DDRRUUUU|00"))
            act(RIGHT)
            time(frames * 16)
            act(DOWN)
            time(1_400)
            assertEquals(frames.toInt() + 1, outcomes.size, "last step $frames frames after the one before")
        }
        assertEquals(setOf(9), outcomes.map { it.value }.toSet())
    }

    @Test
    fun aFullGardenIsSolved() {
        // All fields but one: the last treat lies in front of him.
        val way = roundTrip().iterator()
        var garden = Garden.start(7)
        var next = way.next()
        while (garden.length < 99 || !garden.isLastStep(next)) {
            garden = garden.step(next)
            next = way.next()
        }
        play("schritt", garden.encode())
        act(next)
        // The tip of his tail lies right in front of him: only the end keeps him from going on.
        assertTrue(Direction.entries.any(assertNotNull(Garden.decode(stored.last(), 7))::isFree))
        act("URDL")
        assertEquals(1, stored.size, "no more input")
        assertEquals("Gefressen! 100 Felder lang. Der ganze Garten ist voll Dackel.", news())
        time(1_000)
        assertEquals(listOf(RelaxOutcome("Dein Dackel ist 100 Felder lang!", solved = true, detail = "Der ganze Garten ist voll Dackel.", value = 100)), outcomes)
    }

    private fun Garden.isLastStep(way: Direction) = length == 99 && head.next(way) == treat

    @Test
    fun aGameLoadedAtItsEndIsOverAtOnce() {
        compose.mainClock.autoAdvance = false
        play("schritt", "1|55|ULDDRRUU|00")
        time(50)
        assertEquals("Dein Dackel ist 9 Felder lang!", outcomes.single().headline)
    }

    @Test
    fun aHeldArrowAndALongSwipeWalkOn() {
        play("schritt", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        val arrow = compose.onNodeWithContentDescription("Nach rechts")
        arrow.performTouchInput { down(center) }
        time(1_000)
        arrow.performTouchInput { up() }
        time(500)
        val held = stored.size
        assertTrue(held in 2..4, "$held steps")
        assertEquals(garden("1|55|LL|00").walk("R".repeat(held)).encode(), stored.last())

        compose.onNode(gardenNode).performTouchInput {
            down(center)
            repeat(3) { moveBy(Offset(0f, -40.dp.toPx())) }
            up()
        }
        time(500)
        assertEquals(garden("1|55|LL|00").walk("R".repeat(held) + "UUU").encode(), stored.last())
    }

    /** "Feierabend" ends the game without asking, so it takes a real tap: no thumb that slides over it. */
    @Test
    fun aSlidingThumbPressesNoButton() {
        play("schritt", "1|55|LL|00")
        val lawn = compose.onNode(gardenNode).fetchSemanticsNode().boundsInRoot.center
        val done = compose.onNodeWithText("Feierabend").fetchSemanticsNode().boundsInRoot.center
        val arrow = compose.onNodeWithContentDescription("Nach oben").fetchSemanticsNode().boundsInRoot.center
        for ((from, to) in listOf(lawn to done, arrow to done, done to lawn, arrow to lawn)) {
            compose.onRoot().performTouchInput {
                down(from)
                repeat(10) { moveBy((to - from) / 10f) }
                up()
            }
            compose.waitForIdle()
        }
        assertEquals(emptyList(), outcomes)
        // The one way that begins in the garden leads him down, those that begin on a button lead him nowhere.
        assertTrue(stored.isNotEmpty())
        assertEquals(stored.indices.map { garden("1|55|LL|00").walk("D".repeat(it + 1)).encode() }, stored)
    }

    @Test
    fun onlyATreatVibrates() {
        play("schritt", "1|55|LL|65", haptics = true)
        act("LR")
        assertEquals("Dackel, 4 Felder lang.", description().substringBefore(" Leckerli"))
        assertEquals(listOf(HapticFeedbackType.Confirm), vibrations)
        assertFalse("1 nach unten." in description(), "no treat ahead: ${description()}")
        act("D")
        assertEquals(1, vibrations.size)
    }

    @Test
    fun withoutVibrationNothingVibrates() {
        play("schritt", "1|55|LL|65")
        act("R")
        assertEquals(4, Garden.decode(stored.last(), 1)?.length)
        assertEquals(emptyList(), vibrations)
    }

    @Test
    fun theButtonsAreLargeEnoughAndSayWhatTheyDo() {
        play("gemuetlich", "1|55|LL|00")
        val buttons = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
        assertEquals(6, buttons.size)
        for (button in buttons) with(compose.density) {
            assertTrue(button.touchBoundsInRoot.width >= 48.dp.toPx() && button.touchBoundsInRoot.height >= 48.dp.toPx(), "${button.touchBoundsInRoot}")
        }
        val done = compose.onNodeWithText("Feierabend").fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals("Spiel beenden", done.label)
        compose.runOnUiThread { assertTrue(done.action!!()) }
        assertEquals("Zeit für ein Nickerchen.", outcomes.single().detail)
    }

    private fun picture(): Bitmap = compose.onNode(gardenNode).captureToImage().asAndroidBitmap()

    /** The picture right after a step and the one half a second later: are they the same? */
    private fun standsAtOnce(reduceMotion: Boolean): Boolean {
        play("schritt", "1|55|LL|00", reduceMotion = reduceMotion)
        compose.mainClock.autoAdvance = false
        act(UP)
        time(32)
        val first = picture()
        time(500)
        return first.sameAs(picture())
    }

    @Test
    fun heGlidesIntoTheNextField() = assertFalse(standsAtOnce(reduceMotion = false))

    @Test
    fun withReducedMotionHeStandsThereAtOnce() = assertTrue(standsAtOnce(reduceMotion = true))

    /** Faster taps than he can glide: he makes every step and arrives with the last one, not long after it. */
    @Test
    fun quickTapsDoNotLeaveHimBehind() {
        play("schritt", "1|55|LL|00")
        compose.mainClock.autoAdvance = false
        act("UURRDD")
        time(300)
        assertEquals(garden("1|55|LL|00").walk("UURRDD").encode(), stored.last())
        val arrived = picture()
        time(2_000)
        assertTrue(arrived.sameAs(picture()))
    }
}
