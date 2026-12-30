package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min

/** The colours of the table. The cards stay light in the dark, only a little softer. */
internal data class TableColors(
    val mat: Color,
    /** Outlines and signs of places without cards. */
    val slot: Color,
    val face: Color,
    val edge: Color,
    val red: Color,
    val black: Color,
    val redFur: Color,
    val blackFur: Color,
    val gold: Color,
    val back: Color,
    val paws: Color,
    val frame: Color,
)

private val Light = TableColors(
    mat = Color(0xFFDFEBE4),
    slot = Color(0xFF4F6A5D),
    face = Color(0xFFFFFCF8),
    edge = Color(0xFF8F7D74),
    red = Color(0xFFB3261E),
    black = Color(0xFF2B211C),
    redFur = Color(0xFFF3D9C4),
    blackFur = Color(0xFFD9CFC6),
    gold = Color(0xFFE3A92B),
    back = Color(0xFFA34A14),
    paws = Color(0xFFFFDBC9),
    frame = Color(0xFF3F5A9C),
)

private val Dark = Light.copy(
    mat = Color(0xFF1F2C26),
    slot = Color(0xFF7F9C8E),
    face = Color(0xFFEFE6DE),
    edge = Color(0xFF877469),
    redFur = Color(0xFFE8CBB4),
    blackFur = Color(0xFFCABFB5),
    back = Color(0xFF7D3300),
    paws = Color(0xFFFFB68F),
)

@Composable
internal fun tableColors(): TableColors = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Dark else Light

/** Draws the cards of a [table]. What is the same in every picture is prepared once. */
internal class CardPainter(private val table: TableLayout, private val colors: TableColors, measurer: TextMeasurer, density: Density) {
    private val w = table.card.width
    private val h = table.card.height
    private val margin = w * 0.07f
    private val corner = CornerRadius(w * 0.1f)
    private val edge = Stroke(table.dp)
    private val dashes = PathEffect.dashPathEffect(floatArrayOf(w * 0.12f, w * 0.08f))

    /** The font follows the size of the cards, not the font size of the phone: it has to fit on them. */
    private val fontSize = w * 0.46f
    private val capHeight = fontSize * 0.711f
    private val ranks: Map<Int, TextLayoutResult> = (Card.ACE..Card.KING).associateWith { rank ->
        val sign = Card(Suit.CLUBS, rank).sign
        val style = TextStyle(
            fontSize = with(density) { fontSize.toSp() },
            fontWeight = FontWeight.Bold,
            letterSpacing = if (sign.length > 1) (-0.06).em else 0.em,
        )
        measurer.measure(sign, style, softWrap = false, density = density)
    }

    private val backPattern = Path().apply {
        // Three rows. They start low enough to leave the narrow strips plain that are all one sees of most hidden cards.
        for (row in -1..1) {
            val count = if (row == 0) 2 else 3
            repeat(count) { nth ->
                val paw = Path().apply { addPath(CardArt.paw) }
                paw.transform(
                    Matrix().apply {
                        translate(w * (0.5f + (nth - (count - 1) / 2f) * 0.27f), h / 2 + w * 0.34f * row)
                        rotateZ(if ((row + nth) % 2 == 0) 14f else -18f)
                        scale(PAW * w / CardArt.SIZE, PAW * w / CardArt.SIZE)
                        translate(-CardArt.SIZE / 2, -CardArt.SIZE / 2)
                    },
                )
                addPath(paw)
            }
        }
    }

    /** Between face down and face up the card gets narrow, as if it were turned over. */
    fun DrawScope.card(shown: CardMotion.Shown) = withTransform({
        translate(shown.at.x, shown.at.y)
        if (shown.turn > 0f && shown.turn < 1f) scale(abs(cos(shown.turn * PI.toFloat())), 1f, pivot = Offset(w / 2, h / 2))
    }) {
        drawRoundRect(colors.face, size = table.card, cornerRadius = corner)
        drawRoundRect(colors.edge, Offset(edge.width / 2, edge.width / 2), Size(w - edge.width, h - edge.width), corner, style = edge)
        if (shown.turn < 0.5f) back() else face(shown.card, shown.free)
    }

    private fun DrawScope.back() {
        // The light rim is narrow, so that some of the colour still shows in the strips of a long column.
        val rim = w * 0.055f
        drawRoundRect(colors.back, Offset(rim, rim), Size(w - 2 * rim, h - 2 * rim), CornerRadius(w * 0.06f))
        drawPath(backPattern, colors.paws)
    }

    /** What shows of a covered card is only its index, not the beginning of the picture. */
    private fun DrawScope.face(card: Card, free: Offset?) {
        val ink = if (card.suit.red) colors.red else colors.black
        when {
            free == null -> {
                index(card, ink, 1f)
                picture(card, ink)
            }
            free.x > free.y -> narrowIndex(card, ink, free.x)
            else -> index(card, ink, (free.y / table.indexHeight).coerceIn(0f, 1f))
        }
    }

    /** Rank to the left, suit to the right, both in the upper edge that stays free in a column. */
    private fun DrawScope.index(card: Card, ink: Color, size: Float) {
        scale(size, size, pivot = Offset.Zero) { rank(card.rank, ink) }
        scale(size, size, pivot = Offset(w, 0f)) { suit(card.suit, ink, Offset(w - margin - SUIT * w, margin), SUIT * w) }
    }

