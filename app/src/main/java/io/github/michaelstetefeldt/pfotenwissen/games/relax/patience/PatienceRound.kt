package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

/**
 * A game from the deal until now, with every move in between: so all of them can be taken back, and storing it takes
 * only the number of the deal and the moves. Immutable: a move gives a new round.
 */
internal class PatienceRound private constructor(
    val deal: Int,
    val board: Board,
    /** How many moves it took so far. */
    val moves: Int,
    /** The move that led here, null at the start. */
    val lastMove: Move?,
    private val before: PatienceRound?,
) {
    /** The round after [move], or null if the rules do not allow it. */
    fun play(move: Move): PatienceRound? = board.play(move)?.let { PatienceRound(deal, it, moves + 1, move, this) }

    /** The round before the last move, or null at the start. */
    fun undo(): PatienceRound? = before

    fun encode(): String {
        val played = generateSequence(this) { it.before }.mapNotNull { it.lastMove }.toList().asReversed()
        return listOf(VERSION, board.drawCount, deal, played.joinToString("") { it.code }).joinToString("|")
    }

    companion object {
        private const val VERSION = "1"

        /** Nobody gets there by hand (a day of tapping), but a broken text of any length must not keep the app busy. */
        private const val MAX_LENGTH = 50_000

        fun start(deal: Int, drawCount: Int) = PatienceRound(deal, Board.deal(deal, drawCount), moves = 0, lastMove = null, before = null)

        /** Plays a stored game again. Null if [text] is no game with [drawCount] that these rules allow, move by move. */
        fun decode(text: String, drawCount: Int): PatienceRound? {
            if (text.length > MAX_LENGTH) return null
            val fields = text.split('|')
            if (fields.size != 4 || fields[0] != VERSION || fields[1] != "$drawCount") return null
            val deal = fields[2].toIntOrNull()?.takeIf { it in DealBank.deals(drawCount) } ?: return null
            var round = start(deal, drawCount)
            for (move in Move.read(fields[3]) ?: return null) {
                // The rules would let cards come back, but a game that is solved is over.
                if (round.board.isWon) return null
                round = round.play(move) ?: return null
            }
            // Only what this app would write itself, so no "+7" or "007" either.
            return round.takeIf { it.encode() == text }
        }
    }
}
