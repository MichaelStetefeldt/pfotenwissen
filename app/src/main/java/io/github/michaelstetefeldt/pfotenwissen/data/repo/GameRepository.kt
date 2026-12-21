package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameItemCodec
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameItemEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameResultEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameScore
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class LoadedGameContent(
    val content: GameContent,
    /** False if the focus had too little content and everything of the topic is used instead. */
    val focusApplied: Boolean,
)

class GameRepository(
    private val db: AppDatabase,
    private val quiz: QuizRepository,
    private val clock: AppClock,
) {
    private val games = db.gameDao()

    suspend fun load(topicId: String, kind: GameContentKind, focus: Focus, minItems: Int): LoadedGameContent? =
        withContext(Dispatchers.IO) {
            val all = games.items(topicId, kind.key)
            if (all.isEmpty()) return@withContext null
            val focused = if (focus.isEmpty) all else all.filter { focus.matches(it.tags, it.categoryId, null) }
            val useFocus = !focus.isEmpty && focused.size >= minItems
            val chosen = if (useFocus || focus.isEmpty) focused else all
            if (chosen.size < minItems) return@withContext null
            LoadedGameContent(decode(kind, chosen), focusApplied = useFocus)
        }

    private fun decode(kind: GameContentKind, items: List<GameItemEntity>): GameContent = when (kind) {
        GameContentKind.TRUE_FALSE -> GameContent.TrueFalse(items.map { GameItemCodec.decodeTrueFalse(it.payload) })
        GameContentKind.PAIRS -> GameContent.Pairs(items.map { GameItemCodec.decodePair(it.payload) })
        GameContentKind.CATEGORIZE -> GameContent.Categorize(items.map { GameItemCodec.decodeCategorize(it.payload) })
        GameContentKind.SEQUENCE -> GameContent.Sequences(items.map { GameItemCodec.decodeSequence(it.payload) })
        GameContentKind.SCENARIO -> GameContent.Scenarios(items.map { GameItemCodec.decodeScenario(it.payload) })
    }

    fun observeCounts(topicId: String): Flow<Map<GameContentKind, Int>> = games.observeCounts(topicId).map { rows ->
        rows.mapNotNull { row -> GameContentKind.fromKey(row.kind)?.let { it to row.count } }.toMap()
    }

    fun observeBests(): Flow<Map<String, GameScore>> = games.observeScores().map { rows ->
        rows.groupBy { it.gameId }.mapValues { (_, scores) -> scores.maxWith(BEST_FIRST) }
    }

    suspend fun best(gameId: String): GameScore? = withContext(Dispatchers.IO) { games.scores(gameId).maxWithOrNull(BEST_FIRST) }

    /** Stores the result and counts the game for the weekly goal. Returns true for a new personal best. */
    suspend fun record(gameId: String, score: Int, maxScore: Int, durationMs: Long): Boolean = withContext(Dispatchers.IO) {
        val previous = best(gameId)
        games.insertResult(GameResultEntity(gameId = gameId, playedAt = clock.now(), score = score, maxScore = maxScore, durationMs = durationMs))
        quiz.recordGamePlayed()
        previous != null && maxScore > 0 && BEST_FIRST.compare(GameScore(gameId, score, maxScore), previous) > 0
    }

    private companion object {
        /**
         * Better share first ("6 von 6" beats "7 von 10"), then more points. Compared as cross products,
         * so there is no rounding.
         */
        val BEST_FIRST = Comparator<GameScore> { a, b ->
            val share = (a.score.toLong() * b.maxScore).compareTo(b.score.toLong() * a.maxScore)
            if (share != 0) share else a.score.compareTo(b.score)
        }
    }
}
