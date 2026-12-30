package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.noop
import io.github.michaelstetefeldt.pfotenwissen.ui.shot
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class LeashesScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    /** A game with ten dogs after these moves. */
    private fun game(seed: Long, vararg moves: Pair<Int, Spot>) =
        LeashesPlay(moves.fold(newGame(10, seed)) { state, (dog, spot) -> state.move(dog, spot, TINY) }) {}

    private fun show(name: String, dark: Boolean, play: LeashesPlay) = compose.shot(name, dark) {
        // As in RelaxHostScreen.
        Scaffold(topBar = { AppTopBar(LeashesGame.title, onBack = noop, emoji = LeashesGame.emoji) }) { padding ->
            Box(Modifier.padding(padding)) {
                LeashesScreen(RelaxSession(seed = 0, LeashesGame.variants[1]), GameSettings(reduceMotion = false, haptics = false), play)
            }
        }
    }

    @Test
    fun inTheMiddleOfAGame() = show(
        "36_leinensalat",
        dark = false,
        game(
            seed = 26,
            2 to Spot(4998, 7419), 3 to Spot(548, 2891), 4 to Spot(9700, 300), 5 to Spot(2452, 5414),
            7 to Spot(9700, 5064), 8 to Spot(300, 7050), 9 to Spot(9700, 9700),
        ),
    )

    @Test
    fun aHintInTheDark() {
        val play = game(
            seed = 99,
            0 to Spot(7039, 2794), 1 to Spot(2907, 2570), 2 to Spot(4497, 4756), 3 to Spot(2524, 7589),
            6 to Spot(9700, 546), 7 to Spot(9700, 7615), 9 to Spot(7609, 4662),
        )
        runBlocking { play.advise() }
        show("36_leinensalat_dunkel", dark = true, play)
    }
}
