package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer

/** The figures are drawn on a grid of this size and scaled to the field. */
private const val GRID = 48f

/** What differs between the themes. The numbers have a contrast of at least 4.5:1 to the ground, a pile one of 3:1. */
@Immutable
internal class MeadowColors(
    /** Between the fields. */
    val soil: Color,
    /** Of an open field. */
    val ground: Color,
    val pile: Color,
    val pileLine: Color,
    val pileShine: Color,
    /** For 1 to 8. */
    val numbers: List<Color>,
)

private fun lightMeadow(scheme: ColorScheme) = MeadowColors(
    soil = scheme.surfaceContainerHighest,
    ground = scheme.surfaceContainerLowest,
    pile = Color(0xFF8A5733),
    pileLine = Color(0xFF4A2B16),
    pileShine = Color(0xFFB98358),
    numbers = listOf(0xFF1F5FAE, 0xFF2B6E2F, 0xFFA84300, 0xFF6B3FA0, 0xFFA0185A, 0xFF00696F, 0xFF5A4632, 0xFF2A211C).map(::Color),
)

private fun darkMeadow(scheme: ColorScheme) = MeadowColors(
    soil = scheme.surfaceContainerLow,
    ground = scheme.surfaceContainerHigh,
    pile = Color(0xFFA8703F),
    pileLine = Color(0xFF24140A),
    pileShine = Color(0xFFD3A070),
    numbers = listOf(0xFF9CC4FF, 0xFF8BD68F, 0xFFFFB68F, 0xFFD3B8FF, 0xFFFF9FC6, 0xFF73D9E0, 0xFFDEC4AC, 0xFFF5E9E1).map(::Color),
)

/** Two greens that take turns. In both themes each has a contrast of at least 3:1 to the soil and to an open field. */
private val Grass = listOf(Color(0xFF5D8D45), Color(0xFF52803D))
private val GrassShade = Color(0xFF3F6630)
private val LightBlades = Color(0xFF7FAD65)

private val BagColor = Color(0xFFB4C5FF)
private val BagShade = Color(0xFF8CA3EC)
private val BagLine = Color(0xFF17244A)

/** A tuft of grass: where on the field, how large, and whether in the lighter green. */
private class Tuft(val x: Float, val y: Float, val size: Float, val light: Boolean = false)

/** Most fields are plain grass. What grows on a field says nothing about what lies under it. */
private val Tufts: List<List<Tuft>> = listOf(
    listOf(Tuft(15f, 33f, 1f), Tuft(33f, 22f, 0.8f, light = true)),
    emptyList(),
    listOf(Tuft(30f, 34f, 1f)),
    emptyList(),
    emptyList(),
    listOf(Tuft(16f, 24f, 0.85f, light = true), Tuft(34f, 35f, 1f)),
    emptyList(),
    listOf(Tuft(24f, 30f, 1.05f)),
    emptyList(),
    emptyList(),
    emptyList(),
)

/**
 * Draws single fields. Paths and numbers are made once here and shared by all fields; [numbers] are already laid out in the
 * right size for the field, whatever font size the phone is set to.
 */
@Immutable
internal class MeadowArt(val colors: MeadowColors, private val numbers: List<TextLayoutResult>) {
    private val blades = path("M-1 0C-2-4-4-7-7-9M0 0C0-5 .5-9 1.5-13M1 0C2-4 4.5-6.5 8-8")
    private val bag = path("M20 18.5C12.5 22 8.5 28 9 34C9.4 40 15 42.5 24 42.5C33 42.5 38.6 40 39 34C39.5 28 35.5 22 28 18.5Z")
    private val bagKnot = path(
        "M22.5 17C17 16.5 11.5 12 12.5 7.5C17.5 6 22.5 10 24 15.5C25.5 10 30.5 6 35.5 7.5C36.5 12 31 16.5 25.5 17Z",
    )
    private val bagShade = path("M33.8 24.5C37 29 37 36 33 38.8C30 40.6 24 41 20 40.6C30 39 34.5 34 33.8 24.5Z")
    private val bagShine = path("M14.5 32C14.5 28.5 16 25.8 18.5 24")
    private val pile = path(
        "M24.5 8C27.5 9.5 30.5 13 29.5 17C34 18 36 21.5 34.5 25.3C39.5 26.5 42 30.5 40.6 34.6C39.2 38.6 34 40 24 40" +
            "C14 40 8.8 38.6 7.4 34.6C6 30.5 8.5 26.5 13.5 25.3C12 21 14.5 17.5 19.5 16.8C24 16 25.5 12.5 24.5 8Z",
    )
    private val pileFolds = path("M29.5 17C27.5 19.5 24 20.6 20.5 20.6M34.5 25.3C31.5 28.6 25.5 30 19.5 29.8")
    private val pileShine = path("M12 33.5C12 31.5 13 30.3 14.8 29.7")
    private val sole = path(
        "M0-17C6-17 8.5-12 8-6C7.6-1.5 5.5 1.5 5 4.5L-5 4.5C-5.5 1.5-7.6-1.5-8-6C-8.5-12-6-17 0-17Z" +
            "M-5.2 7.5L5.2 7.5C6 11 5.2 16.5 0 16.5C-5.2 16.5-6 11-5.2 7.5Z",
    )
    private val tread = path("M-4.5-11.5H4.5M-5.2-7H5.2M-4.6-2.5H4.6M-2.8 11.8H2.8")

