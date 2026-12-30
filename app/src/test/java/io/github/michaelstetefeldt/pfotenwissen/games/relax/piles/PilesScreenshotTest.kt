package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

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

/** A meadow half searched, with everything there is to see: grass, bags, numbers and a pile somebody stepped into. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PilesScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val saved = storedMeadow(
        "oooooooo", "Booooooo", "oooooooo", "ooooooBo", "oooooooo", "oooBoooo",
        "oooBBoOB", "cCcooooc", "cccoBBCc", "Cccccccc", "ccccccCc", "cccCcccC",
    )

    private fun meadow(name: String, dark: Boolean) {
        val variant = PilesGame.variants.single { it.id == MeadowSize.DOG_MEADOW.id }
        val playing = RelaxHostState.Playing(RelaxSession(seed = 1, variant, saved, onSave = {}, onFinish = {}))
        compose.shot(name, dark) {
            RelaxHostScreen(PilesGame, playing, GameSettings(reduceMotion = false, haptics = false), {}, noop, noop, noop)
        }
    }

    @Test
    fun light() = meadow("38_haeufchen", dark = false)

    @Test
    fun dark() = meadow("38_haeufchen_dunkel", dark = true)
}
