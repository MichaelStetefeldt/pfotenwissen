package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor

/** A lawn and a brown dog: the theme has no colours for them. */
internal class GardenColors(
    val lawn: Color,
    val lawnCheck: Color,
    val coat: Color,
    /** Along his spine, only a shade darker: it makes him round instead of flat. */
    val back: Color,
    val ears: Color,
    val face: Color,
    val glint: Color,
    /** Unlike lawn and coat: otherwise it looks like a gap behind his head. */
    val collar: Color,
    val bone: Color,
    val boneEdge: Color,
) {
    companion object {
        val light = GardenColors(
            lawn = Color(0xFFDFEBCF),
            lawnCheck = Color(0xFFD8E6C6),
            coat = Color(0xFFA65D2C),
            back = Color(0xFF955023),
            ears = Color(0xFF6B3413),
            face = Color(0xFF2A1608),
            glint = Color(0xFFFFFFFF),
            collar = Color(0xFF3F5A9C),
            bone = Color(0xFFFFFBF2),
            boneEdge = Color(0xFF80552F),
        )
        val dark = GardenColors(
            lawn = Color(0xFF2A3825),
            lawnCheck = Color(0xFF2F3E2A),
            coat = Color(0xFFE3A46E),
            back = Color(0xFFD4945C),
            ears = Color(0xFFB87342),
            face = Color(0xFF1B0F07),
            glint = Color(0xFFFFFFFF),
            collar = Color(0xFF4A66B8),
            bone = Color(0xFFF4E9D8),
            boneEdge = Color(0xFF8A6A4C),
        )
    }
}

/** The garden after a step, and where his tail has just been, so that he can glide. */
internal data class Pose(
    val garden: Garden,
    /** The fields his tail left last, the newest first. */
    val trail: List<Cell> = emptyList(),
    /** The step made him longer: then the tip of his tail stayed where it was. */
    val grew: Boolean = false,
) {
    fun after(next: Garden): Pose {
        val longer = next.length > garden.length
        return Pose(next, if (longer) trail else (listOf(garden.body.last()) + trail).take(Track.BEHIND), longer)
    }
}

/**
 * The line he lies on, in px, with round corners. He moves along it like a train on its rails: a step adds a piece in front
 * and changes nothing behind. So it is built once for a step and not for every frame.
 *
 * It runs on beyond the edge of the garden instead of coming in again; moved by each of [copies] it covers all of him.
 */
internal class Track(pose: Pose, val cell: Float) {
    private val measure = PathMeasure()
    private val headStep: Float
    private val tailStep: Float
    private val bodyLength: Float
    val copies: List<Offset>

    init {
        val body = pose.garden.body
        val known = (pose.trail.reversed() + body.reversed()).zipWithNext { from, to -> from.wayTo(to) }
        // Where his tail came from is not stored: after loading he came straight on.
        val ways = List(BEHIND + body.size - 1 - known.size) { known.first() } + known
        val centers = ways.asReversed().runningFold(Offset(pose.garden.head.x + 0.5f, pose.garden.head.y + 0.5f) * cell) { at, way -> at - way.px() }.asReversed()

        val line = Path()
        line.moveTo(centers.first().x, centers.first().y)
        val steps = FloatArray(centers.size - 1) { 1f }
        for (i in 1 until centers.lastIndex) {
            val from = ways[i - 1].px() * BEND
            val to = ways[i].px() * BEND
            if (from == to) continue
            val start = centers[i] - from
            val end = centers[i] + to
            val pull = 0.5523f
            line.lineTo(start.x, start.y)
            line.cubicTo(start.x + from.x * pull, start.y + from.y * pull, end.x - to.x * pull, end.y - to.y * pull, end.x, end.y)
            steps[i] = 1 - 2 * BEND + BEND * PI.toFloat() / 2
        }
        val neck = centers.last() - ways.last().px() * BEND
        line.lineTo(neck.x, neck.y)
        measure.setPath(line, forceClosed = false)

        headStep = steps[centers.lastIndex - 1] * cell
        tailStep = if (pose.grew) 0f else steps[BEHIND - 1] * cell
        bodyLength = steps.drop(BEHIND).sum() * cell
        val side = cell * Garden.SIZE
        copies = centers.map { Offset(floor(it.x / side), floor(it.y / side)) }.distinct().map { it * -side }
    }

