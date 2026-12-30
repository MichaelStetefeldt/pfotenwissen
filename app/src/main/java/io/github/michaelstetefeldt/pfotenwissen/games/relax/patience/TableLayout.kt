package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Where one card lies. */
internal data class Place(val card: Card, val pile: Pile, val topLeft: Offset, val faceUp: Boolean)

/** What a finger touches: a pile, and the cards there that it may want to move, the likeliest first. */
internal data class Touched(val pile: Pile, val cards: List<Card>)

/**
 * Where everything lies on a table of [width] times [height] pixels; [dp] is the size of one dp. Usually stock, waste and
 * foundations lie above the seven columns. On a [wide] table stock and waste lie to the left of the columns and the
 * foundations to the right, because height is scarce there.
 */
internal data class TableLayout(val width: Float, val height: Float, val dp: Float, val drawCount: Int) {
    val wide: Boolean = width > height && width / WIDE_CARDS >= MIN_WIDE_CARD * dp
    val card: Size = if (wide) {
        val w = minOf(width / WIDE_CARDS, height / (4 * FLAT + 3 * GAP), MAX_CARD * dp)
        Size(w, min(w * RATIO, (height - 3 * GAP * w) / 4))
    } else {
        // On a low table smaller cards leave more room for the columns, but a finger has to hit them.
        val w = minOf(width / TALL_CARDS, max(height / LOW, MIN_CARD * dp), MAX_CARD * dp)
        Size(w, w * RATIO)
    }
    private val gap = card.width * GAP
    private val groupGap = card.width * GROUP_GAP
    private val left = (width - card.width * if (wide) WIDE_CARDS else TALL_CARDS) / 2
    private val columnsTop = if (wide) 0f else card.height + groupGap

    /** So much of its upper edge a card needs to show rank and suit in full size. */
    val indexHeight: Float = card.width * INDEX_HEIGHT

    /** The place of [pile] as if one card lay there. */
    fun slot(pile: Pile): Rect = Rect(
        when (pile) {
            Pile.Stock -> Offset(left, 0f)
            Pile.Waste -> if (wide) Offset(left, card.height + gap) else Offset(left + card.width + gap, 0f)
            is Pile.Foundation -> {
                val nth = pile.suit.ordinal
                if (wide) Offset(columnLeft(Board.COLUMNS) + groupGap - gap, nth * (card.height + gap)) else Offset(columnLeft(nth + 3), 0f)
            }
            is Pile.Column -> Offset(columnLeft(pile.index), columnsTop)
        },
        card,
    )

    /** All seven columns down to the end of the table. */
    val columns: Rect get() = Rect(columnLeft(0), columnsTop, columnLeft(Board.COLUMNS) - gap, height)

    private fun columnLeft(index: Int): Float = left + index * (card.width + gap) + if (wide) card.width + groupGap else 0f

    /**
     * All cards of [board], pile by pile, each from the lowest to the topmost one. Long columns keep clear of the lowest
     * [reserved] pixels, as long as their cards stay readable.
     */
    fun places(board: Board, reserved: Float = 0f): List<Place> = buildList {
        addAll(stack(Pile.Stock, board.talon.drop(board.turned).asReversed(), faceUp = false))
        addAll(waste(board.waste))
        for (pile in Pile.foundations) {
            addAll(stack(pile, (Card.ACE..board.height(pile.suit)).map { Card(pile.suit, it) }, faceUp = true))
        }
        for (pile in Pile.columns) addAll(column(pile, board.columns[pile.index], reserved))
    }

    private fun stack(pile: Pile, cards: List<Card>, faceUp: Boolean): List<Place> =
        cards.map { Place(it, pile, slot(pile).topLeft, faceUp) }

