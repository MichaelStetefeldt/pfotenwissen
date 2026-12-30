package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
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
class DachshundScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun play(name: String, variant: String, saved: String, dark: Boolean = false) = compose.shot(name, dark) {
        val session = RelaxSession(seed = 7, DachshundGame.variants.single { it.id == variant }, saved)
        RelaxHostScreen(DachshundGame, RelaxHostState.Playing(session), GameSettings(reduceMotion = false, haptics = false), {}, noop, noop, noop)
    }

    @Test
    fun stepByStep() = play("40_dackel", "schritt", "1|73|LLDDRRRDDLLLLLUUULLUURR|51")

    /** He has crossed the edge, and the game begins with a break. */
    @Test
    fun byHimselfInTheDark() = play("40_dackel_dunkel", "gemuetlich", "1|14|LLLDDRRDDDLLLLLLUURUULL|63", dark = true)
}
