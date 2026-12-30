// Based on Klondike Solitaire for Android (https://github.com/qdiaps/solitaire-android, commit eac024f): BoardState.kt,
// KlondikeDealer.kt, KlondikeRules.kt.
// Copyright (c) 2026 qdiaps. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: stock and waste are one list with a marker, a column keeps its hidden and open cards apart, every suit has
// a fixed foundation, a move is just "from where to where", impossible moves give null; no score.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import io.github.michaelstetefeldt.pfotenwissen.games.relax.StableRandom

/**
 * One of the seven columns. The last of the [open] cards lies on top. The open cards always descend with alternating
 * colours, because only such cards are ever put there; and while there are [hidden] ones, at least one card is open.
 */
internal data class Column(val hidden: List<Card> = emptyList(), val open: List<Card> = emptyList()) {
    val isEmpty: Boolean get() = open.isEmpty()

    fun takes(card: Card): Boolean {
        val top = open.lastOrNull() ?: return card.rank == Card.KING
        return top.rank == card.rank + 1 && top.suit.red != card.suit.red
    }
}

/** The cards on the table and the rules of Klondike. Immutable: a move gives a new board. */
internal data class Board(
    /** How many cards are turned over at once. */
    val drawCount: Int,
    /**
     * Stock and waste in one, in the order in which the cards are turned over. Turning the waste over again keeps that
     * order, so it only takes [turned] back to 0.
     */
    val talon: List<Card>,
    /** So many of the [talon] lie face up on the waste, the last of them on top. */
    val turned: Int,
    /** How many cards lie on each foundation, by [Suit]. */
    val foundations: List<Int>,
    val columns: List<Column>,
) {
    val stockSize: Int get() = talon.size - turned
    val waste: List<Card> get() = talon.subList(0, turned)
    val cardsAway: Int get() = foundations.sum()
    val hiddenCards: Int get() = columns.sumOf { it.hidden.size }
    val isWon: Boolean get() = foundations.all { it == Card.KING }

    fun height(suit: Suit): Int = foundations[suit.ordinal]

    /** The cards of [pile] that can leave it, the topmost last: of a column all open ones, elsewhere only the top one. */
    fun loose(pile: Pile): List<Card> = when (pile) {
        Pile.Stock -> emptyList()
        Pile.Waste -> if (turned == 0) emptyList() else listOf(talon[turned - 1])
        is Pile.Foundation -> if (height(pile.suit) == 0) emptyList() else listOf(Card(pile.suit, height(pile.suit)))
        is Pile.Column -> columns[pile.index].open
    }

    /** Whether [pile] takes [card], wherever it comes from. */
    fun takes(pile: Pile, card: Card): Boolean = when (pile) {
        Pile.Stock, Pile.Waste -> false
        is Pile.Foundation -> pile.suit == card.suit && height(card.suit) == card.rank - 1
        is Pile.Column -> columns[pile.index].takes(card)
    }

    /**
     * The cards [move] takes along, the lowest one first; empty if the rules do not allow it. For [Move.DRAW], which
     * moves no open card, see [canDraw].
     */
    fun cardsOf(move: Move): List<Card> {
        if (move.from == move.to) return emptyList()
        val loose = loose(move.from)
        // Only a single card goes onto a foundation. In a column at most one of the open cards fits, as each has a rank of its own.
        val movable = if (move.to is Pile.Foundation) loose.takeLast(1) else loose
        return movable.dropWhile { !takes(move.to, it) }
    }

    val canDraw: Boolean get() = talon.isNotEmpty()

    fun allows(move: Move): Boolean = if (move == Move.DRAW) canDraw else cardsOf(move).isNotEmpty()

    /** The board after [move], or null if the rules do not allow it. */
    fun play(move: Move): Board? {
        if (move == Move.DRAW) return if (canDraw) drawn() else null
        val cards = cardsOf(move)
        return if (cards.isEmpty()) null else without(cards.size, move.from).with(cards, move.to)
    }

    private fun drawn(): Board = copy(turned = if (stockSize == 0) 0 else minOf(turned + drawCount, talon.size))

    private fun without(count: Int, pile: Pile): Board = when (pile) {
        Pile.Stock -> this
        Pile.Waste -> copy(talon = talon.filterIndexed { i, _ -> i != turned - 1 }, turned = turned - 1)
        is Pile.Foundation -> withFoundation(pile.suit, height(pile.suit) - 1)
        is Pile.Column -> withColumn(pile.index) { column ->
            val rest = column.open.dropLast(count)
            // The hidden card that is now on top turns over by itself.
            if (rest.isEmpty()) Column(column.hidden.dropLast(1), column.hidden.takeLast(1)) else column.copy(open = rest)
        }
    }

    private fun with(cards: List<Card>, pile: Pile): Board = when (pile) {
        Pile.Stock, Pile.Waste -> this
        is Pile.Foundation -> withFoundation(pile.suit, cards.single().rank)
        is Pile.Column -> withColumn(pile.index) { it.copy(open = it.open + cards) }
    }

    private fun withFoundation(suit: Suit, height: Int) =
        copy(foundations = foundations.mapIndexed { i, h -> if (i == suit.ordinal) height else h })

    private inline fun withColumn(index: Int, change: (Column) -> Column) =
        copy(columns = columns.mapIndexed { i, column -> if (i == index) change(column) else column })

    companion object {
        const val COLUMNS = 7

        /** The deal with this [number]: the same cards in every version of the app. */
        fun deal(number: Int, drawCount: Int): Board {
            val cards = StableRandom(number.toLong()).shuffled(Card.deck)
            var next = 0
            val columns = List(COLUMNS) { index ->
                val column = cards.subList(next, next + index + 1)
                next += column.size
                Column(hidden = column.dropLast(1), open = column.takeLast(1))
            }
            return Board(drawCount, talon = cards.drop(next), turned = 0, foundations = Suit.entries.map { 0 }, columns = columns)
        }
    }
}
