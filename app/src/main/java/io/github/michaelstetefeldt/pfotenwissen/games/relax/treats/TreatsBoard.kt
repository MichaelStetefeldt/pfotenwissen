package io.github.michaelstetefeldt.pfotenwissen.games.relax.treats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.PI
import kotlin.math.sin

/** A move on its way across the board; [back] when it is taken back. A new one cuts off the one before. */
internal class Motion(val move: TreatsMove, val back: Boolean = false)

/**
 * How far [motion] has come, from 0 to 1. Belongs above the layout: a turned phone builds the board anew, which must not
 * play the last move once more.
 */
@Composable
internal fun rememberProgress(motion: Motion?, reduceMotion: Boolean): State<Float> {
    val progress = remember(motion) { Animatable(if (motion == null || reduceMotion) 1f else 0f) }
    LaunchedEffect(progress) {
        if (progress.value < 1f) progress.animateTo(1f, tween(MOVE_MS, easing = LinearEasing))
    }
    return progress.asState()
}

private const val MOVE_MS = 260

/** The first part of a move is sliding, the rest lifts what has merged and brings the new number. */
private const val SLIDING = 120f / MOVE_MS

/** The board with its [numbers], a square as large as it may be. While [motion] runs, it shows how they get there. */
@Composable
internal fun TreatsBoard(numbers: List<Int>, motion: Motion?, progress: State<Float>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    // Room for every number there is, so that none is measured anew for each frame.
    val measurer = rememberTextMeasurer(cacheSize = TREATS.size)
    val look = remember(scheme, measurer) { TreatsLook(TreatsColors.of(scheme), measurer) }
    Canvas(modifier) {
        val grid = Grid(size.width)
        drawTray(look.colors, grid)
        // Only read here: a running move draws the board anew without composing it anew.
        val passed = progress.value
        if (motion == null || passed >= 1f) {
            numbers.forEachIndexed { field, number -> if (number > 0) drawBiscuit(look, number, grid.place(field), grid.side) }
        } else {
            drawMove(look, grid, motion.move, if (motion.back) 1f - passed else passed)
        }
    }
}

/** Where the fields lie on a board [width] pixels wide. */
private class Grid(val width: Float) {
    private val frame = width * 0.026f
    private val step = (width - 2 * frame) / TreatsState.SIZE
    private val gap = width * 0.014f
    val side = step - gap

    fun place(field: Int) = Offset(
        frame + gap / 2 + field % TreatsState.SIZE * step,
        frame + gap / 2 + field / TreatsState.SIZE * step,
    )
}

private fun DrawScope.drawTray(colors: TreatsColors, grid: Grid) {
    drawRoundRect(colors.tray, size = Size(grid.width, grid.width), cornerRadius = CornerRadius(grid.width * 0.06f))
    repeat(TreatsState.SIZE * TreatsState.SIZE) {
        drawRoundRect(colors.hollow, grid.place(it), Size(grid.side, grid.side), CornerRadius(grid.side * 0.2f))
    }
}

/** The board while [move] is under way: [passed] is 0 before it and 1 when everything lies in its new place. */
private fun DrawScope.drawMove(look: TreatsLook, grid: Grid, move: TreatsMove, passed: Float) {
    if (passed < SLIDING) {
        val way = FastOutSlowInEasing.transform(passed / SLIDING)
        // Those in front come last: what merges with them slides under them.
        move.slides.asReversed().forEach { drawBiscuit(look, it.number, lerp(grid.place(it.from), grid.place(it.to), way), grid.side) }
        return
    }
    val settled = (passed - SLIDING) / (1f - SLIDING)
    val numbers = move.after.numbers
    fun draw(field: Int, scale: Float = 1f) {
        val place = grid.place(field)
        scale(scale, pivot = place + Offset(grid.side, grid.side) / 2f) { drawBiscuit(look, numbers[field], place, grid.side) }
    }
    numbers.indices.filter { numbers[it] > 0 && it != move.dealt && it !in move.merged }.forEach { draw(it) }
    drawContext.canvas.saveLayer(Rect(grid.place(move.dealt), Size(grid.side, grid.side)), Paint().apply { alpha = settled })
    draw(move.dealt, scale = 0.7f + 0.3f * settled)
    drawContext.canvas.restore()
    move.merged.forEach { draw(it, scale = 1f + 0.1f * sin(PI * settled).toFloat()) }
}
