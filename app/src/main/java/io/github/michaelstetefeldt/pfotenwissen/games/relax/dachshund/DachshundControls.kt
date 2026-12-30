package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.DirectionPad

/** The arrows, and beside them what else there is to do; below them where that is too narrow. */
@Composable
internal fun Controls(state: DachshundState, byHimself: Boolean, onGo: (Direction) -> Unit, onDone: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val fit = rememberFit(maxWidth, byHimself)
        val scale = fit.pad / PAD
        val pad = @Composable {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
                DirectionPad(onGo, Modifier.semantics { isTraversalGroup = true }, repeating = true)
            }
        }
        if (fit.beside) {
            Row(horizontalArrangement = Arrangement.spacedBy(fit.gap)) {
                pad()
                Column(Modifier.semantics { isTraversalGroup = true }, verticalArrangement = Arrangement.spacedBy(ARROW_GAP * scale)) {
                    // Each in line with a row of arrows.
                    val place = Modifier.height(ARROW * scale)
                    Box(place, contentAlignment = Alignment.Center) { DoneButton(state, fit, onDone) }
                    if (byHimself) Box(place, contentAlignment = Alignment.Center) { PauseButton(state, fit) }
                }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                pad()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(fit.gap, Alignment.CenterHorizontally)) {
                    if (byHimself) PauseButton(state, fit)
                    DoneButton(state, fit, onDone)
                }
            }
        }
    }
}

@Composable
private fun DoneButton(state: DachshundState, fit: Fit, onDone: () -> Unit) {
    OutlinedButton(
        onClick = onDone,
        enabled = state.begun && state.walk.garden.end == null,
        modifier = Modifier.width(fit.done).semantics { onClick(label = "Spiel beenden", action = null) },
        contentPadding = LABEL_PADDING,
    ) { Label(DONE, fit) }
}

@Composable
private fun PauseButton(state: DachshundState, fit: Fit) {
    val paused = state.walk.pace == Walk.Pace.PAUSED
    val enabled = state.walk.pace != Walk.Pace.STANDING
    // One button with two looks, not two buttons: TalkBack would lose the one just pressed. In the break it stands out,
    // because nothing moves before it is pressed or a direction given.
    Button(
        onClick = if (paused) state::resume else state::pause,
        modifier = Modifier.width(fit.pause),
        enabled = enabled,
        colors = if (paused) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors(),
        border = if (paused) null else ButtonDefaults.outlinedButtonBorder(enabled),
        contentPadding = LABEL_PADDING,
    ) { Label(if (paused) GO_ON else BREAK, fit) }
}

@Composable
private fun Label(text: String, fit: Fit) {
    val size = with(LocalDensity.current) { fit.letters.toSp() }
    Text(text, maxLines = 1, softWrap = false, style = LocalTextStyle.current.copy(fontSize = size, lineHeight = 1.2.em))
}

/** How the controls fit into a width. */
private class Fit(
    val beside: Boolean,
    /** All arrows together. */
    val pad: Dp,
    val gap: Dp,
    val letters: Dp,
    /** The button "Feierabend". */
    val done: Dp,
    /** The other one, whichever of its labels it shows: nothing moves when they change. */
    val pause: Dp,
)

/**
 * All buttons stay in sight, also on a small screen or with a large font: below the edge nobody would look for them. For that
 * the arrows shrink a little, down to 48 dp, and after them the letters, at most down to their normal size.
 */
@Composable
private fun rememberFit(maxWidth: Dp, byHimself: Boolean): Fit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelLarge
    return remember(maxWidth, byHimself, measurer, density, style) {
        val wished = with(density) { style.fontSize.toDp() }
        val normal = min(style.fontSize.value.dp, wished)
        fun width(text: String, letters: Dp): Dp =
            with(density) { measurer.measure(text, style.copy(fontSize = letters.toSp()), softWrap = false, maxLines = 1).size.width.toDp() }

        /** The largest letters that fit, but not below [least]. */
        fun largest(least: Dp, fits: (Dp) -> Boolean): Dp? = (generateSequence(wished) { it - 1.dp }.takeWhile { it > least } + least).firstOrNull(fits)

        // Later all widths are rounded to whole pixels: with a little less nothing breaks into the next line.
        val room = maxWidth - 1.dp
        fun besideArrows(letters: Dp) = SMALL_PAD + GAP + width(DONE, letters) + EDGES
        fun pause(letters: Dp) = max(width(BREAK, letters), width(GO_ON, letters))
        fun inARow(letters: Dp) = width(DONE, letters) + EDGES + if (byHimself) GAP + pause(letters) + EDGES else 0.dp

        // Letters much smaller than wished are only second best here: below the arrows there is more room for them.
        val beside = largest(min(normal * 1.3f, wished)) { besideArrows(it) <= room }
        if (beside != null) {
            val pad = min(PAD, SMALL_PAD + room - besideArrows(beside))
            val rest = room - besideArrows(beside) - (pad - SMALL_PAD)
            val button = width(DONE, beside) + min(EDGES + rest * 0.7f, ROOMY_EDGES)
            Fit(beside = true, pad, gap = min(GAP + rest * 0.3f, ROOMY_GAP), letters = beside, done = button, pause = button)
        } else {
            val row = largest(normal) { inARow(it) <= room }
            val letters = row ?: largest(normal) { width(DONE, it) + EDGES <= room } ?: normal
            val edges = if (row == null) EDGES else min(EDGES + (room - inARow(row)) / 2, ROOMY_EDGES)
            // Small arrows, because where it is narrow it is mostly low as well: on half a screen, or beside the garden.
            Fit(beside = false, min(SMALL_PAD, maxWidth), GAP, letters, done = width(DONE, letters) + edges, pause = pause(letters) + edges)
        }
    }
}

private const val DONE = "Feierabend"
private const val BREAK = "Pause"
private const val GO_ON = "Weiter"

// The sizes of DirectionPad.
private val ARROW = 56.dp
private val ARROW_GAP = 8.dp
private val PAD = ARROW * 3 + ARROW_GAP * 2

/** With arrows of 48 dp, the least a finger needs. */
private val SMALL_PAD = PAD * (48f / 56f)

private val GAP = 8.dp
private val ROOMY_GAP = 16.dp

/** Left and right of a label together. */
private val EDGES = 20.dp
private val ROOMY_EDGES = 48.dp

/** Above and below, because the width of a button is given. Little, so that large letters do not make it higher. */
private val LABEL_PADDING = PaddingValues(vertical = 4.dp)
