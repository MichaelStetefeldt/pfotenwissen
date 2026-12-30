package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The game in [session] and what the player asked for, whatever the screen looks like. Every move is stored at once; a
 * new game is stored with its first move, so that until then the one left before can still go on.
 */
@Stable
internal class PatienceState(private val session: RelaxSession) {
    val drawCount: Int = if (session.variant?.id == "3") 3 else 1

    var round: PatienceRound by mutableStateOf(
        session.saved?.let { PatienceRound.decode(it, drawCount) }
            ?: PatienceRound.start(DealBank.pick(session.seed, drawCount), drawCount),
    )
        private set
    val board: Board get() = round.board

    /** The move „Tipp“ points at, until the player does something. */
    var tip: Move? by mutableStateOf(null)
        private set

    /** A tip or why a tap changed nothing, also until the player does something. */
    var note: String? by mutableStateOf(null)
        private set

    /** For TalkBack: the [note] or what the last move changed. */
    var spoken: String by mutableStateOf("")
        private set

    private var finishing by mutableStateOf(false)

    /** Nothing more to do for the player: „Rest ablegen“ is at work, or all cards are away. */
    val busy: Boolean get() = finishing || board.isWon

    /** What „Rest ablegen“ would do; null while it takes more than that. */
    val finishingMoves: List<Move>? by derivedStateOf { board.finishingMoves() }

    fun play(move: Move) {
        if (busy) return
        val next = round.play(move) ?: return
        val report = board.report(move)
        val wasPossible = finishingMoves != null
        goTo(next)
        say(if (finishingMoves != null && !wasPossible) "$report $REST_POSSIBLE" else report)
    }

    /** A tap with the finger: on a card, beside one, or on a place without cards. */
    fun tap(touched: Touched) {
        if (busy) return
        val move = when (touched.pile) {
            Pile.Stock -> board.tap(Pile.Stock)
            else -> touched.cards.firstNotNullOfOrNull { board.tap(touched.pile, it) }
        }
        when {
            move == null -> show(board.noteFor(touched))
            // Some tap a card and then also the place where it already went: they do not want it back.
            move != Move.DRAW && board.play(move) == round.undo()?.board -> show(HOW_TO_TAKE_BACK)
            else -> play(move)
        }
    }

    fun undo() {
        if (busy) return
        val move = round.lastMove ?: return
        val before = round.undo() ?: return
        goTo(before)
        say("Zurückgenommen: ${board.nameOf(move)}.")
    }

    suspend fun askForTip() {
        if (busy) return
        val asked = round
        val move = withContext(Dispatchers.Default) { asked.board.hint() }
        // The player was faster.
        if (busy || round !== asked) return
        if (move == null) show(NO_TIP) else show(board.tip(move), board.spokenTip(move), move)
    }

    /** Puts away the rest, card by card with [pause] milliseconds in between. */
    suspend fun putAwayTheRest(pause: Long) {
        val moves = finishingMoves
        if (busy || moves == null) return
        forgetNote()
        say("Der Rest legt sich von selbst ab.")
        finishing = true
        try {
            for (move in moves) {
                goTo(round.play(move) ?: return)
                // Turning over the stock in between needs no time of its own.
                if (pause > 0 && move != Move.DRAW) delay(pause)
            }
        } finally {
            finishing = false
        }
    }

    fun forgetNote() {
        tip = null
        note = null
    }

    /** Only for a game that is [won][Board.isWon]. */
    fun outcome() = RelaxOutcome("Die Patience ist aufgegangen!", solved = true, detail = "Mit ${round.moves} Zügen")

    private fun goTo(next: PatienceRound) {
        forgetNote()
        round = next
        session.save(next.encode())
    }

    private fun show(text: String, spokenText: String = text, move: Move? = null) {
        tip = move
        note = text
        say(spokenText)
    }

    /** TalkBack only reads out what has changed, so the same text again gets an invisible blank. */
    private fun say(text: String) {
        spoken = if (text == spoken) text + '\u00A0' else text
    }
}
