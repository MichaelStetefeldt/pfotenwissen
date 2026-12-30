package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import kotlin.math.max

/**
 * The cards on their mat: drawn in one picture, moved by tapping or dragging. For TalkBack every pile is an element of
 * its own on top of it, with its moves as actions. With [still] nothing glides. [onRest] is for „Rest ablegen“.
 */
@Composable
internal fun PatienceTable(state: PatienceState, still: Boolean, onRest: () -> Unit) {
    // Left stays left, whatever the language of the phone.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // One group for TalkBack: or whatever turns up at the lower edge of a wide table changes the order of the screen.
        BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = MAT_EDGE).semantics { isTraversalGroup = true }) {
            val density = LocalDensity.current
            val layout = remember(constraints, density, state.drawCount) {
                TableLayout(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), density.density, state.drawCount)
            }
            // Long columns make room for what lies on the lower edge: the button and a note.
            val buttonHeight = max(48.dp, with(density) { MaterialTheme.typography.labelLarge.lineHeight.toDp() } + BUTTON_PADDING * 2)
            val rest = if (state.finishingMoves == null) 0.dp else buttonHeight + GAP
            // A note gets two lines. On a small table with a large font the cards need the room more: the text gets
            // smaller there, unless the columns are so short that they leave more room anyway.
            val twoLines = with(density) { MaterialTheme.typography.bodyMedium.lineHeight.toDp() } * 2 + NOTE_PADDING * 2
            val noteHeight = min(twoLines, (maxHeight - rest) * 0.25f)
            val reserved = with(density) { (if (state.note == null) rest else rest + noteHeight + GAP).toPx() }
            val places = remember(layout, state.board, reserved) { layout.places(state.board, reserved) }
            val free = with(density) { layout.freeBelow(places).toDp() } - GAP - rest
            val motion = remember(layout, still) { CardMotion(layout, places, still) }
            SideEffect { motion.show(places) }
            LaunchedEffect(motion, motion.starts) { motion.run() }

            val measurer = rememberTextMeasurer()
            val colors = tableColors()
            val painter = remember(layout, colors, measurer, density) { CardPainter(layout, colors, measurer, density) }
            Canvas(Modifier.fillMaxSize().pointerInput(state, layout, motion) { moveCards(state, layout, motion) }) {
                drawTable(state, layout, motion, painter)
            }
            // Or a drag from the first column would leave the game. Only the cards themselves, as Android allows no more
            // than 200 dp for each edge, and of a larger area it takes the lowest ones.
            for (edge in layout.edges(places)) Box(Modifier.at(edge).systemGestureExclusion())
            Piles(state, layout, places)
            Note(
                state,
                maxWidth = with(density) { layout.columns.width.toDp() },
                maxHeight = max(noteHeight, free),
                Modifier.align(Alignment.BottomCenter).padding(bottom = rest),
            )
            // Not beside the other buttons: there it would push „Tipp“ away, and a finger that comes back to that place
            // would end the game.
            if (state.finishingMoves != null) {
                Button(
                    onRest,
                    Modifier.align(Alignment.BottomCenter).height(buttonHeight).semantics { traversalIndex = Pile.all.size + 1f },
                    enabled = !state.busy,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) { Text("Rest ablegen") }
            }
        }
    }
}

private fun DrawScope.drawTable(state: PatienceState, layout: TableLayout, motion: CardMotion, painter: CardPainter) = with(painter) {
    val board = state.board
    fun top(pile: Pile) = Rect(motion.places.lastOrNull { it.pile == pile }?.topLeft ?: layout.slot(pile).topLeft, layout.card)
    mat(outset = MAT_EDGE.toPx())
    for (pile in Pile.all) slot(pile, again = board.canDraw)
    for (shown in motion.lying()) card(shown)
    val lifted = motion.lifted
    state.tip?.let { move ->
        val first = board.cardsOf(move).firstOrNull()
        val from = top(move.from)
        frame(from.copy(top = motion.places.firstOrNull { it.card == first }?.topLeft?.y ?: from.top), solid = true)
        if (move != Move.DRAW) frame(top(move.to), solid = false)
    }
    if (lifted.isNotEmpty()) {
        val from = motion.places.first { it.card == lifted.first() }.pile
        for (pile in board.placesFor(from, lifted.first())) frame(top(pile), solid = false)
    }
    val above = motion.above()
    val dragged = above.filter { it.card in lifted }
    if (dragged.isNotEmpty()) shadow(Rect(dragged.first().at, layout.card).copy(bottom = dragged.last().at.y + layout.card.height))
    for (shown in above) card(shown)
}

