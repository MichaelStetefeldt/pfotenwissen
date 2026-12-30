package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostScreen
import io.github.michaelstetefeldt.pfotenwissen.ui.games.RelaxHostState
import io.github.michaelstetefeldt.pfotenwissen.ui.noop
import io.github.michaelstetefeldt.pfotenwissen.ui.shot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class TreatsScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, state: TreatsState, dark: Boolean = false) = compose.shot(name, dark) {
        val session = RelaxSession(seed = 1, variant = null, saved = state.encode())
        RelaxHostScreen(TreatsGame, RelaxHostState.Playing(session), GameSettings(reduceMotion = false, haptics = false), {}, noop, noop, noop)
    }

    private val midGame = treats(listOf(0, 0, 0, 4, 0, 2, 0, 8, 2, 4, 16, 32, 8, 64, 128, 512)).move(Direction.LEFT)!!.after

    @Test
    fun midGame() = shot("39_leckerli2048", midGame)

    @Test
    fun midGameDark() = shot("39_leckerli2048_dunkel", midGame, dark = true)

    /** Every number but the 2, which is in the other pictures: more does not fit on the board. */
    @Test
    fun nothingMovesAnyMore() {
        val fours = listOf(4, 4, 16, 32, 512, 256, 128, 64, 1024, 2048, 4096, 8192, 131072, 65536, 32768, 16384)
        val full = (1L..100L).map { treats(fours, fours = 2, seed = it).move(Direction.RIGHT)!!.after }.first { it.stuck }
        shot("39_leckerli2048_alle_zahlen", full)
    }
}