    /** With three cards at a time the last three show side by side, or one above the other on a [wide] table. */
    private fun waste(cards: List<Card>): List<Place> {
        val below = max(cards.size - drawCount, 0)
        return cards.mapIndexed { i, it ->
            val by = max(i - below, 0) * card.width * FAN_STEP
            Place(it, Pile.Waste, slot(Pile.Waste).topLeft + if (wide) Offset(0f, by) else Offset(by, 0f), faceUp = true)
        }
    }

    private fun column(pile: Pile.Column, column: Column, reserved: Float): List<Place> {
        val start = slot(pile).topLeft
        val space = height - columnsTop - card.height
        val (hiddenStep, squeezed) = steps(column.hidden.size, column.open.size, space - reserved)
        // Better if the topmost card reaches into the reserved part than if nobody can read those below it.
        val openStep = max(squeezed, min(card.width * READABLE_STEP, steps(column.hidden.size, column.open.size, space).second))
        val openTop = start.y + column.hidden.size * hiddenStep
        return column.hidden.mapIndexed { i, it -> Place(it, pile, Offset(start.x, start.y + i * hiddenStep), faceUp = false) } +
            column.open.mapIndexed { i, it -> Place(it, pile, Offset(start.x, openTop + i * openStep), faceUp = true) }
    }

    /**
     * How far the next card lies below a hidden and below an open one. A long column moves together until it fits into
     * [space], which leaves out the topmost card: first the open cards, as long as their index shows in full, then the
     * hidden ones, and only then the open ones again.
     */
    private fun steps(hidden: Int, open: Int, space: Float): Pair<Float, Float> {
        val covered = max(open - 1, 0)
        var hiddenStep = card.width * HIDDEN_STEP
        var openStep = usualOpenStep
        fun tooLong() = hidden * hiddenStep + covered * openStep > space
        if (tooLong() && covered > 0) openStep = max((space - hidden * hiddenStep) / covered, min(openStep, indexHeight))
        if (tooLong() && hidden > 0) hiddenStep = max((space - covered * openStep) / hidden, card.width * MIN_HIDDEN_STEP)
        if (tooLong() && covered > 0) openStep = max((space - hidden * hiddenStep) / covered, 0f)
        return hiddenStep to openStep
    }

    /** Where there is room, open cards lie further apart: that makes them easier to hit. The same for every column. */
    private val usualOpenStep: Float
        get() {
            val space = height - columnsTop - card.height - USUAL_HIDDEN * card.width * HIDDEN_STEP
            return (space / USUAL_OPEN).coerceIn(card.width * OPEN_STEP, card.width * WIDE_OPEN_STEP)
        }

    /**
     * Whether a card that lies [by] so much further to the right or further down covers the one before just like in a
     * column or in the fan of the waste.
     */
    fun covers(by: Offset): Boolean {
        val strip = -SAME..card.width * WIDE_OPEN_STEP + SAME
        return abs(by.x) < SAME && by.y in strip || abs(by.y) < SAME && by.x in strip
    }

    /** The open cards at the left edge and at the right one, where the system takes a drag for the gesture that goes back. */
    fun edges(places: List<Place>): List<Rect> {
        val piles = if (wide) listOf(listOf(Pile.Waste), Pile.foundations) else listOf(Pile.columns.take(1), Pile.columns.takeLast(1))
        return piles.mapNotNull { edge ->
            val open = places.filter { it.pile in edge && it.faceUp }
            if (open.isEmpty()) null else Rect(open.first().topLeft, open.last().topLeft + Offset(card.width, card.height))
        }
    }

    /** So much of the table the columns leave free below them. */
    fun freeBelow(places: List<Place>): Float =
        height - (places.filter { it.pile is Pile.Column }.maxOfOrNull { it.topLeft.y + card.height } ?: columnsTop)

    /** What [pile] covers with the cards on it. */
    fun bounds(pile: Pile, places: List<Place>): Rect = places.filter { it.pile == pile }.fold(slot(pile)) { all, place ->
        Rect(all.topLeft, Offset(max(all.right, place.topLeft.x + card.width), max(all.bottom, place.topLeft.y + card.height)))
    }

