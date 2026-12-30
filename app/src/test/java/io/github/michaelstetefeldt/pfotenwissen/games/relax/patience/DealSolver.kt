// Based on Klondike Solitaire for Android (https://github.com/qdiaps/solitaire-android, commit eac024f):
// SolvabilityChecker.kt, SolverMoveGenerator.kt, SolverStateKey.kt.
// Copyright (c) 2026 qdiaps. MIT License, see THIRD_PARTY_NOTICES.md.
// Changed: turning over the stock counts as part of the move that plays a card from it, which saves most of the boards
// in between; limited by the number of boards only, so that the result does not depend on the speed of the computer.
package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import java.util.PriorityQueue

/**
 * Looks for a way to put away all cards: a best-first search that remembers which boards it has seen and gives up after
 * [maxBoards]. Only used to choose the deals for [DealBank]. That its solutions are right shows in playing them.
 */
internal class DealSolver(private val maxBoards: Int) {

    private class Step(val board: Board, val moves: List<Move>, val before: Step?) {
        val length: Int = (before?.length ?: 0) + moves.size

        /** What is left to do counts more than what it took so far: any solution will do, but not one with detours. */
        val rating: Int = length + 3 * (Card.deck.size - board.cardsAway + 2 * board.hiddenCards + board.talon.size)
    }

    /** The same for boards that only differ in the order of their columns or in how the stock stands, if that does not matter. */
    private data class Key(val foundations: List<Int>, val talon: List<Card>, val turned: Int, val columns: Set<Column>)

    fun solve(start: Board): List<Move>? {
        val open = PriorityQueue<Step>(compareBy { it.rating })
        val seen = HashSet<Key>()
        open += Step(start, emptyList(), null)
        while (seen.size < maxBoards) {
            val step = open.poll() ?: return null
            if (step.board.isWon) return generateSequence(step) { it.before }.toList().asReversed().flatMap { it.moves }
            if (seen.add(step.board.key())) next(step.board).forEach { moves -> open += Step(step.board.after(moves), moves, step) }
        }
        return null
    }

    private fun next(board: Board): List<List<Move>> {
        val onTheTable = Pile.columns.flatMap(board::movesFrom)
        // Such a card is never needed again: there is no point in trying anything else first.
        onTheTable.firstOrNull { it.to is Pile.Foundation && board.cardsOf(it).single().rank <= 2 }?.let { return listOf(listOf(it)) }
        return onTheTable.map(::listOf) + fromTheStock(board)
    }

    /** Every card that comes up while going through the stock, played wherever it fits. */
    private fun fromTheStock(board: Board): List<List<Move>> {
        val result = mutableListOf<List<Move>>()
        val stood = mutableSetOf<Int>()
        var draws = emptyList<Move>()
        var drawn = board
        while (stood.add(drawn.turned)) {
            drawn.movesFrom(Pile.Waste).forEach { result += draws + it }
            draws = draws + Move.DRAW
            drawn = drawn.play(Move.DRAW) ?: break
        }
        return result
    }

    private fun Board.after(moves: List<Move>): Board = moves.fold(this) { board, move -> checkNotNull(board.play(move)) }

    private fun Board.key() = Key(foundations, talon, if (turned % drawCount == 0) 0 else turned, columns.toSet())
}
