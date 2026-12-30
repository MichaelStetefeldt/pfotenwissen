package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.DirectionPad
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxLayout
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.onSwipe
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlinx.coroutines.delay

@Composable
internal fun TreatsScreen(session: RelaxSession, settings: GameSettings) {
    val table = remember(session) { TreatsTable(session) }
    val progress = rememberProgress(table.motion, settings.reduceMotion)
    val haptics = rememberHaptics(settings)
    val move = { direction: Direction -> if (table.move(direction)) haptics.good() }
    BoxWithConstraints {
        val largestFont = largestStatusFont(maxWidth - 24.dp, maxHeight - 16.dp)
        RelaxLayout(
            status = { TreatsStatus(table.state, table.news, largestFont) },
            controls = { TreatsControls(table, move) },
        ) {
            Box(Modifier.fillMaxSize().onSwipe(onSwipe = move), contentAlignment = Alignment.Center) {
                TreatsBoard(
                    numbers = table.state.numbers,
                    motion = table.motion,
                    progress = progress,
                    modifier = Modifier.sizeIn(maxWidth = BOARD_LIMIT, maxHeight = BOARD_LIMIT).aspectRatio(1f).semantics {
                        contentDescription = describe(table.state.numbers)
                        if (!table.state.stuck) {
                            customActions = Direction.entries.map { CustomAccessibilityAction(it.label) { move(it); true } }
                        }
                    },
                )
            }
        }
    }
}

/** On a tablet a larger board would only make the ways of the eyes longer. */
private val BOARD_LIMIT = 520.dp

/** The board for TalkBack, row by row. */
private fun describe(numbers: List<Int>): String = numbers.chunked(TreatsState.SIZE).mapIndexed { row, fields ->
    "Reihe ${row + 1}: ${fields.joinToString { if (it == 0) "leer" else "$it" }}."
}.joinToString(" ")

/** The running game and what there is to tell about it. */
@Stable
private class TreatsTable(private val session: RelaxSession) {
    var state by mutableStateOf(session.saved?.let { TreatsState.decode(it, session.seed) } ?: TreatsState.start(session.seed))
        private set

    /** The last move on its way; null at the start. */
    var motion by mutableStateOf<Motion?>(null)
        private set
    var news by mutableStateOf(if (state.stuck) TreatsNews.Stuck else TreatsNews.Hello)
        private set

    /** Returns true for the move that brings the first 2048. */
    fun move(direction: Direction): Boolean {
        val move = state.move(direction)
        if (move == null) {
            tell(if (state.stuck) TreatsNews.Stuck else TreatsNews("${direction.label} rutscht nichts."))
            return false
        }
        val goal = state.highest < TreatsState.GOAL && move.after.highest >= TreatsState.GOAL
        change(move.after, Motion(move), TreatsNews.of(move, goal))
        return goal
    }

    fun undo() {
        val before = state.undo() ?: return
        change(
            next = before,
            motion = state.lastMove()?.let { Motion(it, back = true) },
            news = TreatsNews("Zug zurückgenommen.", "Zug zurückgenommen. Punkte: ${before.points}."),
        )
    }

    fun finish() {
        // Whoever takes back a move with the other thumb in the same moment plays on.
        if (!state.stuck) return
        session.finish(
            RelaxOutcome(
                headline = "${state.points} Punkte",
                solved = state.highest >= TreatsState.GOAL,
                detail = "Größte Zahl: ${state.highest}",
                value = state.points,
            ),
        )
    }

    private fun change(next: TreatsState, motion: Motion?, news: TreatsNews) {
        state = next
        this.motion = motion
        tell(news)
        session.save(next.encode())
    }

    /** TalkBack only speaks when the text is another one. If it is the same again, a character nobody hears makes the difference. */
    private fun tell(next: TreatsNews) {
        news = if (next.spoken == news.spoken) next.copy(spoken = next.spoken + "\u200B") else next
    }
}

/** What the last action did: a short line to see and the whole of it for TalkBack. [happy] for the first 2048. */
private data class TreatsNews(val shown: String, val spoken: String = shown, val happy: Boolean = false) {
    companion object {
        val Hello = TreatsNews("Wisch oder tipp auf die Pfeile.", "Schieb mit den Pfeilen oder mit den Aktionen am Spielfeld.")

        /** Is written below the board already. */
        val Stuck = TreatsNews("", STUCK)

        fun of(move: TreatsMove, goal: Boolean): TreatsNews {
            val number = move.after.numbers[move.dealt]
            val place = "Reihe ${move.dealt / TreatsState.SIZE + 1}, Spalte ${move.dealt % TreatsState.SIZE + 1}"
            // "Go on" would be an odd thing to say when this very move was the last one.
            val joy = if (move.after.stuck) "2048!" else "2048! Spiel ruhig weiter."
            return TreatsNews(
                shown = when {
                    goal -> joy
                    move.gained > 0 -> "+${move.gained} Punkte"
                    else -> ""
                },
                spoken = listOfNotNull(
                    joy.takeIf { goal },
                    "${move.gained} Punkte dazu.".takeIf { move.gained > 0 },
                    "Neue $number in $place.",
                    STUCK.takeIf { move.after.stuck },
                ).joinToString(" "),
                happy = goal,
            )
        }
    }
}

private const val STUCK = "Kein Zug mehr möglich."

/**
 * With a larger font the three lines of the status would not fit into the place RelaxLayout has for them: a fifth of the
 * height above the board, or what the arrows leave beside it. Better a bit smaller than cut off.
 */
