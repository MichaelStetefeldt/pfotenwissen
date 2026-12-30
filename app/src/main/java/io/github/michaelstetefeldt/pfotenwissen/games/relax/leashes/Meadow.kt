package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where the spots are on a meadow of this [size]: every [dog] sits on it entirely, a little away from the edge. */
internal class MeadowScale(size: Size, val dog: Float, margin: Float, touch: Float) {
    private val edge = dog / 2 + margin
    private val stretchX = (size.width - 2 * edge).coerceAtLeast(1f) / Spot.MAX
    private val stretchY = (size.height - 2 * edge).coerceAtLeast(1f) / Spot.MAX

    /** [touch] pixels as a gap. Capped, so that even on the smallest meadow all dogs find a place. */
    val gap = Gap((touch / stretchX).roundToInt().coerceIn(1, MAX_GAP), (touch / stretchY).roundToInt().coerceIn(1, MAX_GAP))

    fun toScreen(spot: Spot) = Offset(edge + spot.x * stretchX, edge + spot.y * stretchY)

    fun toSpot(at: Offset) = Spot(((at.x - edge) / stretchX).roundToInt(), ((at.y - edge) / stretchY).roundToInt()).coerceInside()

    companion object {
        const val MAX_GAP = 1_200
    }
}

private class MeadowColors(val grass: Color, val blades: Color, val rim: Color)

private val DayMeadow = MeadowColors(grass = Color(0xFFDCE8CF), blades = Color(0xFFB9CFA6), rim = Color.White)
private val NightMeadow = MeadowColors(grass = Color(0xFF26301F), blades = Color(0xFF3E4D33), rim = Color(0xFFF3E6D8))

/** The meadow with the dogs on their leashes. Drag a dog, or tap it and then its new place. */
@Composable
internal fun Meadow(play: LeashesPlay, calm: Boolean, onImprove: (Int) -> Unit) {
    // Left stays left, whatever the language of the phone.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val width = min(maxWidth, MAX_WIDTH)
            val height = min(maxHeight, MAX_HEIGHT)
            // Many dogs on a small meadow are a little smaller, so that there is still some meadow between them.
            val dogSize = (min(width, height) * 2 / play.dogs.count()).coerceIn(MIN_DOG, MAX_DOG)
            val density = LocalDensity.current
            val scale = remember(width, height, dogSize, density) {
                with(density) { MeadowScale(Size(width.toPx(), height.toPx()), dogSize.toPx(), EDGE.toPx(), TOUCH_GAP.toPx()) }
            }
            SideEffect {
                play.gap = scale.gap
                play.calm = calm
            }

            val colors = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) NightMeadow else DayMeadow
            val happy = !play.open && play.glide == null
            val joy = remember { Animatable(0f) }
            LaunchedEffect(happy) { if (happy && !calm) joy.animateTo(1f, tween(JOY_MS, easing = LinearEasing)) }

            Box(
                Modifier
                    .size(width, height)
                    .grass(colors)
                    .semantics { isTraversalGroup = true }
                    .leadDogs(play, scale),
            ) {
                Leashes(play, scale, happy)
                play.hint?.let { HintRing(it, play, scale, dogSize, colors) }
                for (dog in play.dogs) Dog(dog, play, scale, dogSize, colors, happy, calm, onImprove) { joy.value }
            }
        }
    }
}

/**
 * The gestures of the whole meadow: the finger need not hit a dog exactly, and two dogs side by side do not hide each
 * other. There is no time limit for a tap.
 */
private fun Modifier.leadDogs(play: LeashesPlay, scale: MeadowScale): Modifier = pointerInput(play, scale) {
    val reach = REACH.toPx()

    fun tap(at: Offset, dog: Int?) {
        val ring = play.hint?.let { (scale.toScreen(it.spot) - at).getDistance() } ?: Float.MAX_VALUE
        val toDog = dog?.let { (scale.toScreen(play.shown(it)) - at).getDistance() } ?: reach
        when {
            ring <= toDog -> play.follow()
            dog != null -> play.tap(dog)
            else -> play.send(scale.toSpot(at))
        }
    }

    awaitEachGesture {
        val down = awaitFirstDown()
        val dog = play.dogs.minBy { (scale.toScreen(play.shown(it)) - down.position).getDistance() }
            .takeIf { (scale.toScreen(play.shown(it)) - down.position).getDistance() <= reach }
        // The dog keeps its distance to the finger instead of jumping under it.
        val grip = if (dog == null) Offset.Zero else scale.toScreen(play.shown(dog)) - down.position
        var leading = false
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (change == null || change.isConsumed) break
                val way = (change.position - down.position).getDistance()
                if (!change.pressed) {
                    change.consume()
                    if (leading) play.drop() else if (way <= reach) tap(change.position, dog)
                    break
                }
                if (dog != null && !leading && way > viewConfiguration.touchSlop) {
                    leading = true
                    play.lift(dog)
                }
                if (leading) {
                    change.consume()
                    play.lead(scale.toSpot(change.position + grip))
                }
            }
        } finally {
            play.release()
        }
    }
}

