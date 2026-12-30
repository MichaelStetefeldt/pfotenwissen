// Based on Klondike Solitaire for Android (https://github.com/qdiaps/solitaire-android, commit eac024f): HintResolver.kt,
// SafePromotion.kt, DeadlockDetector.kt.
// Copyright (c) 2026 qdiaps. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: looks several moves ahead instead of rating single ones, so that tips never lead round in circles and "no
// useful move" still holds after shifting cards about; cards may come back from a foundation, so one more foundation
// has to be far enough before a card counts as put away for good.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import java.util.PriorityQueue

/**
 * A move that helps, or null if none is in sight: the first step on the shortest way to something new. New is a hidden
 * card that turns over, a card played from the stock, or one put away for good. No tip ever undoes one of these, and
 * until then every tip brings the next one closer, so whoever follows the tips never goes round in circles.
 */
internal fun Board.hint(): Move? = finishingMoves()?.first() ?: HintSearch().from(this)

private class HintSearch {
    /** [first] is the move to make now. [board] is null once the way has arrived at something new. */
    private class Way(val first: Move, val cost: Int, val number: Int, val board: Board?)

    /** The shortest first; of equally short ones the one found first, so that the tip for a board is always the same. */
    private val ways = PriorityQueue<Way>(compareBy({ it.cost }, { it.number }))
    private val seen = HashSet<Board>()
    private var found = 0

    fun from(start: Board): Move? {
        lookAround(start, null)
        while (true) {
            val way = ways.poll() ?: return null
            if (way.board == null) return way.first
            if (seen.size < MAX_BOARDS) lookAround(way.board, way)
        }
    }

    private fun lookAround(board: Board, way: Way?) {
        if (!seen.add(board)) return
        fun add(move: Move, cost: Int, next: Board?) {
            ways += Way(way?.first ?: move, (way?.cost ?: 0) + cost, found++, next)
        }
        for (pile in Pile.all) {
            if (pile == Pile.Stock) continue
            for (move in board.movesFrom(pile)) {
                val next = board.play(move) ?: continue
                val gain = board.costOfGain(move, next)
                when {
                    gain != null -> add(move, gain, next = null)
                    pile !is Pile.Foundation -> add(move, SHIFT, next)
                    !board.isAwayForGood(board.loose(pile).single()) -> add(move, TAKE_BACK, next)
                }
            }
        }
        board.drawsToPlayableCard()?.let { add(Move.DRAW, STOCK + it, next = null) }
    }

    /** How far away something new is with [move]; null if the move only shifts cards. */
    private fun Board.costOfGain(move: Move, next: Board): Int? = when {
        // A column with many hidden cards first: it takes longest to clear.
        move.from is Pile.Column && next.hiddenCards < hiddenCards -> TURN_OVER - columns[move.from.index].hidden.size
        move.to is Pile.Foundation && isAwayForGood(cardsOf(move).single()) -> PUT_AWAY
        move.from == Pile.Waste -> if (move.to is Pile.Foundation) WASTE_AWAY else WASTE_TO_COLUMN
        else -> null
    }

    /** Whether no other card can ever need [card] in a column, once it lies on its foundation. */
    private fun Board.isAwayForGood(card: Card): Boolean = card.rank <= 2 ||
        Suit.entries.all { it == card.suit || height(it) >= card.rank - if (it.red == card.suit.red) 2 else 1 }

    /** How often one has to tap the stock until the top card of the waste fits somewhere; null if that never happens. */
    private fun Board.drawsToPlayableCard(): Int? {
        val stood = mutableSetOf(turned)
        var board = this
        while (true) {
            board = board.play(Move.DRAW) ?: return null
            if (!stood.add(board.turned)) return null
            val card = board.loose(Pile.Waste).singleOrNull() ?: continue
            if (Pile.foundations.any { takes(it, card) } || Pile.columns.any { takes(it, card) }) return stood.size - 1
        }
    }

    private companion object {
        const val TURN_OVER = 100
        const val PUT_AWAY = 110
        const val WASTE_AWAY = 130
        const val WASTE_TO_COLUMN = 150
        const val SHIFT = 100
        const val STOCK = 400
        const val TAKE_BACK = 600

        /**
         * Enough for all but the most tangled boards, because whoever is told that there is no useful move takes the game
         * for lost. Most searches need only a few, and even this many take no longer than a blink of an eye.
         */
        const val MAX_BOARDS = 2_000
    }
}
