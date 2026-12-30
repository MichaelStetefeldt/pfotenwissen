package io.github.michaelstetefeldt.pfotenwissen.games.relax

import androidx.compose.runtime.Composable
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund.DachshundGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes.LeashesGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.patience.PatienceGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.piles.PilesGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.treats.TreatsGame

/**
 * A game "Zum Abschalten": without learning content and without a clock running against you. It does not count for the
 * weekly goal and is never offered as a break after a quiz round - it may take longer than a minute.
 *
 * To add one: implement this interface in its own package and add it to [RelaxGames.all]. The host (RelaxHostScreen)
 * takes care of the start page, the choice of a [variant][variants], going on with a game that was left, the result and
 * what was achieved so far; RelaxKit.kt has the parts several games share. If it builds on someone else's work, its
 * licence must allow that in an MIT app (MIT, BSD, Apache 2.0 - not GPL), and its notice belongs into
 * THIRD_PARTY_NOTICES.md, which the app shows under "Lizenztexte".
 */
interface RelaxGame {
    /** Stable id, used to store what was achieved and the game left last. Never change it once released. */
    val id: String
    val title: String
    val emoji: String

    /** One line for the game list. */
    val tagline: String

    /** How to play, shown before the start. */
    val howTo: String

    /** Whose work the rules build on. */
    val origin: GameOrigin

    /** Choices before a new game, the easiest first (it is preselected until the player picks another one); empty or at least two. */
    val variants: List<RelaxVariant> get() = emptyList()

    /** What was achieved so far, e.g. "Entwirrt: 7", for the game list and the start page; null while there is nothing to tell. */
    fun recordLine(record: RelaxRecord): String?

    /**
     * The game itself. It starts from [RelaxSession.saved], or anew if that is null or cannot be read, and hands over its
     * state after every move ([RelaxSession.save]). If the state it starts from is already the end of a game, it ends
     * right away ([RelaxSession.finish]) - unless the player still has a choice there, such as taking the last move back.
     */
    @Composable
    fun Play(session: RelaxSession, settings: GameSettings)

    /**
     * How a game that was left ends when a new one takes its place: what the player reached in it still counts, such as its
     * best value or that it was solved (left in the short pause before the result). [left] is what [Play] would go on with.
     * Null if there is nothing to count.
     */
    fun endOf(left: RelaxSession): RelaxOutcome?
}

/** The project a game's rules were taken from; [work], [author] and [license] are named on the start page. */
data class GameOrigin(val work: String, val author: String, val url: String, val license: String = "MIT-Lizenz")

/** One choice before a new game, e.g. the size of the board. [id] is stored: never change it once released. */
data class RelaxVariant(val id: String, val label: String)

/** What the app remembers about one game. For [best] higher is better, 0 means none. */
data class RelaxRecord(val solved: Int = 0, val best: Int = 0)

/** How a game ended. */
data class RelaxOutcome(
    /** Short result line, e.g. "Alle Leinen sind frei!" */
    val headline: String,
    /** Whether it counts for [RelaxRecord.solved]. */
    val solved: Boolean,
    /** A second line, e.g. "Mit 24 Zügen". */
    val detail: String? = null,
    /** Compared with [RelaxRecord.best]; null for games without a best value. */
    val value: Int? = null,
)

/**
 * One game from the start to its end. It outlives a rotated screen: a [RelaxGame.Play] that starts again in the same
 * session finds its newest state in [saved].
 */
class RelaxSession(
    /** For everything random, so that tests can repeat a game. */
    val seed: Long,
    /** The variant chosen on the start page; null if the game has none. */
    val variant: RelaxVariant?,
    saved: String? = null,
    private val onSave: (String) -> Unit = {},
    private val onFinish: (RelaxOutcome) -> Unit = {},
) {
    /**
     * The newest state handed to [save], also from an earlier start of the app; null for a new game. The format is up to
     * the game. It may come from an older or newer app version (backup), so whatever cannot be read means: a new game.
     */
    var saved: String? = saved
        private set

    private var finished = false

    /** Stores the state of the running game. Cheap enough for every move, not for every frame. */
    fun save(state: String) {
        if (finished || state == saved) return
        saved = state
        onSave(state)
    }

    /** Ends the game and shows the result. Only the first call counts; the stored state is dropped. */
    fun finish(outcome: RelaxOutcome) {
        if (finished) return
        finished = true
        onFinish(outcome)
    }
}

object RelaxGames {
    val all: List<RelaxGame> = listOf(
        LeashesGame,
        PatienceGame,
        PilesGame,
        TreatsGame,
        DachshundGame,
    )

    fun byId(id: String): RelaxGame? = all.firstOrNull { it.id == id }
}