    private val line = Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val thickLine = Stroke(2.4f, cap = StrokeCap.Round)

    /** For the pile, which is drawn smaller: there it gets about as thin as the others. */
    private val pileStroke = Stroke(2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    /** [number] counts for an open field; 0 stays empty. */
    fun DrawScope.field(index: Int, cover: Cover, number: Int) = when (cover) {
        Cover.CLOSED -> closed(index)
        Cover.BAG -> bag(index)
        Cover.OPEN -> open(number)
        Cover.STEPPED_IN -> steppedIn()
    }

    fun DrawScope.closed(index: Int, alpha: Float = 1f) {
        sod(index, alpha)
        onGrid {
            for (tuft in Tufts[(index * 7 + index / MEADOW_COLUMNS) % Tufts.size]) {
                withTransform({ translate(tuft.x, tuft.y); scale(tuft.size, tuft.size, Offset.Zero) }) {
                    drawPath(blades, if (tuft.light) LightBlades else GrassShade, alpha, thickLine)
                }
            }
        }
    }

    private fun DrawScope.sod(index: Int, alpha: Float = 1f) = onGrid {
        drawRoundRect(GrassShade, Offset(1f, 1f), Size(46f, 46f), CornerRadius(10f), alpha = alpha)
        drawRoundRect(Grass[(index / MEADOW_COLUMNS + index) % 2], Offset(1f, 1f), Size(46f, 42.5f), CornerRadius(10f), alpha = alpha)
    }

    /** On plain grass: blades that stick out behind the bag would blur its shape. */
    private fun DrawScope.bag(index: Int) {
        sod(index)
        onGrid {
            drawPath(bagKnot, BagColor)
            drawPath(bagKnot, BagLine, style = line)
            drawPath(bag, BagColor)
            drawPath(bagShade, BagShade)
            drawPath(bagShine, Color.White, style = thickLine)
            drawPath(bag, BagLine, style = line)
            drawRoundRect(BagLine, Offset(18.5f, 15f), Size(11f, 5f), CornerRadius(2.5f))
        }
    }

    private fun DrawScope.open(number: Int) {
        ground()
        val text = numbers.getOrNull(number - 1) ?: return
        drawText(text, colors.numbers[number - 1], Offset((size.width - text.size.width) / 2, (size.height - text.size.height) / 2))
    }

    /** The pile, and beside it the print of the shoe that stepped into it. */
    private fun DrawScope.steppedIn() {
        ground()
        onGrid {
            withTransform({ translate(-0.4f, 17f); scale(0.65f, 0.65f, Offset.Zero) }) {
                drawPath(pile, colors.pile)
                drawPath(pileShine, colors.pileShine, style = pileStroke)
                drawPath(pileFolds, colors.pileLine, style = pileStroke)
                drawPath(pile, colors.pileLine, style = pileStroke)
            }
            withTransform({ translate(35f, 20.4f); rotate(15f, Offset.Zero); scale(0.92f, 0.92f, Offset.Zero) }) {
                drawPath(sole, colors.pile)
                drawPath(tread, colors.ground, style = thickLine)
            }
        }
    }

    private fun DrawScope.ground() = onGrid { drawRoundRect(colors.ground, Offset(1f, 1f), Size(46f, 46f), CornerRadius(8f)) }

    private inline fun DrawScope.onGrid(block: DrawScope.() -> Unit) = scale(size.width / GRID, Offset.Zero, block)

    private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
}

/** For fields of [fieldPx] pixels. */
@Composable
internal fun rememberMeadowArt(fieldPx: Int): MeadowArt {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val numbers = remember(fieldPx, density, measurer) {
        val style = TextStyle(fontSize = with(density) { (fieldPx * NUMBER_SIZE).toSp() }, fontWeight = FontWeight.Bold)
        (1..8).map { measurer.measure(it.toString(), style) }
    }
    return remember(scheme, numbers) {
        // Not isSystemInDarkTheme: what counts is the theme the app shows.
        MeadowArt(if (scheme.background.luminance() < 0.5f) darkMeadow(scheme) else lightMeadow(scheme), numbers)
    }
}

/** Height of the font in relation to the field. */
private const val NUMBER_SIZE = 0.7f
