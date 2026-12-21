package io.github.michaelstetefeldt.pfotenwissen.games.blocks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.GameStatusRow
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.SortDeck
import io.github.michaelstetefeldt.pfotenwissen.games.SortResult
import io.github.michaelstetefeldt.pfotenwissen.games.TimerBar
import io.github.michaelstetefeldt.pfotenwissen.games.elapsedSince
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import io.github.michaelstetefeldt.pfotenwissen.games.rememberStartTime
import io.github.michaelstetefeldt.pfotenwissen.games.runFrames
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlin.math.max
import kotlin.random.Random

/**
 * "Klötzchen-Regen": a falling-blocks sorting game. Each block carries a term and falls into one of the
 * category columns. Correctly sorted blocks disappear, wrong ones stay and pile up. A full column ends the game.
 *
 * Deliberately an own design in the falling-blocks genre: no tetrominoes, no rotation, no line clearing.
 */
object BlocksGame : MiniGame {
    override val id = "blocks"
    override val title = "Klötzchen-Regen"
    override val emoji = "🧱"
    override val tagline = "Lenk die fallenden Klötzchen in die richtige Spalte."
    override val howTo = "Ein Klötzchen mit einem Begriff fällt von oben. Tippe auf eine Spalte, dann rutscht es dorthin. " +
        "Tippst du dieselbe Spalte noch einmal (oder auf „Fallen lassen“), fällt es sofort. " +
        "Richtig einsortierte Klötzchen verschwinden, falsche bleiben liegen. Ist eine Spalte voll, ist das Spiel vorbei."
    override val kind = GameContentKind.CATEGORIZE
    override val minItems = 1
    override val calm = false

    @Composable
    override fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
        val state = remember(seed) {
            val deck = SortDeck.pick(content, seed)
            BlocksState(deck, Random(seed xor 0x5EEDL))
        }
        BlocksScreen(state, settings, onFinish)
    }
}

class BlocksState(val deck: SortDeck, private val random: Random) {
    data class Landing(val result: SortResult, val column: Int, val row: Int)

    val columns: Int = deck.categories.size
    val stacks: List<SnapshotStateList<CategorizeEntry>> = List(columns) { mutableStateListOf() }

    var column by mutableIntStateOf(random.nextInt(columns))
        private set

    /** Vertical position of the falling block in rows (0 = top row). */
    var y by mutableFloatStateOf(0f)
        private set
    var landing by mutableStateOf<Landing?>(null)
        private set
    private var landingLeftMs by mutableLongStateOf(0L)
    var columnFull by mutableStateOf(false)
        private set

    val busy: Boolean get() = landing != null || deck.finished
    val over: Boolean get() = deck.finished && landing == null

    fun landingRow(c: Int): Int = ROWS - 1 - stacks[c].size

    /** Time for the full drop from the top to the floor; gets shorter with every block. */
    fun fallMs(): Long = max(MIN_FALL_MS, START_FALL_MS - STEP_MS * deck.position)

    fun tick(deltaMs: Long) {
        if (over) return
        if (landing != null) {
            landingLeftMs -= deltaMs
            if (landingLeftMs <= 0) {
                landing = null
                if (!deck.finished) spawn()
            }
            return
        }
        y += deltaMs * (ROWS - 1) / fallMs().toFloat()
        if (y >= landingRow(column)) land()
    }

    /** Tap on a column: move there; tapping the current column drops the block. */
    fun tapColumn(c: Int): SortResult? {
        if (busy || c !in 0 until columns) return null
        if (c == column) return land()
        column = c
        return if (y >= landingRow(c)) land() else null
    }

    fun drop(): SortResult? = if (busy) null else land()

    private fun land(): SortResult? {
        val result = deck.sort(column) ?: return null
        val row = landingRow(column)
        if (!result.correct) stacks[column] += result.entry
        y = row.toFloat()
        landing = Landing(result, column, row)
        landingLeftMs = if (result.correct) LANDING_GOOD_MS else LANDING_BAD_MS
        if (stacks.any { it.size >= MAX_STACK }) {
            columnFull = true
            deck.abandonRest()
        }
        return result
    }

    private fun spawn() {
        y = 0f
        column = random.nextInt(columns)
    }

    fun outcome(durationMs: Long): GameOutcome {
        val base = deck.outcome(durationMs)
        return if (columnFull) base.copy(headline = "Spalte voll! ${deck.correctCount} von ${deck.entries.size} richtig einsortiert") else base
    }

    companion object {
        const val ROWS = 6
        const val MAX_STACK = 4
        const val START_FALL_MS = 8000L
        const val MIN_FALL_MS = 4000L
        const val STEP_MS = 350L
        const val LANDING_GOOD_MS = 550L
        const val LANDING_BAD_MS = 1500L
    }
}

