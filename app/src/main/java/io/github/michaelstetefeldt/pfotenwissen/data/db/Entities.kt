package io.github.michaelstetefeldt.pfotenwissen.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "topics")
data class TopicEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val icon: String,
)

enum class PackOrigin { BUNDLED, DOWNLOAD, FILE }

@Entity(tableName = "packs", indices = [Index("topicId")])
data class PackEntity(
    @PrimaryKey val id: String,
    val topicId: String,
    val title: String,
    val description: String,
    val version: Int,
    val origin: PackOrigin,
    /** Index URL the pack was downloaded from (null for bundled or file imports). */
    val sourceUrl: String?,
    val installedAt: Long,
    val questionCount: Int,
    val gameItemCount: Int,
)

@Entity(tableName = "categories", primaryKeys = ["topicId", "id"])
data class CategoryEntity(
    val topicId: String,
    val id: String,
    val title: String,
    val description: String,
    val sortOrder: Int,
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val label: String,
)

@Entity(
    tableName = "questions",
    indices = [Index("packId"), Index(value = ["topicId", "categoryId"])],
)
data class QuestionEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val topicId: String,
    val categoryId: String,
    val text: String,
    val answers: List<String>,
    val correct: List<Int>,
    val explanation: String,
    val nuance: String?,
    val source: String?,
    val difficulty: Int,
    val tags: List<String>,
)

@Entity(tableName = "question_tags", primaryKeys = ["questionId", "tagId"], indices = [Index("tagId")])
data class QuestionTagEntity(
    val questionId: String,
    val tagId: String,
)

@Entity(
    tableName = "game_items",
    indices = [Index("packId"), Index(value = ["topicId", "kind"])],
)
data class GameItemEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val topicId: String,
    val categoryId: String,
    /** [io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind.key] */
    val kind: String,
    /** The item as JSON (see GameItemCodec). */
    val payload: String,
    val tags: List<String>,
)

/** Learning progress per question; survives pack updates because it is keyed by the question id only. */
@Entity(tableName = "progress")
data class ProgressEntity(
    @PrimaryKey val questionId: String,
    val box: Int,
    val dueDay: Long,
    val seen: Int,
    @ColumnInfo(name = "correctCount") val correct: Int,
    @ColumnInfo(name = "wrongCount") val wrong: Int,
    val lastAnswered: Long,
)

@Entity(tableName = "activity_days")
data class ActivityDayEntity(
    @PrimaryKey val epochDay: Long,
    val questions: Int,
    @ColumnInfo(name = "correctCount") val correct: Int,
    val games: Int,
)

@Entity(tableName = "game_results", indices = [Index("gameId")])
data class GameResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameId: String,
    val playedAt: Long,
    val score: Int,
    val maxScore: Int,
    val durationMs: Long,
)

@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val url: String,
    val name: String,
    val enabled: Boolean,
    val builtIn: Boolean,
    val lastChecked: Long?,
    val lastError: String?,
)

data class QuestionMeta(val id: String, val categoryId: String, val difficulty: Int)

data class KindCount(val kind: String, val count: Int)

/** One game result, as needed to find the best one. */
data class GameScore(val gameId: String, val score: Int, val maxScore: Int) {
    /** "7 von 10": the maximum depends on the content that was dealt, so raw points are not comparable. */
    val label: String get() = "$score von $maxScore"
}
