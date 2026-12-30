package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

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
class PatienceScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    /** A game with [deal] after the first [moves] of its solution. */
    private fun inTheMiddle(name: String, drawCount: Int, deal: Int, moves: Int, dark: Boolean) {
        val solution = Move.read(solutions(drawCount).single { it.first == deal }.second)!!
        val round = solution.take(moves).fold(PatienceRound.start(deal, drawCount)) { round, move -> round.play(move)!! }
        val session = RelaxSession(seed = 1, variant = PatienceGame.variants.single { it.id == "$drawCount" }, saved = round.encode())
        compose.shot(name, dark) {
            val settings = GameSettings(reduceMotion = false, haptics = false)
            RelaxHostScreen(PatienceGame, RelaxHostState.Playing(session), settings, {}, noop, noop, noop)
        }
    }

    @Test
    fun light() = inTheMiddle("37_patience", drawCount = 1, deal = 213, moves = 57, dark = false)

    @Test
    fun darkWithThreeCards() = inTheMiddle("37_patience_dunkel", drawCount = 3, deal = 2990, moves = 54, dark = true)
}