@Composable
internal fun BlocksScreen(state: BlocksState, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
    val haptics = rememberHaptics(settings)
    val start = rememberStartTime()
    val finish by rememberUpdatedState(onFinish)
    val colors = LocalFeedbackColors.current
    val scheme = MaterialTheme.colorScheme
    val deck = state.deck

    LaunchedEffect(state) {
        runFrames { delta ->
            val before = state.landing
            state.tick(delta)
            val after = state.landing
            if (before == null && after != null) {
                if (after.result.correct) haptics.good() else haptics.bad()
            }
            !state.over
        }
        finish(state.outcome(elapsedSince(start)))
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GameStatusRow(
            left = "Klötzchen ${(deck.position + if (state.landing == null) 1 else 0).coerceIn(1, deck.entries.size)} von ${deck.entries.size}",
            right = "✓ ${deck.correctCount}",
        )
        Text(deck.set.title, style = MaterialTheme.typography.titleMedium)
        if (settings.reduceMotion) {
            val fraction = if (state.landing != null) 0f else 1f - state.y / state.landingRow(state.column).coerceAtLeast(1)
            TimerBar(fraction, label = "Zeit bis das Klötzchen landet")
        }

        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(scheme.surfaceContainer),
        ) {
            val colWidth = maxWidth / state.columns
            val rowHeight = maxHeight / BlocksState.ROWS

            // Columns: tap targets with a subtle highlight for the active column.
            Row(Modifier.fillMaxSize()) {
                for (c in 0 until state.columns) {
                    val active = c == state.column && state.landing == null
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (active) scheme.primary.copy(alpha = 0.08f) else Color.Transparent)
                            .border(BorderStroke(0.5.dp, scheme.outlineVariant))
                            .clickable { state.tapColumn(c)?.let { if (it.correct) haptics.good() else haptics.bad() } }
                            .semantics {
                                role = Role.Button
                                contentDescription = "Spalte ${deck.categories[c]}"
                            },
                    )
                }
            }

            // Wrong blocks that piled up.
            state.stacks.forEachIndexed { c, stack ->
                stack.forEachIndexed { level, entry ->
                    Block(
                        text = entry.text,
                        x = colWidth * c,
                        y = rowHeight * (BlocksState.ROWS - 1 - level),
                        width = colWidth,
                        height = rowHeight,
                        container = colors.almostContainer,
                        content = colors.onAlmostContainer,
                        border = colors.almost,
                    )
                }
            }

            // Falling block or the block that just landed.
            val landing = state.landing
            val entry = landing?.result?.entry ?: deck.current
            if (entry != null && (landing == null || landing.result.correct)) {
                val rowPos = when {
                    landing != null -> landing.row.toFloat()
                    settings.reduceMotion -> 0f
                    else -> state.y
                }
                Block(
                    text = entry.text,
                    x = colWidth * (landing?.column ?: state.column),
                    y = rowHeight * rowPos,
                    width = colWidth,
                    height = rowHeight,
                    container = if (landing != null) colors.goodContainer else scheme.primaryContainer,
                    content = if (landing != null) colors.onGoodContainer else scheme.onPrimaryContainer,
                    border = if (landing != null) colors.good else scheme.primary,
                )
            }
        }

        // Column labels below the board (also tappable).
        Row(Modifier.fillMaxWidth()) {
            deck.categories.forEachIndexed { c, name ->
                val landing = state.landing
                val tint = when {
                    landing == null -> scheme.onSurface
                    c == landing.result.entry.category -> colors.good
                    else -> scheme.onSurfaceVariant
                }
                Text(
                    name,
                    style = MaterialTheme.typography.labelLarge,
                    color = tint,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clickable { state.tapColumn(c)?.let { if (it.correct) haptics.good() else haptics.bad() } }
                        .padding(4.dp),
                )
            }
        }

        val landing = state.landing
        Box(Modifier.fillMaxWidth().height(26.dp).semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
            if (landing != null) {
                val target = deck.categories.getOrElse(landing.result.entry.category) { "?" }
                Text(
                    if (landing.result.correct) "✓ Richtig: $target" else "↻ „${landing.result.entry.text}“ gehört zu „$target“",
                    color = if (landing.result.correct) colors.good else colors.almost,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
            } else if (state.columnFull) {
                Text("Spalte voll!", color = colors.almost, style = MaterialTheme.typography.titleSmall)
            }
        }

        Button(
            onClick = { state.drop()?.let { if (it.correct) haptics.good() else haptics.bad() } },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text("⬇  Fallen lassen")
        }
    }
}

@Composable
private fun Block(
    text: String,
    x: Dp,
    y: Dp,
    width: Dp,
    height: Dp,
    container: Color,
    content: Color,
    border: Color,
) {
    // A plain Box, not a Card: a Card (Surface) swallows touches, so a tap on a block would never
    // reach the column underneath. Blocks are only pictures; the columns take the taps.
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .offset(x = x, y = y)
            .size(width = width, height = height)
            .padding(3.dp)
            .clip(shape)
            .background(container)
            .border(BorderStroke(2.dp, border), shape)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style = MaterialTheme.typography.labelLarge.copy(color = content, textAlign = TextAlign.Center),
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 15.sp),
        )
    }
}
