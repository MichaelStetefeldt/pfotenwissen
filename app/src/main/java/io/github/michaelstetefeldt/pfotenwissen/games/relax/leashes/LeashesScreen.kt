package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.toSize
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxLayout
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** [play] is only passed in by tests that need a certain moment of a game. */
@Composable
internal fun LeashesScreen(
    session: RelaxSession,
    settings: GameSettings,
    play: LeashesPlay = remember(session) { startPlay(session) },
) {
    val haptics = rememberHaptics(settings)
    val scope = rememberCoroutineScope()
    LaunchedEffect(play) {
        // A game that was left after its last move only has its result to show.
        if (play.open) {
            snapshotFlow { !play.open && play.glide == null }.first { it }
            haptics.good()
            delay(SHOW_END_MS)
        }
        session.finish(outcome(play.state))
    }

    val glide = play.glide
    LaunchedEffect(glide) {
        if (glide == null) return@LaunchedEffect
        glide.progress.animateTo(1f, tween(GLIDE_MS))
        play.arrived(glide)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = roomOn(maxWidth, maxHeight)
        RelaxLayout(
            status = { Status(play, room) },
            controls = {
                if (room.forHelp) HelpLines(play)
                Buttons(play, onHint = { scope.launch { play.advise() } })
            },
        ) {
            Box(Modifier.fillMaxSize().then(if (room.forHelp) Modifier else Modifier.onTouch(play::closeNote))) {
                Meadow(play, calm = settings.reduceMotion, onImprove = { scope.launch { play.improve(it) } })
                if (!room.forHelp) play.note?.text?.let { HelpCard(it) }
            }
        }
    }
}

/**
 * What there is room for around the meadow. That goes by the longest texts and not by the present ones: nothing must move
 * when another text takes their place. If the meadow changed its size with the number in the status, the finger would lose
 * the dog it leads.
 */
private class Room(
    /** "Züge" beside the crossings, otherwise below. */
    val sideBySide: Boolean,
    /** "Züge" at all: it matters least, and must neither be cut in half nor push a button out of sight. */
    val forMoves: Boolean,
    /** Lines of help above the buttons, otherwise a card over the meadow whenever there is something to say. */
    val forHelp: Boolean,
)

@Composable
private fun roomOn(width: Dp, height: Dp): Room {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val title = statusStyle()
    val body = helpStyle()
    val label = MaterialTheme.typography.labelLarge
    return remember(width, height, density, measurer, title, body, label) {
        with(density) {
            // As RelaxLayout divides the screen, which may still be without any size at first.
            val sideways = width > height
            val high = height - 16.dp
            val wide = (if (sideways) min((width - 24.dp) * 0.4f, 320.dp) else width - 24.dp).coerceAtLeast(0.dp)

            fun measure(text: String, style: TextStyle, width: Dp = Dp.Infinity) =
                measurer.measure(text, style, constraints = Constraints(maxWidth = width.roundToPx())).size.toSize().toDpSize()

            val moves = measure("Züge: 888", title)
            val sideBySide = LONGEST_LINES.maxOf { measure(it, title).width } + 16.dp + moves.width <= wide
            val status = if (sideBySide) moves.height else LONGEST_LINES.maxOf { measure(it, title, wide).height } + moves.height
            val help = measure(LeashesPlay.STUCK.text.orEmpty(), body, wide).height
            val words = listOf("Tipp", "Zug zurück").map { measure(it, label) }
            val button = max(48.dp, words[0].height + 16.dp)
            // 24 dp on both sides of a word and 8 dp between the buttons.
            val buttons = if (words[0].width + words[1].width + 104.dp <= wide) button else button * 2 + 8.dp
            Room(
                sideBySide = sideBySide,
                forMoves = if (sideways) status + buttons + 16.dp <= high else status <= high * 0.2f,
                // Upright every line is taken from the meadow. Sideways nothing else needs the room above the buttons.
                forHelp = if (sideways) status + help + buttons + 32.dp <= high else help <= high / 8,
            )
        }
    }
}