private fun largestStatusFont(width: Dp, height: Dp): Dp {
    val place = if (width > height) height - ARROWS_HEIGHT - 16.dp else height / 5
    return (place / (3 * 1.25f)).coerceAtLeast(15.dp)
}

/** The status with the highest numbers there are. */
private const val MOST_POINTS = "Punkte: 3932156"
private const val HIGHEST_NUMBER = "Größte Zahl: ${TreatsState.HIGHEST}"

@Composable
private fun TreatsStatus(state: TreatsState, news: TreatsNews, largestFont: Dp) {
    BoxWithConstraints {
        // Never decided by the numbers of the moment: one line more in the middle of a game would push the board and the
        // arrows away from the thumb.
        val title = MaterialTheme.typography.titleMedium.atMost(largestFont)
        val size = with(LocalDensity.current) { title.fontSize.toDp() }
        val largest = min(size, size * (maxWidth / title.widthOf(HIGHEST_NUMBER)))
        val style = title.atMost(largest)
        val sideBySide = style.widthOf("$MOST_POINTS   $HIGHEST_NUMBER") <= maxWidth
        Column {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                maxItemsInEachRow = if (sideBySide) 2 else 1,
            ) {
                for (text in listOf("Punkte: ${state.points}", "Größte Zahl: ${state.highest}")) {
                    Text(text, style = style, softWrap = false, overflow = TextOverflow.Visible)
                }
            }
            val spoken = Modifier.clearAndSetSemantics {
                contentDescription = news.spoken
                liveRegion = LiveRegionMode.Polite
            }
            Box(Modifier.fillMaxWidth().then(spoken)) {
                // Keeps the height of a line, so that the board stays where it is.
                Text(" ", style = style)
                FittingText(
                    news.shown,
                    maxLines = 1,
                    style = if (news.happy) style else MaterialTheme.typography.bodyMedium.atMost(largest),
                    color = if (news.happy) LocalFeedbackColors.current.good else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The size of the arrows ([DirectionPad]). */
private val ARROWS_WIDTH = 184.dp
private val ARROWS_HEIGHT = 120.dp

/**
 * The arrows and "Zug zurück". When no move is left, the way to the result takes the place of the arrows. Everything else
 * stays where it is: some take back several moves quickly, and the next tap must not land on an arrow.
 */
@Composable
private fun TreatsControls(table: TreatsTable, onMove: (Direction) -> Unit) {
    val stuck = table.state.stuck
    BoxWithConstraints {
        if (maxWidth >= 280.dp) {
            Box(Modifier.heightIn(min = ARROWS_HEIGHT), contentAlignment = Alignment.BottomCenter) {
                if (stuck) StuckLine(Modifier.matchParentSize().padding(bottom = 64.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    if (stuck) ResultButton(table::finish, Modifier.width(ARROWS_WIDTH)) else Arrows(onMove)
                    // Two lines of a large font need more than 56 dp, but must not reach up to the line above.
                    UndoButton(table, Modifier.weight(1f, fill = false).heightIn(56.dp, 64.dp))
                }
            }
        } else {
            // Beside the board of a small phone: next to the upper arrow a corner is free.
            val corner = (maxWidth / 2 - 40.dp).coerceAtLeast(52.dp)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (stuck) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StuckLine(Modifier.fillMaxWidth().padding(end = corner + 8.dp).height(56.dp))
                        ResultButton(table::finish, Modifier.fillMaxWidth())
                    }
                } else {
                    Arrows(onMove)
                }
                UndoButton(table, Modifier.align(Alignment.TopEnd).size(corner, 56.dp), padding = 8.dp, asIcon = corner < 64.dp)
            }
        }
    }
}

/** One group for TalkBack: where "Zug zurück" stands beside the upper arrow, it would be read in the middle of the arrows. */
@Composable
private fun Arrows(onMove: (Direction) -> Unit) = DirectionPad(onMove, Modifier.semantics { isTraversalGroup = true })

/** [asIcon] where the words would get smaller than with the normal font. */
@Composable
private fun UndoButton(table: TreatsTable, modifier: Modifier, padding: Dp = 12.dp, asIcon: Boolean = false) {
    OutlinedButton(
        onClick = table::undo,
        modifier = modifier,
        enabled = table.state.canUndo,
        // As round as the arrows, also when two lines of a large font make it higher: they would touch a rounder edge.
        shape = RoundedCornerShape(28.dp),
        contentPadding = PaddingValues(padding, 4.dp),
    ) {
        if (asIcon) {
            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = UNDO, modifier = Modifier.size(32.dp))
        } else {
            FittingText(UNDO, maxLines = 2)
        }
    }
}

private const val UNDO = "Zug zurück"

/** Only to look at: the status tells TalkBack already, and once is enough. */
@Composable
private fun StuckLine(modifier: Modifier) {
    Box(modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        FittingText(STUCK, maxLines = 2, style = MaterialTheme.typography.titleMedium)
    }
}

/** Nothing ends by itself: the player looks at the result or takes back a move. */
@Composable
private fun ResultButton(onFinish: () -> Unit, modifier: Modifier) {
    // Someone who taps the arrows quickly must not end the game with a tap that was meant for one of them. It takes a short
    // rest first: who has not seen yet that no move is left goes on tapping.
    var hasty by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(hasty) {
        delay(600)
        ready = true
    }
    Button({ if (ready) onFinish() else hasty++ }, modifier.height(56.dp), contentPadding = PaddingValues(12.dp, 4.dp)) {
        FittingText("Zum Ergebnis", maxLines = 1)
    }
}