    /** The pile at [point] or just beside it, and the open cards there that a finger may mean. */
    fun touched(point: Offset, places: List<Place>): Touched? {
        val reach = FINGER * dp
        val (pile, away) = Pile.all.map { it to distance(point, bounds(it, places)) }.minBy { it.second }
        if (away > reach) return null
        val open = places.filter { it.pile == pile && it.faceUp }
        val meant = when (pile) {
            is Pile.Column -> meant(point, open)
            // The cards beside the topmost one are covered: a finger on them does not mean that one.
            Pile.Waste -> open.takeLast(1).filter { distance(point, Rect(it.topLeft, card)) <= max(away, reach / 2) }
            else -> open.takeLast(1)
        }
        return Touched(pile, meant.map { it.card })
    }

    /**
     * The card of a column that a finger at [point] touches. Its neighbours come into question only where the cards lie
     * so close together that nobody can aim at a single one: each of them then counts as twice [FINGER] high.
     */
    private fun meant(point: Offset, open: List<Place>): List<Place> {
        val reach = FINGER * dp
        return open
            .mapIndexed { i, place ->
                // So much of it the next card leaves free.
                val strip = open.getOrNull(i + 1)?.let { it.topLeft.y - place.topLeft.y } ?: card.height
                Triple(place, distance(point, Rect(place.topLeft, Size(card.width, strip))), strip)
            }
            .sortedBy { (_, away) -> away }
            .filterIndexed { i, (_, away, strip) -> away <= if (i == 0) reach else reach - strip / 2 }
            .map { (place) -> place }
    }

    private fun distance(point: Offset, rect: Rect): Float =
        Offset(maxOf(rect.left - point.x, point.x - rect.right, 0f), maxOf(rect.top - point.y, point.y - rect.bottom, 0f)).getDistance()

    /**
     * Where a card lands that is let go at [dropped]: on the one of the [targets] it covers most. Null if it hardly
     * touches any of them, or if it still covers the pile it came [from] more.
     */
    fun landing(dropped: Rect, targets: List<Pile>, from: Pile): Pile? {
        fun shared(pile: Pile): Float {
            val slot = slot(pile)
            // Along a column every height will do.
            val shared = (if (pile is Pile.Column) slot.copy(bottom = max(height, dropped.bottom)) else slot).intersect(dropped)
            return if (shared.width > 0 && shared.height > 0) shared.width * shared.height else 0f
        }
        val target = targets.maxByOrNull(::shared) ?: return null
        return target.takeIf { shared(it) > max(shared(from), ENOUGH * card.width * card.height) }
    }

    private companion object {
        // In card widths:
        const val RATIO = 1.4f
        const val FLAT = 1.25f
        const val GAP = 0.08f
        const val GROUP_GAP = 0.2f
        const val TALL_CARDS = 7 + 6 * GAP
        const val WIDE_CARDS = 9 + 6 * GAP + 2 * GROUP_GAP
        const val INDEX_HEIGHT = 0.42f
        const val FAN_STEP = 0.46f
        const val HIDDEN_STEP = 0.17f
        const val MIN_HIDDEN_STEP = 0.1f
        const val OPEN_STEP = 0.48f
        const val WIDE_OPEN_STEP = 0.7f

        /** So much still lets one read the index, though smaller than usual. */
        const val READABLE_STEP = 0.25f

        /** The least height of a table for cards as wide as it allows. */
        const val LOW = 5.4f

        /** The cards of a column that is about as long as they usually get. */
        const val USUAL_HIDDEN = 4
        const val USUAL_OPEN = 9

        /** The share of a dropped card that has to lie on a pile. */
        const val ENOUGH = 0.3f

        /** Pixels: less than that is only a rounding error. */
        const val SAME = 0.5f

        // In dp:
        const val MIN_CARD = 36
        const val MIN_WIDE_CARD = 34
        const val MAX_CARD = 96
        const val FINGER = 12
    }
}
