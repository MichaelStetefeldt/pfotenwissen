package io.github.michaelstetefeldt.pfotenwissen.games.conveyor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.roundToInt

/** Conveyor belt: one card at a time rides across the belt; tap the right basket before it falls off the end. */
object ConveyorGame : MiniGame {
    override val id = "conveyor"
    override val title = "Fließband"
    override val emoji = "📦"
    override val tagline = "Sortiere die Karten, bevor das Band sie mitnimmt."
    override val howTo = "Auf dem Band fährt eine Karte von links nach rechts. Tippe auf den passenden Korb, " +
        "bevor sie am Ende ankommt. Das Band wird mit jeder Karte etwas schneller. " +
        "Ist „Bewegungen reduzieren“ an, bleibt die Karte stehen und ein Zeitbalken läuft ab."
    override val kind = GameContentKind.CATEGORIZE
    override val minItems = 1
    override val calm = false

    @Composable
    override fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
        val state = remember(seed) { ConveyorState(SortDeck.pick(content, seed)) }
        ConveyorScreen(state, settings, onFinish)
    }
}

class ConveyorState(val deck: SortDeck) {
    /** Position of the current card on the belt, 0 = start, 1 = end. */
    var progress by mutableFloatStateOf(0f)
        private set

    /** Result shown briefly after each card; the belt pauses meanwhile. */
    var feedback by mutableStateOf<SortResult?>(null)
        private set
    private var feedbackLeftMs by mutableLongStateOf(0L)

    val over: Boolean get() = deck.finished && feedback == null

    fun travelMs(): Long = max(MIN_TRAVEL_MS, START_TRAVEL_MS - STEP_MS * deck.position)

    fun tick(deltaMs: Long) {
        if (over) return
        if (feedback != null) {
            feedbackLeftMs -= deltaMs
            if (feedbackLeftMs <= 0) {
                feedback = null
                progress = 0f
            }
            return
        }
        progress += deltaMs / travelMs().toFloat()
        if (progress >= 1f) {
            progress = 1f
            resolve(null)
        }
    }

    fun choose(bin: Int): SortResult? {
        if (feedback != null || deck.finished) return null
        return resolve(bin)
    }

    private fun resolve(bin: Int?): SortResult? {
        val result = deck.sort(bin) ?: return null
        feedback = result
        feedbackLeftMs = if (result.correct) FEEDBACK_GOOD_MS else FEEDBACK_BAD_MS
        return result
    }

    companion object {
        const val START_TRAVEL_MS = 7000L
        const val MIN_TRAVEL_MS = 3500L
        const val STEP_MS = 300L
        const val FEEDBACK_GOOD_MS = 600L
        const val FEEDBACK_BAD_MS = 1500L
    }
}

@Composable
internal fun ConveyorScreen(state: ConveyorState, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
    val haptics = rememberHaptics(settings)
    val start = rememberStartTime()
    val finish by rememberUpdatedState(onFinish)
    val colors = LocalFeedbackColors.current
    val deck = state.deck

    LaunchedEffect(state) {
        runFrames { delta ->
            val before = state.feedback
            state.tick(delta)
            val after = state.feedback
            if (before == null && after != null && after.chosen == null) haptics.bad()
            !state.over
        }
        finish(deck.outcome(elapsedSince(start)))
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GameStatusRow(
            left = "Karte ${(deck.position + if (state.feedback == null) 1 else 0).coerceIn(1, deck.entries.size)} von ${deck.entries.size}",
            right = "✓ ${deck.correctCount}",
        )
        Text(deck.set.title, style = MaterialTheme.typography.titleMedium)

        val shown = state.feedback?.entry ?: deck.current
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val cardWidth = 168.dp
            val travel = (maxWidth - cardWidth).coerceAtLeast(0.dp)
            val beltColor = MaterialTheme.colorScheme.surfaceContainerHighest
            val stripeColor = MaterialTheme.colorScheme.outlineVariant
            val shift = if (settings.reduceMotion) 0f else state.progress
            Canvas(Modifier.fillMaxWidth().height(64.dp).align(Alignment.Center).offset(y = 52.dp)) {
                drawRoundRect(beltColor, cornerRadius = CornerRadius(24f, 24f))
                val gap = 28.dp.toPx()
                val offset = (shift * size.width) % gap
                clipRect {
                    var x = -gap + offset
                    while (x < size.width + gap) {
                        drawLine(stripeColor, Offset(x, 0f), Offset(x + gap / 2, size.height), strokeWidth = 4.dp.toPx())
                        x += gap
                    }
                }
                drawRect(stripeColor, topLeft = Offset(0f, size.height - 4.dp.toPx()), size = Size(size.width, 4.dp.toPx()))
            }
            if (shown != null) {
                val result = state.feedback
                val density = LocalDensity.current
                val x = if (settings.reduceMotion) travel / 2 else travel * state.progress
                val (container, content, border) = when {
                    result == null -> Triple(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.outline)
                    result.correct -> Triple(colors.goodContainer, colors.onGoodContainer, colors.good)
                    else -> Triple(colors.almostContainer, colors.onAlmostContainer, colors.almost)
                }
                Card(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset(with(density) { x.roundToPx() }, 0) }
                        .width(cardWidth)
                        .height(96.dp),
                    colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
                    border = BorderStroke(2.dp, border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                ) {
                    Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
                        BasicText(
                            shown.text,
                            style = MaterialTheme.typography.titleMedium.copy(color = content, textAlign = TextAlign.Center),
                            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 18.sp),
                        )
                    }
                }
            }
        }

        if (settings.reduceMotion) {
            TimerBar(if (state.feedback != null) 0f else 1f - state.progress, label = "Zeit für diese Karte")
        }

        val result = state.feedback
        Box(Modifier.fillMaxWidth().height(28.dp).semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
            if (result != null) {
                val target = deck.categories.getOrElse(result.entry.category) { "?" }
                Text(
                    when {
                        result.correct -> "✓ Richtig: $target"
                        result.chosen == null -> "Verpasst – gehört zu „$target“"
                        else -> "↻ Gehört zu „$target“"
                    },
                    color = if (result.correct) colors.good else colors.almost,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            deck.categories.forEachIndexed { i, name ->
                val highlight = when {
                    result == null -> null
                    i == result.entry.category -> colors.goodContainer to colors.onGoodContainer
                    i == result.chosen -> colors.almostContainer to colors.onAlmostContainer
                    else -> null
                }
                FilledTonalButton(
                    onClick = { state.choose(i)?.let { if (it.correct) haptics.good() else haptics.bad() } },
                    modifier = Modifier.weight(1f).height(104.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = if (highlight != null) {
                        ButtonDefaults.filledTonalButtonColors(containerColor = highlight.first, contentColor = highlight.second)
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🧺", style = MaterialTheme.typography.titleLarge)
                        Text(name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 3)
                    }
                }
            }
        }
    }
}
