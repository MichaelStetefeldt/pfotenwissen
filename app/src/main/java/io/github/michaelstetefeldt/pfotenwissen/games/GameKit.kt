package io.github.michaelstetefeldt.pfotenwissen.games

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeEntry
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeSet
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlin.random.Random

/**
 * Runs [onFrame] once per display frame with the time since the previous frame.
 * The delta is capped so that a paused app (no frames while in the background) does not "jump" the game ahead.
 * Stops when [onFrame] returns false.
 */
suspend fun runFrames(onFrame: (deltaMs: Long) -> Boolean) {
    var last = withFrameMillis { it }
    while (true) {
        val keepGoing = withFrameMillis { now ->
            val delta = (now - last).coerceIn(0L, MAX_FRAME_DELTA_MS)
            last = now
            onFrame(delta)
        }
        if (!keepGoing) return
    }
}

private const val MAX_FRAME_DELTA_MS = 64L

/** Wall time since the game was first composed, for the statistics. */
@Composable
fun rememberStartTime(): Long = remember { SystemClock.elapsedRealtime() }

fun elapsedSince(start: Long): Long = (SystemClock.elapsedRealtime() - start).coerceAtLeast(0)

/** Vibration is opt-in (setting "Vibration"); some people find it distracting, others motivating. */
class GameHaptics(private val feedback: HapticFeedback?) {
    fun good() {
        feedback?.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    fun bad() {
        feedback?.performHapticFeedback(HapticFeedbackType.Reject)
    }
}

@Composable
fun rememberHaptics(settings: GameSettings): GameHaptics {
    val haptic = LocalHapticFeedback.current
    return remember(haptic, settings.haptics) { GameHaptics(if (settings.haptics) haptic else null) }
}

/** Time bar that turns amber in the last fifth. [fraction] = remaining share 0..1. */
@Composable
fun TimerBar(fraction: Float, modifier: Modifier = Modifier, label: String? = null) {
    val feedback = LocalFeedbackColors.current
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "timer")
    val color = if (fraction < 0.2f) feedback.almost else MaterialTheme.colorScheme.primary
    LinearProgressIndicator(
        progress = { shown },
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .semantics { contentDescription = label ?: "Verbleibende Zeit" },
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        drawStopIndicator = {},
    )
}

/** Small status line above a game, e.g. "⏱ 42 s" left and "✓ 5" right. */
@Composable
fun GameStatusRow(left: String, right: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(left, style = MaterialTheme.typography.titleMedium)
        Text(right, style = MaterialTheme.typography.titleMedium)
    }
}

/** Shuffles so that the result differs from the input order (if that is possible at all). */
fun <T> List<T>.shuffledDifferently(random: Random): List<T> {
    if (size < 2 || toSet().size < 2) return this
    repeat(10) {
        val candidate = shuffled(random)
        if (candidate != this) return candidate
    }
    return drop(1) + first()
}

// ---------------------------------------------------------------------------------------------
// Sorting games (conveyor belt, falling blocks, baskets) share the same deck logic.
// ---------------------------------------------------------------------------------------------

data class SortResult(val entry: CategorizeEntry, val chosen: Int?) {
    val correct: Boolean get() = chosen == entry.category
}

/**
 * A deck of entries from one categorize set. Plain state holder without UI,
 * so the rules can be unit-tested.
 */
class SortDeck(val set: CategorizeSet, random: Random, limit: Int = DEFAULT_LIMIT) {
    val entries: List<CategorizeEntry> = set.items.shuffled(random).take(limit)
    val results = mutableStateListOf<SortResult>()

    val position: Int get() = results.size
    val current: CategorizeEntry? get() = entries.getOrNull(results.size)
    val finished: Boolean get() = results.size >= entries.size
    val correctCount: Int get() = results.count { it.correct }
    val categories: List<String> get() = set.categories

    /** Sorts the current entry into [chosen] (null = missed). Returns the result or null if the deck is done. */
    fun sort(chosen: Int?): SortResult? {
        val entry = current ?: return null
        val result = SortResult(entry, chosen)
        results += result
        return result
    }

    /** Marks all remaining entries as missed (e.g. game over). */
    fun abandonRest() {
        while (!finished) sort(null)
    }

    fun outcome(durationMs: Long, headline: String = defaultHeadline()): GameOutcome = GameOutcome(
        score = correctCount,
        maxScore = entries.size,
        durationMs = durationMs,
        headline = headline,
        review = results.map { r ->
            val target = set.categories.getOrElse(r.entry.category) { "?" }
            val answer = when {
                r.correct -> "„$target“"
                r.chosen == null -> "gehört zu „$target“ (nicht einsortiert)"
                else -> "gehört zu „$target“, nicht zu „${set.categories.getOrElse(r.chosen) { "?" }}“"
            }
            ReviewEntry(prompt = r.entry.text, answer = answer, explanation = r.entry.why, correct = r.correct)
        } + listOfNotNull(
            set.explanation.takeIf { it.isNotBlank() }?.let {
                ReviewEntry(prompt = set.title, answer = "Merksatz", explanation = it, correct = true)
            },
        ),
    )

    private fun defaultHeadline(): String = "$correctCount von ${entries.size} richtig einsortiert"

    companion object {
        const val DEFAULT_LIMIT = 10

        fun pick(content: GameContent, seed: Long, limit: Int = DEFAULT_LIMIT): SortDeck {
            val sets = (content as GameContent.Categorize).sets
            val random = Random(seed)
            return SortDeck(sets.random(random), random, limit)
        }
    }
}
