package io.github.michaelstetefeldt.pfotenwissen.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentCounts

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
    /** Added in database version 2; packs installed before have 0 until their next update. */
    @ColumnInfo(defaultValue = "0") val articleCount: Int = 0,
    /**
     * Added in database version 3, like [articleCount]. Like all counts here: the length of the imported pack's list,
     * never what was kept of it, so the index of the same version shows the same count and nothing is offered again.
     * A pack an app before 0.12 imported has 0 here: it dropped these lists, and the same version is fetched again
     * (see [contentCounts]).
     */
    @ColumnInfo(defaultValue = "0") val exerciseCount: Int = 0,
    /** Added in database version 3, see [exerciseCount]. */
    @ColumnInfo(defaultValue = "0") val synonymCount: Int = 0,
    /** Added in database version 3, see [exerciseCount]: the entries of the pack's `sourceLinks`. */
    @ColumnInfo(defaultValue = "0") val sourceLinkCount: Int = 0,
)

/** What the installed pack brought, for the update rule (`UpdatePlanner.statusFor`). */
val PackEntity.contentCounts: ContentCounts get() = ContentCounts(articleCount, exerciseCount, synonymCount, sourceLinkCount)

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
    /**
     * Links of [source] from the question's own pack, as JSON (see ContentJson.encodeSourceLinks); null if there are
     * none. Added in database version 3: questions imported before have none until their next update.
     */
    val sourceLinks: String? = null,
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

/** A background article ("Wissen"); [body] is the readable part as JSON (see ArticleBody). */
@Entity(
    tableName = "articles",
    indices = [Index("packId"), Index(value = ["topicId", "categoryId"])],
)
data class ArticleEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val topicId: String,
    val categoryId: String,
    val title: String,
    val teaser: String,
    val body: String,
    val tags: List<String>,
    /** Position within the pack, so the app lists articles in the authors' order. */
    val sortOrder: Int,
    /** Words of the short part, for "about N minutes". */
    val words: Int,
)

/** Which question links to which article ("Mehr dazu" under the explanation). */
@Entity(tableName = "article_questions", primaryKeys = ["articleId", "questionId"], indices = [Index("questionId")])
data class ArticleQuestionEntity(
    val articleId: String,
    val questionId: String,
)

/** User data: when an article was first read. Kept across pack updates (keyed by article id only). */
@Entity(tableName = "article_reads")
data class ArticleReadEntity(
    @PrimaryKey val articleId: String,
    val readAt: Long,
)

/**
 * User data: a comment or different opinion, kept on the device until the user hands it over.
 * [context] is a snapshot of what the comment refers to, so it stays understandable after content updates.
 */
@Entity(tableName = "comments", indices = [Index(value = ["targetType", "targetId"])])
data class CommentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** [CommentTarget.key] */
    val targetType: String,
    /** Question, article or exercise id; null for comments about the app. */
    val targetId: String?,
    /** Original index of the answer the comment is about (questions only); null = the question in general. */
    val answerIndex: Int?,
    val context: String,
    /** The answer text at the time of writing (questions only). */
    val answerText: String?,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** When it was last handed over (GitHub or "Teilen"); null = not yet. Editing resets it. */
    val sentAt: Long?,
)

enum class CommentTarget(val key: String) {
    QUESTION("question"),
    ARTICLE("article"),
    EXERCISE("exercise"),
    APP("app");

    companion object {
        fun fromKey(key: String): CommentTarget = entries.firstOrNull { it.key == key } ?: APP
    }
}

data class ArticleRow(
    val id: String,
    val categoryId: String,
    val title: String,
    val teaser: String,
    val sortOrder: Int,
    val words: Int,
    val readAt: Long?,
)

data class ArticleLink(val questionId: String, val articleId: String, val title: String)

/** Id and title of an article, for links to it ("Passende Artikel" of an exercise). */
data class ArticleTitle(val id: String, val title: String)

/** A practical exercise ("Üben"); [body] is the rest of it as JSON (see ExerciseBody). Replaced with its pack. */
@Entity(
    tableName = "exercises",
    indices = [Index("packId"), Index(value = ["topicId", "categoryId"])],
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val topicId: String,
    val categoryId: String,
    val title: String,
    /** "Ziel", also the line in the list. */
    val goal: String,
    val body: String,
    /** Ids of the steps in their order, so the list can count "2 von 4" without reading [body]. */
    val stepIds: List<String>,
    /** Ids of the linked articles ("Passende Artikel"); those that do not exist are not shown. */
    val articleIds: List<String>,
    val tags: List<String>,
    /** Position within the pack, so the app lists exercises in the authors' order. */
    val sortOrder: Int,
)

/**
 * User data: a ticked step of an exercise. Keyed by exercise and step id alone (no pack), so no import or uninstall
 * touches it, like [ArticleReadEntity]. Only ticks of steps the exercise has today count; the others wait unseen in
 * case the step comes back.
 */
@Entity(tableName = "exercise_steps_done", primaryKeys = ["exerciseId", "stepId"])
data class ExerciseStepDoneEntity(
    val exerciseId: String,
    val stepId: String,
    val doneAt: Long,
)

/** An exercise as the list shows it: without its text, with its step ids for "2 von 4". */
data class ExerciseRow(
    val id: String,
    val categoryId: String,
    val title: String,
    val goal: String,
    val stepIds: List<String>,
)

/** One synonym group of a pack for the article search (see SynonymGroup); replaced with its pack. */
@Entity(tableName = "synonym_groups", primaryKeys = ["packId", "position"], indices = [Index("topicId")])
data class SynonymGroupEntity(
    val packId: String,
    /** Position within the pack. */
    val position: Int,
    val topicId: String,
    val terms: List<String>,
    /** SynonymGroup.to: empty if the terms lead to each other. */
    val targets: List<String>,
)

/** A synonym group as stored, with its lists still as JSON (see SynonymDao.observeForTopic). */
data class SynonymRow(val terms: String, val targets: String)