/** One finger at a time: a tap moves a card to the best place, dragging lifts it with all cards on it. */
private suspend fun PointerInputScope.moveCards(state: PatienceState, layout: TableLayout, motion: CardMotion) {
    val slop = max(viewConfiguration.touchSlop, TAP_REACH.toPx())
    var lastTap: PointerInputChange? = null
    awaitEachGesture {
        val down = awaitFirstDown()
        val touched = layout.touched(down.position, motion.places)
        val card = touched?.cards?.firstOrNull()
        // The second half of a double tap does not mean the card that has only just come up there. On the stock,
        // though, a quick finger wants the next card.
        val again = touched?.pile != Pile.Stock && lastTap?.let { tap ->
            down.uptimeMillis - tap.uptimeMillis < viewConfiguration.doubleTapTimeoutMillis &&
                (down.position - tap.position).getDistance() < slop * 2
        } == true
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                // Taken over by someone else, or cancelled by the system.
                if (change.isConsumed) break
                val way = change.position - down.position
                if (motion.lifted.isEmpty() && change.pressed && way.getDistance() > slop && card != null && !state.busy) {
                    state.forgetNote()
                    motion.lift(state.board.loose(touched.pile).dropWhile { it != card })
                }
                val lifted = motion.lifted.firstOrNull()
                if (lifted != null) motion.drag(way)
                change.consume()
                if (change.pressed) continue
                if (lifted != null) {
                    val from = checkNotNull(touched).pile
                    val target = layout.landing(Rect(motion.position(lifted), layout.card), state.board.placesFor(from, lifted), from)
                    motion.letGo()
                    if (target != null) state.play(Move(from, target))
                } else if (touched == null) {
                    state.forgetNote()
                } else if (!again && layout.touched(change.position, motion.places)?.pile == touched.pile) {
                    state.tap(touched)
                    lastTap = change
                }
                break
            }
        } finally {
            if (motion.lifted.isNotEmpty()) motion.letGo()
        }
    }
}

/** What TalkBack finds on the table. The piles take no touches: those are for the cards below. */
@Composable
private fun Piles(state: PatienceState, layout: TableLayout, places: List<Place>) {
    val board = state.board
    Box(Modifier.fillMaxSize()) {
        Pile.all.forEachIndexed { i, pile ->
            key(pile) {
                // A column goes on below its cards: easier to find, and always in the same place.
                val area = if (pile is Pile.Column) layout.slot(pile).copy(bottom = layout.height) else layout.bounds(pile, places)
                val tap = if (state.busy) null else board.tap(pile)
                val moves = if (state.busy) emptyList() else board.movesFrom(pile)
                Box(
                    Modifier.at(area).semantics {
                        traversalIndex = i.toFloat()
                        contentDescription = board.describe(pile)
                        if (tap != null) {
                            onClick(board.nameOf(tap)) {
                                state.play(tap)
                                true
                            }
                        }
                        if (pile != Pile.Stock && moves.isNotEmpty()) {
                            customActions = moves.map { move ->
                                CustomAccessibilityAction(board.nameOf(move)) {
                                    state.play(move)
                                    true
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Modifier.at(area: Rect): Modifier = with(LocalDensity.current) {
    absoluteOffset(area.left.toDp(), area.top.toDp()).size(area.width.toDp(), area.height.toDp())
}

/** Tips and the like, at the lower edge of the table. TalkBack also hears there what a move has changed. */
@Composable
private fun Note(state: PatienceState, maxWidth: Dp, maxHeight: Dp, modifier: Modifier) {
    Box(
        modifier.clearAndSetSemantics {
            traversalIndex = Pile.all.size.toFloat()
            liveRegion = LiveRegionMode.Polite
            if (state.spoken.isNotEmpty()) contentDescription = state.spoken
        },
    ) {
        val note = state.note
        if (note == null) {
            // Always there, so that TalkBack notices when something is said.
            Spacer(Modifier.size(1.dp))
        } else {
            val style = MaterialTheme.typography.bodyMedium
            Text(
                note,
                Modifier
                    .sizeIn(maxWidth = maxWidth, maxHeight = maxHeight)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = NOTE_PADDING),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                // A long text gets a little smaller instead of covering the cards; so do its lines.
                autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.4f, maxFontSize = style.fontSize),
                style = style.copy(lineHeight = 1.4.em),
            )
        }
    }
}

private val NOTE_PADDING = 8.dp
private val BUTTON_PADDING = 4.dp

/** Between what lies on the lower edge of the table, and up to the cards. */
private val GAP = 4.dp

/** So much of the mat shows around the cards. To the left and right it reaches into the margin: the cards need the width. */
private val MAT_EDGE = 6.dp

/** A finger that moves less still taps. */
private val TAP_REACH = 12.dp