private fun startPlay(session: RelaxSession): LeashesPlay {
    val variant = session.variant ?: LeashesGame.variants.first()
    val puzzle = LeashPuzzle.generate(dogs = variant.id.toInt(), seed = session.seed)
    val state = session.saved?.let { LeashesState.decode(it, puzzle) } ?: LeashesState(puzzle)
    return LeashesPlay(state) { session.save(it.encode()) }
}

private fun outcome(state: LeashesState) = RelaxOutcome(
    headline = "Alle Leinen sind frei!",
    solved = true,
    detail = if (state.moves == 1) "Mit 1 Zug" else "Mit ${state.moves} Zügen",
)

@Composable
private fun Status(play: LeashesPlay, room: Room) {
    // While a dog is led around, the number says what letting go would bring.
    val crossings by remember(play) { derivedStateOf { if (play.held != null) play.lying.crossings else play.state.crossings } }
    val line = when (crossings) {
        0 -> "Alle Leinen sind frei!"
        1 -> "Noch 1 Kreuzung"
        else -> "Noch $crossings Kreuzungen"
    }
    val style = statusStyle()
    val lineModifier = Modifier.semantics {
        // The one place that speaks up by itself, so it also passes on what the line of help says.
        liveRegion = LiveRegionMode.Polite
        play.note?.let { contentDescription = "$line. ${it.spoken}" }
    }
    if (room.sideBySide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(line, lineModifier, style = style)
            Text("Züge: ${play.state.moves}", style = style)
        }
    } else {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.TopCenter) {
                for (longest in LONGEST_LINES) Text(longest, Modifier.alpha(0f).clearAndSetSemantics {}, style = style)
                Text(line, lineModifier, style = style, textAlign = TextAlign.Center)
            }
            if (room.forMoves) Text("Züge: ${play.state.moves}", style = style)
        }
    }
}

@Composable
private fun statusStyle() =
    if (LocalDensity.current.fontScale > 1.5f) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium

private val LONGEST_LINES = listOf("Alle Leinen sind frei!", "Noch 888 Kreuzungen")

// Neither the lines nor the card are there for TalkBack: the status speaks for them, or the elements on the meadow do.

@Composable
private fun HelpLines(play: LeashesPlay) {
    val text = play.note?.text ?: when {
        !play.open -> ""
        // Not "in den Kreis": the chosen dog sits in one as well.
        play.hint != null -> "Tipp auf den blassen Kopf, dann läuft der Hund dorthin."
        play.chosen != null -> "Tipp jetzt auf seinen neuen Platz."
        play.state.moves == 0 -> "Zieh einen Hund an eine freie Stelle, oder tipp ihn an."
        else -> "Gestrichelte Leinen kreuzen sich noch."
    }
    val style = helpStyle()
    Box(Modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        // Keeps the room for the longest text.
        Text(LeashesPlay.STUCK.text.orEmpty(), style = style, modifier = Modifier.alpha(0f))
        Text(text, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** Lies over the edge of the meadow until the next touch, wherever that is. */
@Composable
private fun BoxScope.HelpCard(text: String) {
    val style = if (LocalDensity.current.fontScale > 1.5f) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
    Surface(
        modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).clearAndSetSemantics {},
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Text(
            text,
            style = style.balanced(),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/** Notices every touch and leaves it to the elements inside. */
private fun Modifier.onTouch(act: () -> Unit) = pointerInput(act) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        act()
    }
}

@Composable
private fun helpStyle() = MaterialTheme.typography.bodyMedium.balanced()

/**
 * Lines of about the same length: a centered text with a single word in its last line looks lopsided. And no hyphens, there
 * is room for every word of these texts.
 */
private fun TextStyle.balanced() = copy(lineBreak = LineBreak.Heading, hyphens = Hyphens.None)

@Composable
private fun Buttons(play: LeashesPlay, onHint: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(onClick = onHint, enabled = play.open, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Tipp")
        }
        OutlinedButton(onClick = play::undo, enabled = play.open && play.state.past.isNotEmpty(), modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Zug zurück")
        }
    }
}

private const val GLIDE_MS = 280
private const val SHOW_END_MS = 900L
