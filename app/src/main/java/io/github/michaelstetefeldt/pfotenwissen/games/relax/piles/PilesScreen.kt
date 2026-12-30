package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxLayout
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Side of a field: as large as the width allows, between these two. */
private val MinField = 36.dp
private val MaxField = 56.dp

/** The soil around the fields. */
private val Border = 4.dp

/** Of the board on a wide screen, and so also of what is above and below it. */
private val MaxWidth = MaxField * MEADOW_COLUMNS + Border * 2

/** Follows the corners of the sods, so that the ripple of a touch stays on them. */
private val FieldShape = RoundedCornerShape(percent = 23)

/** The meadow stands still for a moment before the result covers it. */
private const val PAUSE_AT_THE_END_MS = 900L

@Composable
internal fun PilesScreen(session: RelaxSession, settings: GameSettings) {
    val state = remember(session) { PilesState(session) }
    val haptics = rememberHaptics(settings)
    // Here and not in the board, which is built anew when the screen is turned.
    val scroll = rememberScrollState()

    val overAtTheStart = remember(state) { state.meadow.done }
    LaunchedEffect(state, state.meadow.done) {
        if (!state.meadow.done) return@LaunchedEffect
        if (!overAtTheStart) delay(PAUSE_AT_THE_END_MS)
        session.finish(state.outcome())
    }

    // Every opening runs on its own: the next move must not cut short what still fades.
    val motion = rememberCoroutineScope()
    val onAct = { index: Int, action: TapMode, held: Boolean ->
        val before = state.meadow
        val opening = state.act(index, action, fade = !settings.reduceMotion)
        if (opening != null) motion.launch { opening.play() }
        val after = state.meadow
        when {
            after === before -> Unit
            after.steps > before.steps -> haptics.bad()
            // The finger hides the field it holds.
            held || after.done -> haptics.good()
        }
    }
    RelaxLayout(
        status = { PilesStatus(state.meadow) },
        controls = {
            ModeSwitch(state.mode, onChoose = state::choose)
            MessageLine(state.message, PilesTexts.hint(state.meadow, state.mode))
        },
    ) {
        MeadowBoard(state.meadow, state.mode, state.openings, scroll, onAct)
    }
}

@Composable
private fun PilesStatus(meadow: Meadow) {
    // Tight lines: with the largest font there are two of them, and not much room.
    val style = MaterialTheme.typography.titleMedium.copy(lineHeight = 20.sp)
    // Too many bags are easy to miss, unlike the number that goes down with every bag.
    val bags = if (meadow.left < 0) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
    val line = Modifier.widthIn(max = MaxWidth).fillMaxWidth()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // The largest numbers hold the place, and that for the steps is taken from the start: otherwise the meadow would jump
        // under the finger as soon as the texts need a second line, or no longer do.
        FlowRow(line, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Noch ${meadow.size.piles} Häufchen", OnlyPlace.gapAfter(16.dp), style = style)
            Text("Reingetreten: ${meadow.size.piles}", OnlyPlace, style = style)
        }
        FlowRow(line, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(PilesTexts.left(meadow), bags.gapAfter(16.dp), style = style)
            Text("Reingetreten: ${meadow.steps}", if (meadow.steps == 0) OnlyPlace else Modifier, style = style)
        }
    }
}

/** Takes its place, but invisible and silent. */
private val OnlyPlace = Modifier.clearAndSetSemantics {}.drawWithContent {}

/** Keeps the next text in the line away. Unlike a padding it never takes room from this one, which would break in two. */
private fun Modifier.gapAfter(gap: Dp): Modifier = layout { measurable, constraints ->
    val text = measurable.measure(constraints)
    layout((text.width + gap.roundToPx()).coerceAtMost(constraints.maxWidth), text.height) { text.placeRelative(0, 0) }
}

@Composable
private fun ModeSwitch(mode: TapMode, onChoose: (TapMode) -> Unit) {
    val padding = 8.dp
    val gap = 6.dp
    BoxWithConstraints(Modifier.widthIn(max = MaxWidth).fillMaxWidth()) {
        // A large font must leave room for the check mark. Both labels get the size the longer one needs for that.
        val style = MaterialTheme.typography.labelLarge
        val label = rememberTextMeasurer().measure(TapMode.LOOK.label, style, softWrap = false).size.width
        val size = with(LocalDensity.current) {
            val room = (maxWidth / 2 - padding * 2 - gap - SegmentedButtonDefaults.IconSize).toPx()
            // In pixels: twice the sp is not always twice as large.
            (style.fontSize.toPx() * (room / label).coerceIn(0.1f, 1f)).toSp()
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            TapMode.entries.forEachIndexed { position, entry ->
                SegmentedButton(
                    selected = entry == mode,
                    onClick = { onChoose(entry) },
                    shape = SegmentedButtonDefaults.itemShape(position, TapMode.entries.size),
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(padding),
                    // The button would not count its own icon when it measures the label.
                    icon = {},
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
                        if (entry == mode) Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(SegmentedButtonDefaults.IconSize))
                        Text(entry.label, fontSize = size, softWrap = false)
                    }
                }
            }
        }
    }
}

/**
 * What happened, otherwise a hint. TalkBack reads out only the former by itself. Always the same height, so that neither the
 * meadow nor the switch jumps under the finger: a large font shrinks before it needs more.
 */
