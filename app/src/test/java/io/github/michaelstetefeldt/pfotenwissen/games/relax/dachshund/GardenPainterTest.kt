package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The drawing of "Langer Dackel": he glides without a jump, and everything that matters stands out from the lawn. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class GardenPainterTest {

    private val cell = 40f

    /** He may have crossed the edge: then the new line runs one garden further. */
    private fun assertSamePlace(before: Offset, after: Offset, what: String) {
        fun apart(a: Float, b: Float): Float = (a - b).mod(cell * Garden.SIZE).let { minOf(it, cell * Garden.SIZE - it) }
        assertTrue(apart(before.x, after.x) < 0.5f && apart(before.y, after.y) < 0.5f, "$what: $before, then $after")
    }

    /** Where one step ends the next one begins, for head and tail, around corners, over the edge and while he grows. */
    @Test
    fun heNeverJumps() {
        var grown = 0
        for (seed in 1L..40L) {
            val random = StableRandom(seed)
            val state = DachshundState(RelaxSession(seed, variant = null), byHimself = false)
            var steps = 0
            while (state.walk.garden.end == null && state.walk.garden.length < 30 && steps++ < 5_000) {
                val pose = state.pose
                state.go(state.walk.garden.anyWay(random))
                val next = state.pose
                val before = Track(pose, cell)
                val after = Track(next, cell)
                assertSamePlace(before.position(before.neck(0f)), after.position(after.neck(1f)), "head")
                assertSamePlace(before.position(before.tail(0f)), after.position(after.tail(1f)), "tail")
                val turn = before.direction(before.neck(0f)) - after.direction(after.neck(1f))
                assertTrue(turn.getDistance() < 0.05f, "he looks somewhere else: $turn")
                if (next.grew) {
                    grown++
                    assertEquals(after.tail(1f), after.tail(0f), "his tail waits while he eats")
                }
            }
        }
        assertTrue(grown > 100, "$grown treats")
    }

    @Test
    fun hisNeckRestsInTheFieldOfHisHeadAndHisTailInItsLastOne() {
        val garden = garden("1|73|LLDDRRRDDLLLLLUUULLUURR|51")
        val track = Track(Pose(garden), cell)
        fun field(at: Offset) = Cell((at.x / cell).toInt(), (at.y / cell).toInt())
        assertEquals(garden.head, field(track.position(track.neck(0f))))
        assertEquals(garden.body.last(), field(track.position(track.tail(0f))))
        assertEquals(1, track.copies.size, "drawn once as long as he does not cross the edge")
        assertEquals(2, Track(Pose(garden("1|05|LLL|00")), cell).copies.size)
    }

    @Test
    fun whatMattersStandsOutFromTheLawn() {
        fun contrast(a: Color, b: Color): Float = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)
        for (colors in listOf(GardenColors.light, GardenColors.dark)) {
            for (lawn in listOf(colors.lawn, colors.lawnCheck)) {
                assertTrue(contrast(colors.coat, lawn) >= 3f, "coat")
                assertTrue(contrast(colors.ears, lawn) >= 3f, "ears and paws")
                assertTrue(maxOf(contrast(colors.bone, lawn), contrast(colors.boneEdge, lawn)) >= 3f, "treat")
                assertTrue(contrast(colors.collar, lawn) >= 2f, "the collar looks like a gap in him")
            }
            assertTrue(contrast(colors.face, colors.coat) >= 3f, "eyes and nose")
            assertTrue(contrast(colors.lawn, colors.lawnCheck) < 1.2f, "the pattern of the lawn stays in the background")
        }
    }
}
