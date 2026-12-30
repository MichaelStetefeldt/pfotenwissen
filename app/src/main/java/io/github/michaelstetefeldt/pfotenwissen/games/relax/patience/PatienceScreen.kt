package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.GameStatusRow
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxLayout
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun PatienceScreen(session: RelaxSession, settings: GameSettings) {
    val state = remember(session) { PatienceState(session) }
    val haptics = rememberHaptics(settings)
    val wonBefore = remember(state) { state.board.isWon }
    if (state.board.isWon) {
        LaunchedEffect(state) {
            if (!wonBefore) {
                haptics.good()
                delay(FINISHED_MS + if (settings.reduceMotion) 0 else CardMotion.GLIDE_MS)
            }
            session.finish(RelaxOutcome("Die Patience ist aufgegangen!", solved = true, detail = "Mit ${state.round.moves} Zügen"))
        }
    }
    // Above the layout, which builds its parts anew when the phone is turned.
    val scope = rememberCoroutineScope()
    RelaxLayout(
        status = { Status(left = "Abgelegt: ${state.board.cardsAway} von 52", right = "Züge: ${state.round.moves}") },
        controls = {
            Buttons(state, onTip = { scope.launch { state.askForTip() } })
        },
    ) {
        PatienceTable(
            state,
            still = settings.reduceMotion,
            onRest = { scope.launch { state.putAwayTheRest(if (settings.reduceMotion) 0 else NEXT_CARD_MS) } },
        )
    }
}

/** Both on one line, whatever the font size: on a small phone every further line would be missing for the cards. */
@Composable
private fun Status(left: String, right: String) = BoxWithConstraints {
    val density = LocalDensity.current
    val style = MaterialTheme.typography.titleMedium
    val measurer = rememberTextMeasurer()
    // Measured in the usual font size, because from there on text grows less than the font scale says, and with the
    // longest text, so that the size stays the same during a game.
    val usual = Density(density.density)
    val needed = remember(measurer, usual, style) { measurer.measure(LONGEST_STATUS, style, softWrap = false, density = usual).size.width }
    val largest = constraints.maxWidth.toFloat() / needed
    val fitting = if (density.fontScale <= largest) density else Density(density.density, largest)
    CompositionLocalProvider(LocalDensity provides fitting) { GameStatusRow(left, right) }
}

@Composable
private fun Buttons(state: PatienceState, onTip: () -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val size = Modifier.heightIn(min = 48.dp)
    // A little narrower than usual: so two of them fit side by side on a small phone with a large font.
    val padding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    OutlinedButton(onTip, size, enabled = !state.busy, contentPadding = padding) { Text("Tipp") }
    val canUndo = !state.busy && state.round.lastMove != null
    OutlinedButton(state::undo, size, enabled = canUndo, contentPadding = padding) { Text("Zug zurück") }
}

private const val LONGEST_STATUS = "Abgelegt: 52 von 52     Züge: 999"

/** How long the finished table stays. */
private const val FINISHED_MS = 900L

/** „Rest ablegen“: when the next card sets off. */
private const val NEXT_CARD_MS = 85L