@Composable
private fun MessageLine(message: String?, hint: String) {
    val style = MaterialTheme.typography.bodyMedium
    // With a little room for rounding. minLines would count with the size the text has shrunk to, which differs from text to text.
    val twoLines = with(LocalDensity.current) { style.fontSize.toDp() } * 2.7f
    Text(
        message ?: hint,
        Modifier
            .widthIn(max = MaxWidth)
            .fillMaxWidth()
            .height(twoLines.coerceAtMost(64.dp))
            .semantics { if (message != null) liveRegion = LiveRegionMode.Polite },
        color = with(MaterialTheme.colorScheme) { if (message == null) onSurfaceVariant else onSurface },
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
        textAlign = TextAlign.Center,
        maxLines = 2,
        // Lines of about the same length look better in the middle than a last one with a single word.
        style = style.copy(lineHeight = 1.3.em, lineBreak = LineBreak.Heading, hyphens = Hyphens.None),
    )
}

@Composable
private fun MeadowBoard(
    meadow: Meadow,
    mode: TapMode,
    openings: Map<Int, Opening>,
    scroll: ScrollState,
    onAct: (Int, TapMode, Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // In whole pixels: rounded one by one, the last field might no longer fit.
        val border = with(LocalDensity.current) { Border.roundToPx() }
        val range = with(LocalDensity.current) { MinField.toPx().toInt()..MaxField.toPx().toInt() }
        val field = ((constraints.maxWidth - 2 * border) / MEADOW_COLUMNS).coerceIn(range)
        val art = rememberMeadowArt(field)
        // Only in a window narrower than any phone.
        val tooWide = field * MEADOW_COLUMNS + 2 * border > constraints.maxWidth
        Box(
            Modifier
                .fillMaxSize()
                .fadingEdges(scroll, MaterialTheme.colorScheme.background)
                // Not if everything fits: a trembling finger would count as scrolling and its tap would be lost.
                .verticalScroll(scroll, enabled = scroll.maxValue > 0)
                .then(if (tooWide) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Layout(
                content = {
                    for (index in 0 until meadow.size.fields) {
                        val cover = meadow.cover(index)
                        MeadowField(
                            index = index,
                            cover = cover,
                            number = if (cover == Cover.OPEN) meadow.pilesAround(index) else 0,
                            tap = mode.takeIf { !meadow.done && (cover == Cover.CLOSED || cover == Cover.BAG) },
                            canLookAround = !meadow.done && meadow.canLookAround(index),
                            opening = openings[index],
                            art = art,
                            onAct = onAct,
                        )
                    }
                },
                modifier = Modifier.background(art.colors.soil, RoundedCornerShape(12.dp)).padding(Border),
            ) { fields, _ ->
                val placeables = fields.map { it.measure(Constraints.fixed(field, field)) }
                layout(field * MEADOW_COLUMNS, field * meadow.size.rows) {
                    placeables.forEachIndexed { index, placeable ->
                        // A layer for each: a field that changes does not make the others draw again.
                        placeable.placeWithLayer(index % MEADOW_COLUMNS * field, index / MEADOW_COLUMNS * field) {
                            shape = FieldShape
                            clip = true
                        }
                    }
                }
            }
        }
    }
}

/**
 * One field. Its place is the name and what can be seen of it the state: TalkBack reads a new state of the field it is
 * on by itself, but not a new name. [tap] is what a tap does on a closed field, null if nothing.
 */
@Composable
private fun MeadowField(
    index: Int,
    cover: Cover,
    number: Int,
    tap: TapMode?,
    canLookAround: Boolean,
    opening: Opening?,
    art: MeadowArt,
    onAct: (Int, TapMode, Boolean) -> Unit,
) {
    val touch = when {
        tap != null -> Modifier.combinedClickable(
            onClickLabel = PilesTexts.action(tap, cover),
            onLongClickLabel = PilesTexts.action(tap.other, cover),
            onLongClick = { onAct(index, tap.other, true) },
            // It would not ask the settings of the app.
            hapticFeedbackEnabled = false,
            onClick = { onAct(index, tap, false) },
        )
        canLookAround -> Modifier.clickable(onClickLabel = PilesTexts.LOOK_AROUND) { onAct(index, TapMode.LOOK, false) }
        // Keeps its touches, although nothing happens. What can be tapped reaches up to 48 dp: on a small phone a touch near
        // the edge would otherwise open the closed field beside it.
        else -> Modifier.pointerInput(Unit) {}
    }
    Spacer(
        Modifier
            .semantics {
                contentDescription = PilesTexts.place(index)
                stateDescription = PilesTexts.state(cover, number)
                if (tap != null) {
                    customActions = listOf(
                        CustomAccessibilityAction(PilesTexts.action(tap.other, cover)) {
                            onAct(index, tap.other, false)
                            true
                        },
                    )
                }
            }
            .then(touch)
            .drawBehind {
                with(art) {
                    field(index, cover, number)
                    val grass = opening?.grass(index) ?: 0f
                    if (grass > 0f) closed(index, grass)
                }
            },
    )
}

/** Fades the edge behind which the meadow goes on, so that nobody misses the fields out of sight. */
private fun Modifier.fadingEdges(scroll: ScrollState, background: Color): Modifier = drawWithContent {
    drawContent()
    val depth = 20.dp.toPx()
    val clear = background.copy(alpha = 0f)
    if (scroll.canScrollBackward) {
        drawRect(Brush.verticalGradient(listOf(background, clear), startY = 0f, endY = depth), size = Size(size.width, depth))
    }
    if (scroll.canScrollForward) {
        val top = size.height - depth
        drawRect(Brush.verticalGradient(listOf(clear, background), startY = top, endY = size.height), Offset(0f, top), Size(size.width, depth))
    }
}