    /** Rank above suit, for a card that only shows [free] pixels of its left side. */
    private fun DrawScope.narrowIndex(card: Card, ink: Color, free: Float) {
        val room = free - margin * 1.5f
        if (room <= 0f) return
        val size = min(1f, room / ranks.getValue(card.rank).size.width)
        scale(size, size, pivot = Offset(margin, margin)) { rank(card.rank, ink) }
        suit(card.suit, ink, Offset(margin, margin + capHeight + margin), min(room, SUIT * w))
    }

    private fun DrawScope.rank(rank: Int, ink: Color) {
        val text = ranks.getValue(rank)
        // Some phones have wider letters: they must not run into the suit.
        val narrower = min(1f, (w * (1 - SUIT) - 2 * margin) / text.size.width)
        scale(narrower, 1f, pivot = Offset(margin, 0f)) { drawText(text, ink, Offset(margin, margin + capHeight - text.firstBaseline)) }
    }

    private fun DrawScope.suit(suit: Suit, ink: Color, at: Offset, size: Float) = square(at, size) { drawPath(CardArt.suit(suit), ink) }

    /** Draws something [CardArt.SIZE] wide and high into the square with this [size]. */
    private inline fun DrawScope.square(at: Offset, size: Float, crossinline draw: DrawScope.() -> Unit) = withTransform({
        translate(at.x, at.y)
        scale(size / CardArt.SIZE, size / CardArt.SIZE, pivot = Offset.Zero)
    }) { draw() }

    /** A dog for the court cards, the suit in large for all others. */
    private fun DrawScope.picture(card: Card, ink: Color) {
        val free = h - table.indexHeight
        val shapes = CardArt.court(card.rank)
        if (shapes == null) {
            val size = min(w * 0.62f, free * 0.8f)
            return suit(card.suit, ink, Offset((w - size) / 2, h - free / 2 - size / 2 - margin / 2), size)
        }
        val size = min(w * 0.86f, free - margin)
        square(Offset((w - size) / 2, h - size - margin * 0.7f), size) {
            for (shape in shapes) {
                val color = when (shape.tone) {
                    Tone.INK -> ink
                    Tone.FUR -> if (card.suit.red) colors.redFur else colors.blackFur
                    Tone.LIGHT -> colors.face
                    Tone.GOLD -> colors.gold
                    null -> null
                }
                if (color != null) drawPath(shape.path, color)
                if (shape.line > 0f) drawPath(shape.path, ink, style = Stroke(shape.line, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }

    /** The place of [pile] without cards. [again]: a tap there turns the waste over. */
    fun DrawScope.slot(pile: Pile, again: Boolean) {
        val slot = table.slot(pile)
        // A little smaller than a card, which hides it completely.
        outline(slot.deflate(table.dp), colors.slot, table.dp, dashes)
        when (pile) {
            Pile.Waste -> Unit
            Pile.Stock -> if (again) square(slot.center - Offset(w * 0.27f, w * 0.27f), w * 0.54f) {
                drawPath(CardArt.turnLine, colors.slot, style = Stroke(12f, cap = StrokeCap.Round))
                drawPath(CardArt.turnTip, colors.slot)
            }
            is Pile.Foundation -> suit(pile.suit, colors.slot, slot.center - Offset(w * 0.25f, w * 0.25f), w * 0.5f)
            is Pile.Column -> {
                val king = ranks.getValue(Card.KING)
                drawText(king, colors.slot, slot.center - Offset(king.size.width / 2f, king.firstBaseline - capHeight / 2))
            }
        }
    }

    /** A frame around cards that a tip or a dragged card is about: [solid] for the cards that move, dashed for where they go. */
    fun DrawScope.frame(around: Rect, solid: Boolean) {
        val effect = if (solid) null else dashes
        // The light edge keeps the frame visible on a dark table and on the back of a card.
        outline(around, colors.face, 5 * table.dp, effect)
        outline(around, colors.frame, 3 * table.dp, effect)
    }

    private fun DrawScope.outline(rect: Rect, color: Color, width: Float, effect: PathEffect?) =
        drawRoundRect(color, rect.topLeft, rect.size, corner, style = Stroke(width, pathEffect = effect))

    /** A soft shadow below cards that a finger has lifted: so many faint layers that no edge shows. */
    fun DrawScope.shadow(cards: Rect) {
        for (spread in 1..8) {
            val area = cards.inflate(spread * table.dp).translate(0f, 2 * table.dp)
            drawRoundRect(Color.Black.copy(alpha = 0.035f), area.topLeft, area.size, CornerRadius(corner.x + spread * table.dp))
        }
    }

    fun DrawScope.mat(outset: Float) {
        val size = Size(table.width + 2 * outset, table.height + 2 * outset)
        drawRoundRect(colors.mat, Offset(-outset, -outset), size, CornerRadius(corner.x + outset))
    }

    private companion object {
        // In card widths:
        const val SUIT = 0.31f
        const val PAW = 0.26f
    }
}
