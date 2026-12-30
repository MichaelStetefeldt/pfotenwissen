package io.github.michaelstetefeldt.pfotenwissen.games.relax

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.max
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max

// What several games "Zum Abschalten" share: random numbers, directions, swiping, arrow buttons and the layout.

/**
 * Random numbers that are the same for a seed in every version of the app, which Kotlin's own Random does not promise.
 * SplitMix64 by Sebastiano Vigna (public domain): https://prng.di.unimi.it/splitmix64.c
 */
class StableRandom(seed: Long) {
    private var state = seed

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** From 0 until [bound], each number equally likely. */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive: $bound" }
        while (true) {
            val bits = nextLong() ushr 1
            val value = bits % bound
            // Drops the incomplete last stretch, which would favour the small numbers.
            if (bits - value + (bound - 1) >= 0) return value.toInt()
        }
    }

    fun <T> shuffled(items: List<T>): List<T> {
        val result = items.toMutableList()
        for (i in result.lastIndex downTo 1) {
            val j = nextInt(i + 1)
            result[i] = result[j].also { result[j] = result[i] }
        }
        return result
    }
}

/** [dy] grows downwards, as on the screen. */
enum class Direction(val dx: Int, val dy: Int, val label: String) {
    UP(0, -1, "Nach oben"),
    RIGHT(1, 0, "Nach rechts"),
    DOWN(0, 1, "Nach unten"),
    LEFT(-1, 0, "Nach links");

    val opposite: Direction get() = entries[(ordinal + 2) % entries.size]

    companion object {
        /** The main direction of a movement. */
        fun of(way: Offset): Direction = when {
            abs(way.x) > abs(way.y) -> if (way.x > 0) RIGHT else LEFT
            way.y > 0 -> DOWN
            else -> UP
        }
    }
}

/**
 * Calls [onSwipe] for a swipe that starts on this element. One gesture is one swipe; with [repeating] every further
 * stretch counts again, so that a finger can lead around corners without being lifted.
 * Not for elements inside something that scrolls.
 */
fun Modifier.onSwipe(repeating: Boolean = false, onSwipe: (Direction) -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(onSwipe)
    // A swipe that starts at the edge of the screen shall move something instead of leaving the game. Android grants that
    // for 200 dp per edge only, on a taller board it still leaves - the game stays stored.
    systemGestureExclusion().pointerInput(repeating) {
        val stretch = SWIPE_STRETCH.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var from = down.position
            var swiped = false
            do {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                val way = change.position - from
                if ((repeating || !swiped) && max(abs(way.x), abs(way.y)) >= stretch) {
                    swiped = true
                    from = change.position
                    latest(Direction.of(way))
                }
                if (swiped) change.consume()
            } while (change.pressed)
        }
    }
}

private val SWIPE_STRETCH = 32.dp

/**
 * Arrow buttons arranged like on a keyboard: for everyone who does not want to swipe or cannot, and for TalkBack.
 * With [repeating] a button that is held down keeps firing, calmly.
 */
@Composable
fun DirectionPad(onPress: (Direction) -> Unit, modifier: Modifier = Modifier, repeating: Boolean = false) {
    // Left stays left, whatever the language of the phone.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DirectionButton(Direction.UP, onPress, repeating)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Direction.LEFT, Direction.DOWN, Direction.RIGHT).forEach { DirectionButton(it, onPress, repeating) }
            }
        }
    }
}

@Composable
private fun DirectionButton(direction: Direction, onPress: (Direction) -> Unit, repeating: Boolean) {
    val latest by rememberUpdatedState(onPress)
    val interactions = remember { MutableInteractionSource() }
    val held by interactions.collectIsPressedAsState()
    // Set while a held button fires: letting go of it is no further press.
    var fired by remember { mutableStateOf(false) }
    if (repeating) {
        LaunchedEffect(held) {
            if (held) {
                delay(HOLD_BEFORE_REPEAT_MS)
                while (held) { // read again: the finger may be up already
                    fired = true
                    latest(direction)
                    delay(REPEAT_EVERY_MS)
                }
            } else if (fired) {
                // The click of the same release comes first. Without one (finger drawn away) the next press counts again.
                delay(HOLD_BEFORE_REPEAT_MS / 4)
                fired = false
            }
        }
    }
    FilledTonalIconButton(
        onClick = { if (fired) fired = false else latest(direction) },
        modifier = Modifier.size(56.dp),
        interactionSource = interactions,
    ) {
        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = direction.label, modifier = Modifier.size(32.dp).rotate(90f * direction.ordinal))
    }
}

private const val HOLD_BEFORE_REPEAT_MS = 400L
private const val REPEAT_EVERY_MS = 220L

/**
 * The play area: [status] and [controls] above and below the board, on a wide screen both beside it. The board gets what is
 * left (centered in it), and never less than about half: with a large font or on a small screen the controls scroll.
 * On the smallest screens only a [DirectionPad] fits below the board, so put what matters before or beside it.
 *
 * A rotated screen builds the parts anew, so what the game remembers belongs above this layout, not into [board].
 */
@Composable
fun RelaxLayout(
    status: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    board: @Composable BoxScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        val height = maxHeight
        if (maxWidth > maxHeight) {
            val side = (maxWidth * 0.4f).coerceIn(PAD_WIDTH, 320.dp)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center, content = board)
                Box(Modifier.width(side).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.fillMaxWidth().scrollIfNeeded(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        status()
                        controls()
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.fillMaxWidth().heightIn(max = height * 0.2f).scrollIfNeeded()) { status() }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center, content = board)
                Column(
                    Modifier.fillMaxWidth().heightIn(max = max(height * 0.33f, PAD_HEIGHT)).scrollIfNeeded(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { controls() }
            }
        }
    }
}

/** The arrow buttons and the gaps between them ([DirectionPad]). */
private val PAD_WIDTH = 184.dp
private val PAD_HEIGHT = 120.dp

/** Scrolls only what does not fit: otherwise a trembling finger on a held arrow would count as scrolling and end the press. */
@Composable
private fun Modifier.scrollIfNeeded(): Modifier {
    val scroll = rememberScrollState()
    return verticalScroll(scroll, enabled = scroll.maxValue > 0)
}