    private fun Direction.px() = Offset(dx * cell, dy * cell)

    /** Where his neck is, [lag] steps behind its place. */
    fun neck(lag: Float): Float = measure.length - lag * headStep

    /** Where the tip of his tail is. */
    fun tail(lag: Float): Float = measure.length - bodyLength - lag * tailStep

    fun part(from: Float, to: Float, into: Path) {
        into.rewind()
        measure.getSegment(from, to, into, startWithMoveTo = true)
    }

    /** A part that gets wider: [thin] to each side at [from], [thick] at [to]. */
    fun taper(from: Float, to: Float, thin: Float, thick: Float, into: Path) {
        into.rewind()
        // Along one side and back along the other.
        for (i in 0..2 * TAPER + 1) {
            val there = i <= TAPER
            val share = (if (there) i else 2 * TAPER + 1 - i) / TAPER.toFloat()
            val at = from + (to - from) * share
            val ahead = direction(at)
            val aside = Offset(-ahead.y, ahead.x) * (thin + (thick - thin) * share)
            val edge = if (there) position(at) + aside else position(at) - aside
            if (i == 0) into.moveTo(edge.x, edge.y) else into.lineTo(edge.x, edge.y)
        }
        into.close()
    }

    fun position(at: Float): Offset = measure.getPosition(at)

    fun direction(at: Float): Offset = measure.getTangent(at)

    companion object {
        /** So many fields behind his tail belong to the line: he may be one step back, and that field may be a corner. */
        const val BEHIND = 2

        /** Radius of the corners in fields. So far before the middle of a field his neck stands: there it is still open where he goes next. */
        const val BEND = 0.4f

        private const val TAPER = 6
    }
}

private const val TAIL_TIP = 0.045f

/** Draws the garden and keeps the shapes for it. Sizes are in fields. */
internal class GardenPainter(private val colors: GardenColors) {
    private val torso = Path()
    private val tail = Path()

    /** The left one; the right one is its mirror image. */
    private val ear = Path().apply {
        moveTo(0.27f, -0.21f)
        cubicTo(0.20f, -0.36f, 0.06f, -0.47f, -0.08f, -0.49f)
        cubicTo(-0.20f, -0.50f, -0.24f, -0.38f, -0.14f, -0.31f)
        cubicTo(-0.04f, -0.25f, 0.12f, -0.16f, 0.27f, -0.21f)
        close()
    }

    /** From above, looking to the right, with the neck at the origin. */
    private val head = Path().apply {
        moveTo(-0.02f, -0.25f)
        cubicTo(0.12f, -0.36f, 0.36f, -0.33f, 0.48f, -0.18f)
        cubicTo(0.56f, -0.14f, 0.68f, -0.13f, 0.78f, -0.12f)
        cubicTo(0.93f, -0.10f, 0.93f, 0.10f, 0.78f, 0.12f)
        cubicTo(0.68f, 0.13f, 0.56f, 0.14f, 0.48f, 0.18f)
        cubicTo(0.36f, 0.33f, 0.12f, 0.36f, -0.02f, 0.25f)
        close()
    }

    fun DrawScope.drawLawn() {
        val cell = size.width / Garden.SIZE
        drawRect(colors.lawn)
        for (y in 0 until Garden.SIZE) {
            for (x in (y % 2) until Garden.SIZE step 2) drawRect(colors.lawnCheck, Offset(x * cell, y * cell), Size(cell, cell))
        }
    }

