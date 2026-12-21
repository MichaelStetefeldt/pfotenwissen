package io.github.michaelstetefeldt.pfotenwissen.games

import androidx.compose.runtime.Composable
import io.github.michaelstetefeldt.pfotenwissen.core.content.CategorizeSet
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.PairItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.ScenarioItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.SequenceItem
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.games.baskets.BasketsGame
import io.github.michaelstetefeldt.pfotenwissen.games.blitz.BlitzGame
import io.github.michaelstetefeldt.pfotenwissen.games.blocks.BlocksGame
import io.github.michaelstetefeldt.pfotenwissen.games.conveyor.ConveyorGame
import io.github.michaelstetefeldt.pfotenwissen.games.memory.MemoryGame
import io.github.michaelstetefeldt.pfotenwissen.games.scenario.ScenarioGame
import io.github.michaelstetefeldt.pfotenwissen.games.sequence.SequenceGame
import io.github.michaelstetefeldt.pfotenwissen.games.snooker.SnookerGame

/** Typed content a mini-game receives, decoded from the database. */
sealed interface GameContent {
    val size: Int

    data class TrueFalse(val items: List<TrueFalseItem>) : GameContent {
        override val size get() = items.size
    }

    data class Pairs(val items: List<PairItem>) : GameContent {
        override val size get() = items.size
    }

    data class Categorize(val sets: List<CategorizeSet>) : GameContent {
        override val size get() = sets.size
    }

    data class Sequences(val items: List<SequenceItem>) : GameContent {
        override val size get() = items.size
    }

    data class Scenarios(val items: List<ScenarioItem>) : GameContent {
        override val size get() = items.size
    }
}

/** One line of the review shown after a game ("Was war falsch?"). */
data class ReviewEntry(
    val prompt: String,
    val answer: String,
    val explanation: String?,
    val correct: Boolean,
)

data class GameOutcome(
    val score: Int,
    val maxScore: Int,
    val durationMs: Long,
    /** Short result line, e.g. "12 von 15 richtig". */
    val headline: String,
    val review: List<ReviewEntry>,
)

data class GameSettings(val reduceMotion: Boolean, val haptics: Boolean)

/**
 * A mini-game is a self-contained, short interlude (about one minute) that reuses the learning content.
 *
 * To add a new game: implement this interface in its own package and add it to [MiniGames.all].
 * The host screen takes care of loading content, the intro, the result screen and statistics.
 */
interface MiniGame {
    /** Stable id, used for statistics. Never change it once released. */
    val id: String
    val title: String
    val emoji: String

    /** One line for the game list. */
    val tagline: String

    /** How to play, shown before the start. */
    val howTo: String

    /** Content kind the game needs. */
    val kind: GameContentKind

    /** Minimum number of content units ([GameContent.size]) the game needs. */
    val minItems: Int

    /** True for games without time pressure. */
    val calm: Boolean

    @Composable
    fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit)
}

object MiniGames {
    val all: List<MiniGame> = listOf(
        BlitzGame,
        MemoryGame,
        SequenceGame,
        ScenarioGame,
        ConveyorGame,
        BlocksGame,
        BasketsGame,
        SnookerGame,
    )

    fun byId(id: String): MiniGame? = all.firstOrNull { it.id == id }

    /** Games for which the topic has enough content. */
    fun playable(available: Map<GameContentKind, Int>): List<MiniGame> =
        all.filter { (available[it.kind] ?: 0) >= it.minItems }

    /**
     * The game offered as a break after a quiz round: rotates through all playable games,
     * so the break stays varied and never repeats the previous game directly.
     */
    fun nextInterlude(available: Map<GameContentKind, Int>, lastGameId: String?): MiniGame? {
        val playable = playable(available)
        if (playable.isEmpty()) return null
        val lastIndex = playable.indexOfFirst { it.id == lastGameId }
        return playable[(lastIndex + 1).mod(playable.size)]
    }
}

/** "1 Frage" / "5 Fragen" */
fun plural(count: Int, one: String, many: String): String = if (count == 1) "1 $one" else "$count $many"
