package io.github.michaelstetefeldt.pfotenwissen.ui.games

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGames
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** "Spiele" shows one kind of games at a time and says of each what it does for the weekly goal. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class GamesScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var section by mutableStateOf(GameSection.LEARN)
    private val opened = mutableListOf<String>()

    private val state = GamesUiState(
        loading = false,
        games = MiniGames.all.map { GameCardState(it, playable = true, best = null) },
        relax = RelaxGames.all.map { RelaxCardState(it, if (it.id == "patience") "Aufgegangen: 3" else null, started = it.id == "patience") },
    )

    private fun show() = compose.setContent {
        PfotenwissenTheme { GamesScreen(state, section, { section = it }, { opened += "game/$it" }, { opened += "relax/$it" }, {}) }
    }

    private fun assertGone(text: String) =
        assertEquals(0, compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size, "„$text“ is shown")

    @Test
    fun theChipsSwitchBetweenTheTwoKinds() {
        show()
        compose.onNodeWithText("Mit Lernstoff").assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)) // one of two, for TalkBack
        compose.onNodeWithText("Jedes Spiel zählt für dein Wochenziel.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Blitzrunde").performClick()
        assertGone("Leinensalat")

        compose.onNodeWithText("Zum Abschalten").assertIsNotSelected().performClick().assertIsSelected()
        compose.onNodeWithText("Diese Spiele zählen nicht für dein Wochenziel.", substring = true).assertIsDisplayed()
        assertGone("Blitzrunde")
        for (game in RelaxGames.all) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(game.title))
            compose.onNodeWithText(game.title).performClick()
        }
        assertEquals(listOf("game/blitz") + RelaxGames.all.map { "relax/${it.id}" }, opened)
    }

    @Test
    fun aGameThatWasLeftSaysSo() {
        section = GameSection.RELAX
        show()
        compose.onNodeWithText("Angefangen · Aufgegangen: 3", substring = true).assertIsDisplayed()
    }
}
