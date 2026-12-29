package io.github.michaelstetefeldt.pfotenwissen.ui.games

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameScore
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The emojis around a game are decoration, as on its card under "Spiele" (ActionCard): TalkBack hears the game by its
 * name, in the top bar and in the intro, and the result by its headline. On screen they stay (07_spiel_intro,
 * 15_spiel_ergebnis).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class GameHostScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val game = MiniGames.byId("blocks")!!

    private val play = GameSettings(reduceMotion = false, haptics = false)

    private var state by mutableStateOf<GameHostState>(GameHostState.Loading)

    private fun show(first: GameHostState) {
        state = first
        compose.setContent { PfotenwissenTheme { GameHostScreen(game, null, state, play, {}, {}, {}) } }
    }

    /** How many nodes would make TalkBack say [emoji]: in the tree before merging, as TalkBack gets it. */
    private fun spoken(emoji: String) = compose.onAllNodes(hasText(emoji, substring = true), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun theTopBarNamesTheGameWithoutItsEmoji() {
        show(GameHostState.Loading)
        // While the game loads, only the top bar names it.
        val title = compose.onNodeWithText(game.title, useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
        assertEquals(listOf(game.title), title.config[SemanticsProperties.Text].map { it.text })
        assertEquals(0, spoken(game.emoji))
        // The emoji is left out for TalkBack, the button next to it is not.
        compose.onNodeWithContentDescription("Zurück").assertIsDisplayed()
    }

    @Test
    fun theIntroStartsWithTheNameOfTheGame() {
        show(GameHostState.Intro(focusIgnored = false, best = GameScore("blocks", 7, 10)))
        compose.onNodeWithText(game.howTo).assertIsDisplayed()
        compose.onNodeWithText("Dein Bestwert: 7 von 10").assertIsDisplayed()
        // The large emoji above the name of the game (in the top bar it stands before the name).
        assertEquals(0, compose.onAllNodes(hasText(game.emoji), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(0, spoken(game.emoji))
    }

    @Test
    fun theResultStartsWithItsHeadline() {
        val outcome = GameOutcome(score = 8, maxScore = 10, durationMs = 60_000, headline = "8 von 10 richtig", review = emptyList())
        show(GameHostState.Result(outcome, newBest = true, saving = false))
        compose.onNodeWithText("Neuer Bestwert!").assertIsDisplayed()
        assertEquals(0, spoken("🎉"))

        compose.runOnIdle { state = GameHostState.Result(outcome, newBest = false, saving = false, best = GameScore("blocks", 9, 10)) }
        compose.onNodeWithText("Dein Bestwert: 9 von 10").assertIsDisplayed()
        assertEquals(0, spoken("✨"))
        compose.onNodeWithText("8 von 10 richtig").assertIsDisplayed()
    }
}
