package io.github.michaelstetefeldt.pfotenwissen.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ContentDao {
    @Query("SELECT * FROM topics ORDER BY title")
    fun observeTopics(): Flow<List<TopicEntity>>

    @Query("SELECT * FROM topics ORDER BY title")
    suspend fun topics(): List<TopicEntity>

    @Upsert
    suspend fun upsertTopic(topic: TopicEntity)

    @Query("DELETE FROM topics WHERE id = :id")
    suspend fun deleteTopic(id: String)

    @Query("SELECT * FROM packs ORDER BY title")
    fun observePacks(): Flow<List<PackEntity>>

    @Query("SELECT * FROM packs")
    suspend fun packs(): List<PackEntity>

    @Query("SELECT * FROM packs WHERE id = :id")
    suspend fun pack(id: String): PackEntity?

    @Query("SELECT * FROM packs WHERE id = :id")
    fun observePack(id: String): Flow<PackEntity?>

    @Upsert
    suspend fun upsertPack(pack: PackEntity)

    @Query("DELETE FROM packs WHERE id = :id")
    suspend fun deletePack(id: String)

    @Query("SELECT COUNT(*) FROM packs WHERE topicId = :topicId")
    suspend fun packCount(topicId: String): Int

    @Upsert
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Query("SELECT * FROM categories WHERE topicId = :topicId ORDER BY sortOrder, title")
    fun observeCategories(topicId: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE topicId = :topicId ORDER BY sortOrder, title")
    suspend fun categories(topicId: String): List<CategoryEntity>

    @Query("DELETE FROM categories WHERE topicId = :topicId")
    suspend fun deleteCategories(topicId: String)

    @Query(
        "DELETE FROM categories WHERE topicId = :topicId AND id NOT IN " +
            "(SELECT categoryId FROM questions WHERE topicId = :topicId UNION SELECT categoryId FROM game_items WHERE topicId = :topicId " +
            "UNION SELECT categoryId FROM articles WHERE topicId = :topicId UNION SELECT categoryId FROM exercises WHERE topicId = :topicId)",
    )
    suspend fun deleteUnusedCategories(topicId: String)

    @Upsert
    suspend fun upsertTags(tags: List<TagEntity>)

    @Query("SELECT * FROM tags")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun tags(): List<TagEntity>

    @Query("SELECT * FROM sources ORDER BY builtIn DESC, name")
    fun observeSources(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources")
    suspend fun sources(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE url = :url")
    suspend fun source(url: String): SourceEntity?

    @Upsert
    suspend fun upsertSource(source: SourceEntity)

    /** Column-targeted on purpose: does nothing if the source was deleted meanwhile, and keeps `enabled` as it is. */
    @Query("UPDATE sources SET name = :name, lastChecked = :checked, lastError = :error WHERE url = :url")
    suspend fun updateSourceCheck(url: String, name: String, checked: Long, error: String?)

    @Query("UPDATE sources SET enabled = :enabled WHERE url = :url")
    suspend fun setSourceEnabled(url: String, enabled: Boolean)

    @Query("DELETE FROM sources WHERE url = :url AND builtIn = 0")
    suspend fun deleteSource(url: String)
}

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions WHERE topicId = :topicId")
    suspend fun forTopic(topicId: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<QuestionEntity>

    @Query("SELECT id, categoryId, difficulty FROM questions WHERE topicId = :topicId")
    fun observeMeta(topicId: String): Flow<List<QuestionMeta>>

    @Query("SELECT COUNT(*) FROM questions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(questions: List<QuestionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTags(tags: List<QuestionTagEntity>)

    @Query("DELETE FROM question_tags WHERE questionId IN (SELECT id FROM questions WHERE packId = :packId)")
    suspend fun deleteTagsForPack(packId: String)

    @Query("DELETE FROM questions WHERE packId = :packId")
    suspend fun deleteForPack(packId: String)

    /** Which of [ids] already belong to another pack (at most [MAX_SQL_ARGS] ids per call). */
    @Query("SELECT id, packId FROM questions WHERE id IN (:ids) AND packId != :packId")
    suspend fun ownedByOtherPacks(ids: List<String>, packId: String): List<IdOwner>

    @Query("SELECT qt.questionId, qt.tagId FROM question_tags qt JOIN questions q ON q.id = qt.questionId WHERE q.topicId = :topicId")
    fun observeQuestionTags(topicId: String): Flow<List<QuestionTagEntity>>
}

@Dao
interface ProgressDao {
    @Query("SELECT p.* FROM progress p JOIN questions q ON q.id = p.questionId WHERE q.topicId = :topicId")
    suspend fun forTopic(topicId: String): List<ProgressEntity>

    @Query("SELECT p.* FROM progress p JOIN questions q ON q.id = p.questionId WHERE q.topicId = :topicId")
    fun observeForTopic(topicId: String): Flow<List<ProgressEntity>>

    @Query("SELECT * FROM progress WHERE questionId = :questionId")
    suspend fun get(questionId: String): ProgressEntity?

    @Upsert
    suspend fun upsert(progress: ProgressEntity)

    @Query("DELETE FROM progress")
    suspend fun clear()
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_days WHERE epochDay >= :fromDay ORDER BY epochDay")
    fun observeSince(fromDay: Long): Flow<List<ActivityDayEntity>>

    @Query("SELECT * FROM activity_days ORDER BY epochDay")
    fun observeAll(): Flow<List<ActivityDayEntity>>

    @Query("SELECT * FROM activity_days WHERE epochDay = :day")
    suspend fun get(day: Long): ActivityDayEntity?

    @Upsert
    suspend fun upsert(day: ActivityDayEntity)

    @Query("DELETE FROM activity_days")
    suspend fun clear()
}

@Dao
interface GameDao {
    @Query("SELECT * FROM game_items WHERE topicId = :topicId AND kind = :kind")
    suspend fun items(topicId: String, kind: String): List<GameItemEntity>

    @Query("SELECT kind, COUNT(*) AS count FROM game_items WHERE topicId = :topicId GROUP BY kind")
    fun observeCounts(topicId: String): Flow<List<KindCount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<GameItemEntity>)

    @Query("DELETE FROM game_items WHERE packId = :packId")
    suspend fun deleteForPack(packId: String)

    /** Which of [ids] already belong to another pack (at most [MAX_SQL_ARGS] ids per call). */
    @Query("SELECT id, packId FROM game_items WHERE id IN (:ids) AND packId != :packId")
    suspend fun ownedByOtherPacks(ids: List<String>, packId: String): List<IdOwner>

    @Insert
    suspend fun insertResult(result: GameResultEntity)

    @Query("SELECT gameId, score, maxScore FROM game_results WHERE maxScore > 0")
    fun observeScores(): Flow<List<GameScore>>

    @Query("SELECT gameId, score, maxScore FROM game_results WHERE gameId = :gameId AND maxScore > 0")
    suspend fun scores(gameId: String): List<GameScore>

    @Query("DELETE FROM game_results")
    suspend fun clearResults()
}

/** Result row: an item id and the pack it belongs to. */
data class IdOwner(val id: String, val packId: String)

/**
 * One exercise of a topic for the list ("Üben"), without its text, with its pack: the list shows Pfotenwissen's own
 * exercises first and names the pack of any other (see ExerciseRepository).
 */
data class ExerciseListRow(
    val id: String,
    val packId: String,
    val categoryId: String,
    val title: String,
    val goal: String,
    val stepIds: List<String>,
    /** [PackEntity.origin], [PackEntity.sourceUrl] and [PackEntity.title] of the pack; null if it is not there. */
    val packOrigin: PackOrigin?,
    val packSourceUrl: String?,
    val packTitle: String?,
)

/** SQLite on older Android versions allows at most 999 bound arguments per statement. */
const val MAX_SQL_ARGS = 900

@Dao
interface ArticleDao {
    @Insert
    suspend fun insertAll(articles: List<ArticleEntity>)

    @Insert
    suspend fun insertLinks(links: List<ArticleQuestionEntity>)

    @Query("DELETE FROM article_questions WHERE articleId IN (SELECT id FROM articles WHERE packId = :packId)")
    suspend fun deleteLinksForPack(packId: String)

    @Query("DELETE FROM articles WHERE packId = :packId")
    suspend fun deleteForPack(packId: String)

    /** Article ids already used by other packs (see the importer). */
    @Query("SELECT id, packId FROM articles WHERE id IN (:ids) AND packId != :packId")
    suspend fun ownedByOtherPacks(ids: List<String>, packId: String): List<IdOwner>

    @Query(
        "SELECT a.id, a.categoryId, a.title, a.teaser, a.sortOrder, a.words, r.readAt FROM articles a " +
            "LEFT JOIN article_reads r ON r.articleId = a.id WHERE a.topicId = :topicId ORDER BY a.packId, a.sortOrder",
    )
    fun observeForTopic(topicId: String): Flow<List<ArticleRow>>

    /** Whole articles including the text, for the search index. */
    @Query("SELECT * FROM articles WHERE topicId = :topicId ORDER BY packId, sortOrder")
    fun observeWithBodyForTopic(topicId: String): Flow<List<ArticleEntity>>

    @Query("SELECT * FROM articles WHERE id = :id")
    fun observe(id: String): Flow<ArticleEntity?>

    @Query("SELECT readAt FROM article_reads WHERE articleId = :id")
    fun observeReadAt(id: String): Flow<Long?>

    /** The first article (in the authors' order) for each of the given questions. */
    @Query(
        "SELECT l.questionId, a.id AS articleId, a.title FROM article_questions l JOIN articles a ON a.id = l.articleId " +
            "WHERE l.questionId IN (:questionIds) ORDER BY a.packId, a.sortOrder",
    )
    suspend fun linksFor(questionIds: List<String>): List<ArticleLink>

    /** Keeps the first reading time. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markRead(read: ArticleReadEntity)

    @Query("DELETE FROM article_reads")
    suspend fun clearReads()

    /** Id and title of those of [ids] that exist, in no particular order (at most [MAX_SQL_ARGS] ids). */
    @Query("SELECT id, title FROM articles WHERE id IN (:ids)")
    fun observeTitlesFor(ids: List<String>): Flow<List<ArticleTitle>>
}

@Dao
interface ExerciseDao {
    @Insert
    suspend fun insertAll(exercises: List<ExerciseEntity>)

    @Query("DELETE FROM exercises WHERE packId = :packId")
    suspend fun deleteForPack(packId: String)

    /** Exercise ids already used by other packs (at most [MAX_SQL_ARGS] ids per call, see the importer). */
    @Query("SELECT id, packId FROM exercises WHERE id IN (:ids) AND packId != :packId")
    suspend fun ownedByOtherPacks(ids: List<String>, packId: String): List<IdOwner>

    /**
     * The exercises of a topic without their text, in the authors' order, each with where its pack came from - in one
     * query, so both always match.
     */
    @Query(
        "SELECT e.id, e.packId, e.categoryId, e.title, e.goal, e.stepIds, p.origin AS packOrigin, p.sourceUrl AS packSourceUrl, " +
            "p.title AS packTitle FROM exercises e LEFT JOIN packs p ON p.id = e.packId WHERE e.topicId = :topicId ORDER BY e.packId, e.sortOrder",
    )
    fun observeRowsForTopic(topicId: String): Flow<List<ExerciseListRow>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observe(id: String): Flow<ExerciseEntity?>

    /** Every ticked step, also of steps and exercises that are gone: callers keep those of today's steps. */
    @Query("SELECT * FROM exercise_steps_done")
    fun observeAllDone(): Flow<List<ExerciseStepDoneEntity>>

    /** The ticked steps of one exercise, also of steps it no longer has. */
    @Query("SELECT stepId FROM exercise_steps_done WHERE exerciseId = :exerciseId")
    fun observeDone(exerciseId: String): Flow<List<String>>

    /** Keeps the first time a step was ticked. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markDone(done: ExerciseStepDoneEntity)

    @Query("DELETE FROM exercise_steps_done WHERE exerciseId = :exerciseId AND stepId = :stepId")
    suspend fun unmark(exerciseId: String, stepId: String)

    /** "Übung zurücksetzen": every tick of the exercise, also of steps it no longer has. */
    @Query("DELETE FROM exercise_steps_done WHERE exerciseId = :exerciseId")
    suspend fun clearDone(exerciseId: String)

    @Query("DELETE FROM exercise_steps_done")
    suspend fun clearAllDone()
}

@Dao
interface SynonymDao {
    @Insert
    suspend fun insertAll(groups: List<SynonymGroupEntity>)

    @Query("DELETE FROM synonym_groups WHERE packId = :packId")
    suspend fun deleteForPack(packId: String)

    /**
     * The synonym groups of all packs of a topic, by pack and then position. Their lists come as JSON on purpose: so a
     * row that cannot be read only costs its own group instead of breaking the search (see ArticleRepository).
     */
    @Query("SELECT terms, targets FROM synonym_groups WHERE topicId = :topicId ORDER BY packId, position")
    fun observeForTopic(topicId: String): Flow<List<SynonymRow>>
}

@Dao
interface CommentDao {
    @Insert
    suspend fun insert(comment: CommentEntity): Long

    @Query("UPDATE comments SET text = :text, answerIndex = :answerIndex, answerText = :answerText, updatedAt = :now, sentAt = NULL WHERE id = :id")
    suspend fun update(id: Long, text: String, answerIndex: Int?, answerText: String?, now: Long)

    @Query("DELETE FROM comments WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM comments ORDER BY (sentAt IS NOT NULL), updatedAt DESC")
    fun observeAll(): Flow<List<CommentEntity>>

    @Query("SELECT * FROM comments WHERE id = :id")
    suspend fun get(id: Long): CommentEntity?

    @Query("SELECT COUNT(*) FROM comments WHERE targetType = :type AND targetId = :targetId")
    fun observeCountFor(type: String, targetId: String): Flow<Int>

    @Query("UPDATE comments SET sentAt = :now WHERE id IN (:ids)")
    suspend fun markSent(ids: List<Long>, now: Long)

    @Query("UPDATE comments SET sentAt = NULL WHERE id = :id")
    suspend fun markUnsent(id: Long)

    /**
     * Packs ("id vN") that own the given questions, articles and exercises - only those go into a hand-over. Each id is
     * looked up among its own kind: ids are unique per kind only, so an exercise of a private pack may have the id of
     * an official article. The lists together hold at most [MAX_SQL_ARGS] ids.
     */
    @Query(
        "SELECT DISTINCT p.id || ' v' || p.version FROM packs p WHERE p.id IN " +
            "(SELECT packId FROM questions WHERE id IN (:questions) UNION ALL SELECT packId FROM articles WHERE id IN (:articles) " +
            "UNION ALL SELECT packId FROM exercises WHERE id IN (:exercises)) ORDER BY p.id",
    )
    suspend fun packLabelsFor(questions: List<String>, articles: List<String>, exercises: List<String>): List<String>
}