    fun DrawScope.drawTreat(at: Cell) {
        val cell = size.width / Garden.SIZE
        withTransform({
            translate((at.x + 0.5f) * cell, (at.y + 0.5f) * cell)
            rotate(-35f, Offset.Zero)
            scale(cell, cell, Offset.Zero)
        }) {
            bone(colors.boneEdge, 0.055f)
            bone(colors.bone, 0f)
        }
    }

    private fun DrawScope.bone(color: Color, edge: Float) {
        drawLine(color, Offset(-0.2f, 0f), Offset(0.2f, 0f), strokeWidth = 0.16f + 2 * edge)
        for (x in listOf(-0.24f, 0.24f)) for (y in listOf(-0.085f, 0.085f)) drawCircle(color, 0.115f + edge, Offset(x, y))
    }

    fun DrawScope.drawDachshund(track: Track, pose: Pose, lag: Float) {
        val asleep = pose.garden.end == Garden.End.CURLED_UP && lag == 0f
        val cell = track.cell
        val neckAt = track.neck(lag)
        val tailAt = track.tail(lag)
        val rumpAt = tailAt + 0.72f * cell
        track.part(rumpAt, neckAt, torso)
        track.taper(tailAt, rumpAt, TAIL_TIP * cell, 0.15f * cell, tail)
        // His paws take turns: one field left, the next one right.
        val swing = (if ((pose.garden.head.x + pose.garden.head.y) % 2 == 0) 0.07f else -0.07f) * cos(PI.toFloat() * lag)
        for (copy in track.copies) {
            translate(copy.x, copy.y) {
                drawPath(tail, colors.coat)
                drawCircle(colors.coat, TAIL_TIP * cell, track.position(tailAt))
                drawPaws(track, neckAt - 0.36f * cell, swing)
                drawPaws(track, rumpAt + 0.06f * cell, -swing)
                drawPath(torso, colors.coat, style = Stroke(0.60f * cell, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(torso, colors.back, style = Stroke(0.26f * cell, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCollar(track, neckAt - 0.08f * cell)
                drawHead(track, neckAt, asleep)
            }
        }
    }

    private fun DrawScope.drawPaws(track: Track, at: Float, swing: Float) {
        val middle = track.position(at)
        val ahead = track.direction(at) * track.cell
        val aside = Offset(-ahead.y, ahead.x) * 0.33f
        drawLine(colors.ears, middle - aside - ahead * swing, middle + aside + ahead * swing, strokeWidth = 0.2f * track.cell, cap = StrokeCap.Round)
    }

    private fun DrawScope.drawCollar(track: Track, at: Float) {
        val middle = track.position(at)
        val ahead = track.direction(at) * track.cell
        val aside = Offset(-ahead.y, ahead.x) * 0.29f
        drawLine(colors.collar, middle - aside, middle + aside, strokeWidth = 0.12f * track.cell)
    }

    private fun DrawScope.drawHead(track: Track, at: Float, asleep: Boolean) {
        val neck = track.position(at)
        val ahead = track.direction(at)
        withTransform({
            translate(neck.x, neck.y)
            rotate(atan2(ahead.y, ahead.x) * 180f / PI.toFloat(), Offset.Zero)
            scale(track.cell, track.cell, Offset.Zero)
        }) {
            drawPath(head, colors.coat)
            for (side in listOf(-1f, 1f)) {
                scale(1f, -side, Offset.Zero) { drawPath(ear, colors.ears) }
                if (asleep) {
                    // Closed lids curve towards his nose: straight strokes look angry.
                    val corner = Offset(0.355f, 0.135f * side - 0.055f)
                    drawArc(colors.face, -90f, 180f, false, corner, Size(0.09f, 0.11f), style = Stroke(0.036f, cap = StrokeCap.Round))
                } else {
                    drawCircle(colors.face, 0.052f, Offset(0.41f, 0.13f * side))
                    drawCircle(colors.glint, 0.019f, Offset(0.425f, 0.13f * side - 0.015f))
                }
            }
            drawOval(colors.face, Offset(0.79f, -0.08f), Size(0.13f, 0.16f))
        }
    }
}