@Composable
private fun BoxScope.Leashes(play: LeashesPlay, scale: MeadowScale, happy: Boolean) {
    val feedback = LocalFeedbackColors.current
    val calmColor = MaterialTheme.colorScheme.tertiary
    val leashes = play.state.puzzle.leashes
    // Speaks for the meadow: on the box that holds the dogs the words would be missing from the order TalkBack reads in.
    Canvas(Modifier.matchParentSize(), "Wiese mit 9 Reihen und 9 Spalten. Die Hunde verschiebst du über ihre Aktionen.") {
        val lying = play.lying
        val ends = play.dogs.map { scale.toScreen(play.shown(it)) }
        val dashes = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 9.dp.toPx()))
        val inHand = play.held ?: play.chosen
        fun ofInterest(leash: Leash) = inHand != null && leash.holds(inHand)
        // Those of the dog in hand lie on top.
        for (i in leashes.indices.sortedBy { ofInterest(leashes[it]) }) {
            val leash = leashes[i]
            val crossed = lying.crossed[i]
            drawLine(
                color = if (happy) feedback.good else if (crossed) feedback.almost else calmColor,
                start = ends[leash.a],
                end = ends[leash.b],
                strokeWidth = (if (ofInterest(leash)) 5.dp else 3.5.dp).toPx(),
                cap = StrokeCap.Round,
                pathEffect = if (crossed) dashes else null,
            )
        }
    }
}

@Composable
private fun Dog(
    dog: Int,
    play: LeashesPlay,
    scale: MeadowScale,
    size: Dp,
    colors: MeadowColors,
    happy: Boolean,
    calm: Boolean,
    onImprove: (Int) -> Unit,
    joy: () -> Float,
) {
    val look = DogLook.of(dog)
    val held = play.held == dog
    val chosen = play.chosen == dog
    val growth by animateFloatAsState(if (held) 1.2f else 1f, if (calm) snap() else tween(120), label = "growth")
    val ring = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .offset { (scale.toScreen(play.shown(dog)) - Offset(scale.dog / 2, scale.dog / 2)).round() }
            .zIndex(if (held) 2f else if (chosen) 1f else 0f)
            .size(size)
            // A dog at the edge of the screen can be dragged away without leaving the game. Android grants that for 200 dp
            // per edge: enough for the dogs that sit there, not for the whole meadow.
            .systemGestureExclusion()
            .dogSemantics(dog, look, play, onImprove)
            .graphicsLayer {
                scaleX = growth
                scaleY = growth
                translationY = -hop(joy(), dog) * 7.dp.toPx()
            }
            .drawBehind {
                if (chosen) {
                    drawCircle(colors.rim, radius = scale.dog / 2 + 4.dp.toPx())
                    drawCircle(ring, radius = scale.dog / 2 + 4.dp.toPx(), style = Stroke(3.dp.toPx()))
                }
                with(look) { draw(happy, colors.rim) }
            },
    )
}

/** Two little hops while [joy] goes from 0 to 1, not all dogs at once; at the end everyone sits again. */
private fun hop(joy: Float, dog: Int): Float {
    val own = (joy * 1.25f - dog % 3 * 0.125f).coerceIn(0f, 1f)
    return abs(sin(own * 2 * PI.toFloat())) * (1 - own / 2)
}

/** Every dog is an element of its own at its place, in the order of the numbers wherever they sit. */
private fun Modifier.dogSemantics(dog: Int, look: DogLook, play: LeashesPlay, onImprove: (Int) -> Unit): Modifier {
    val state = play.state
    val leashes = leashWords(dog, state)
    val chosen = play.chosen == dog
    return semantics {
        traversalIndex = dog + 1f
        contentDescription = "${LeashesPlay.name(dog)}, ${look.words}, $leashes"
        // Read out again after every shift: the way to tell that something has happened. TalkBack reads this instead of
        // "selected", so it has to be in it.
        stateDescription = (if (chosen) "ausgewählt, " else "") + LeashesPlay.place(state.spots[dog])
        selected = chosen
        if (state.solved) return@semantics
        onClick(label = if (chosen) "Abwählen" else "Auswählen") {
            play.tap(dog)
            true
        }
        customActions = Direction.entries.map { direction -> action("${direction.label} schieben") { play.shift(dog, direction) } } +
            action("An eine bessere Stelle setzen") { onImprove(dog) }
    }
}

