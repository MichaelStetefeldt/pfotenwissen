package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertNotNull

/** The game on a screen, with everything its tests need to look at it and to play it. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
internal abstract class PatienceOnScreen {

    @get:Rule
    val compose = createComposeRule()

    val saves = mutableListOf<String>()
    val outcomes = mutableListOf<RelaxOutcome>()
    var size by mutableStateOf(DpSize(400.dp, 760.dp))
    var fontScale by mutableStateOf(1f)

    fun start(drawCount: Int = 1, saved: String? = null, seed: Long = 1, still: Boolean = true) {
        val variant = PatienceGame.variants.single { it.id == "$drawCount" }
        val session = RelaxSession(seed, variant, saved, onSave = { saves += it }, onFinish = { outcomes += it })
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PfotenwissenTheme {
                    Box(Modifier.size(size)) { PatienceGame.Play(session, GameSettings(reduceMotion = still, haptics = false)) }
                }
            }
        }
    }

    /** The first deal of the bank after the first [count] moves of its solution. */
    fun after(count: Int, drawCount: Int = 1): PatienceRound {
        val (deal, moves) = solutions(drawCount).first()
        return Move.read(moves)!!.take(count).fold(PatienceRound.start(deal, drawCount)) { round, move -> round.play(move)!! }
    }

    /** The first deal of the bank, played with the tips until only „Rest ablegen“ is left. */
    fun beforeTheRest(): PatienceRound =
        generateSequence(after(0)) { it.play(it.board.hint()!!) }.first { it.board.finishingMoves() != null }

    fun node(board: Board, pile: Pile): SemanticsNode =
        compose.onNodeWithContentDescription(board.describe(pile)).fetchSemanticsNode()

    /** The element that says what has changed. It is as large as the visible note, and tiny without one. */
    fun noteShows(): Boolean {
        val says = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
        return compose.onNode(says).fetchSemanticsNode().size.height > 20
    }

    fun drag(from: Offset, to: Offset) {
        compose.onRoot().performTouchInput {
            down(from)
            repeat(8) { moveTo(from + (to - from) * ((it + 1) / 8f)) }
            up()
        }
        compose.waitForIdle()
    }

    /** Where the cards of [board] lie on the table that shows, and where that table is. */
    fun onTable(board: Board): Pair<TableLayout, Offset> {
        val table = assertNotNull(node(board, Pile.Stock).parent)
        val layout = TableLayout(table.size.width.toFloat(), table.size.height.toFloat(), compose.density.density, board.drawCount)
        return layout to table.positionInRoot
    }

    /** The middle of the topmost card of [pile]. */
    fun openCard(board: Board, pile: Pile.Column): Offset {
        val (layout, table) = onTable(board)
        return table + layout.places(board).last { it.pile == pile }.topLeft + layout.card.center
    }
}
