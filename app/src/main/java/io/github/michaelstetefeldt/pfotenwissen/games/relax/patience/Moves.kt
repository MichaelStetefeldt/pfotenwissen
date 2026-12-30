// Based on Klondike Solitaire for Android (https://github.com/qdiaps/solitaire-android, commit eac024f):
// SmartTapResolver.kt, AutoCompleteResolver.kt.
// Copyright (c) 2026 qdiaps. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: a tap prefers the column with the fewest hidden cards and also takes cards back from a foundation; putting
// away the rest uses only moves the player could make, turning over the stock included.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

/** Every pile that takes [card] from [from], with what lies on it. */
internal fun Board.placesFor(from: Pile, card: Card): List<Pile> =
    (Pile.foundations + Pile.columns).filter { cardsOf(Move(from, it)).firstOrNull() == card }

/**
 * The moves from [pile] worth a choice. Left out are those that only swap places: a king that already has a column for
 * itself goes to no empty one, and of several empty columns only the first counts.
 */
internal fun Board.movesFrom(pile: Pile): List<Move> {
    if (pile == Pile.Stock) return if (canDraw) listOf(Move.DRAW) else emptyList()
    val loose = loose(pile)
    val top = loose.lastOrNull() ?: return emptyList()
    val foundation = Pile.foundations[top.suit.ordinal]
    val settledKing = pile is Pile.Column && loose.first().rank == Card.KING && columns[pile.index].hidden.isEmpty()
    val firstEmpty = columns.indexOfFirst { it.isEmpty }
    val moves = mutableListOf<Move>()
    if (takes(foundation, top)) moves += Move(pile, foundation)
    for (target in Pile.columns) {
        val column = columns[target.index]
        val useful = if (column.isEmpty) target.index == firstEmpty && !settledKing else target != pile
        if (useful && loose.any(column::takes)) moves += Move(pile, target)
    }
    return moves
}

/** Where a tap on [card] sends it with all that lies on it: onto its foundation if possible, else to the best column. */
internal fun Board.tap(from: Pile, card: Card): Move? = movesFrom(from)
    .filter { cardsOf(it).firstOrNull() == card }
    // Of two columns, the one with fewer hidden cards: the others stay easier to reach.
    .minByOrNull { move -> if (move.to is Pile.Column) 1 + columns[move.to.index].hidden.size else 0 }

/**
 * What a tap on a whole [pile] does, as TalkBack offers it: the topmost card that fits somewhere moves. A card that
 * would only change from one column to another just like it waits until there is nothing better.
 */
internal fun Board.tap(pile: Pile): Move? {
    if (pile == Pile.Stock) return Move.DRAW.takeIf { canDraw }
    val moves = loose(pile).asReversed().mapNotNull { tap(pile, it) }
    return moves.firstOrNull { !isSideStep(it) } ?: moves.firstOrNull()
}

/** From one open card to another of the same rank and colour: nothing turns over, no column gets empty. */
internal fun Board.isSideStep(move: Move): Boolean =
    move.from is Pile.Column && move.to is Pile.Column && cardsOf(move).size < columns[move.from.index].open.size

/**
 * All moves that are left once no card is hidden any more and every card can go straight onto its foundation, turning
 * over the stock in between where needed. Null as long as it takes more than that, and when all cards are away.
 */
internal fun Board.finishingMoves(): List<Move>? {
    if (isWon || hiddenCards > 0) return null
    val moves = mutableListOf<Move>()
    var board = this
    // How the stock stood since the last card was put away: if it stands like that again, nothing more will come.
    val stood = mutableSetOf<Int>()
    while (!board.isWon) {
        val move = board.lowestPutAway() ?: Move.DRAW.takeIf { board.canDraw && stood.add(board.turned) } ?: return null
        if (move != Move.DRAW) stood.clear()
        moves += move
        board = board.play(move) ?: return null
    }
    return moves
}

/** The lowest cards first, so that the four foundations grow side by side. */
private fun Board.lowestPutAway(): Move? = (Pile.columns + Pile.Waste)
    .mapNotNull { pile ->
        val card = loose(pile).lastOrNull() ?: return@mapNotNull null
        (card.rank to Move(pile, Pile.Foundation(card.suit))).takeIf { takes(it.second.to, card) }
    }
    .minByOrNull { it.first }
    ?.second