private fun action(label: String, act: () -> Unit) = CustomAccessibilityAction(label) {
    act()
    true
}

/**
 * Where the leashes of [dog] lead, e.g. "gekreuzte Leinen zu Hund 2 und 5, freie zu Hund 1". The eye sees at a glance who
 * belongs together. Without that nobody could know which way to move a dog.
 */
internal fun leashWords(dog: Int, state: LeashesState): String {
    val leashes = state.puzzle.leashes
    val (crossed, free) = leashes.indices.filter { leashes[it].holds(dog) }.partition { state.tangle.crossed[it] }

    fun noun(own: List<Int>) = if (own.size == 1) "Leine" else "Leinen"
    fun to(own: List<Int>): String {
        val numbers = own.map { leashes[it].otherEnd(dog) + 1 }.sorted()
        return "zu Hund " + if (numbers.size == 1) "${numbers[0]}" else "${numbers.dropLast(1).joinToString()} und ${numbers.last()}"
    }
    return when {
        crossed.isEmpty() -> "freie ${noun(free)} ${to(free)}"
        free.isEmpty() -> "gekreuzte ${noun(crossed)} ${to(crossed)}"
        else -> "gekreuzte ${noun(crossed)} ${to(crossed)}, freie ${to(free)}"
    }
}

/**
 * Where the dog of the hint could sit: a ring with its picture. A tap sends it there. The picture must not be an element of
 * its own: what contains others is missing from the order TalkBack reads in.
 */
@Composable
private fun HintRing(hint: Hint, play: LeashesPlay, scale: MeadowScale, dogSize: Dp, colors: MeadowColors) {
    val color = MaterialTheme.colorScheme.primary
    val size = dogSize + EDGE * 2
    Box(
        Modifier
            .offset { (scale.toScreen(hint.spot) - Offset(size.toPx() / 2, size.toPx() / 2)).round() }
            // Above the heads around it: the goal has to be seen as a whole.
            .zIndex(0.5f)
            .size(size)
            .semantics {
                traversalIndex = hint.dog + 1.5f
                contentDescription = "Neuer Platz für ${LeashesPlay.name(hint.dog)}, ${LeashesPlay.place(hint.spot)}"
                role = Role.Button
                onClick(label = "${LeashesPlay.name(hint.dog)} hierher setzen") {
                    play.follow()
                    true
                }
            }
            .drawBehind {
                drawCircle(colors.rim.copy(alpha = 0.5f))
                drawCircle(color, radius = this.size.minDimension / 2 - 1.5.dp.toPx(), style = Stroke(3.dp.toPx()))
            }
            .padding(EDGE)
            .alpha(0.45f)
            .drawBehind { with(DogLook.of(hint.dog)) { draw(happy = false, colors.rim) } },
    )
}

/** Quiet ground: tufts of grass, always in the same places, so that nothing on it looks like news. */
private fun Modifier.grass(colors: MeadowColors): Modifier = drawWithCache {
    val tufts = Path()
    val random = StableRandom(1)
    val cell = 76.dp.toPx()
    val blade = 7.dp.toPx()
    for (row in 0 until (size.height / cell).toInt() + 1) for (column in 0 until (size.width / cell).toInt() + 1) {
        val x = (column + 0.2f + random.nextInt(60) / 100f) * cell
        val y = (row + 0.2f + random.nextInt(60) / 100f) * cell
        if (x > size.width - blade * 2 || y > size.height - blade) continue
        tufts.moveTo(x, y)
        tufts.relativeQuadraticTo(-blade * 0.1f, -blade * 0.6f, -blade * 0.7f, -blade * 0.9f)
        tufts.moveTo(x, y)
        tufts.relativeLineTo(0f, -blade * 1.3f)
        tufts.moveTo(x, y)
        tufts.relativeQuadraticTo(blade * 0.1f, -blade * 0.6f, blade * 0.7f, -blade * 0.9f)
    }
    val stroke = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
    val corner = CornerRadius(24.dp.toPx())
    onDrawBehind {
        drawRoundRect(colors.grass, cornerRadius = corner)
        drawPath(tufts, colors.blades, style = stroke)
    }
}

/** A finger is this inexact. */
private val REACH = 28.dp

/** More than half of a dog must stay free of the next one. */
private val TOUCH_GAP = 24.dp

/** Room for the ring around a dog. */
private val EDGE = 6.dp
private val MIN_DOG = 36.dp
private val MAX_DOG = 44.dp

/** On a tablet a larger meadow would only make the ways longer. */
private val MAX_WIDTH = 640.dp
private val MAX_HEIGHT = 760.dp
private const val JOY_MS = 850
