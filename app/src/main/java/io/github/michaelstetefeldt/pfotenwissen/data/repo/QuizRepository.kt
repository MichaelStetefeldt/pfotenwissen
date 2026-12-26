package io.github.michaelstetefeldt.pfotenwissen.data.repo

import androidx.room.withTransaction
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.SourceLink
import io.github.michaelstetefeldt.pfotenwissen.core.learn.AnswerOrder
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Candidate
import io.github.michaelstetefeldt.pfotenwissen.core.learn.DayActivity
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Leitner
import io.github.michaelstetefeldt.pfotenwissen.core.learn.ReviewState
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionBuilder
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import io.github.michaelstetefeldt.pfotenwissen.core.learn.WeeklyGoal
import io.github.michaelstetefeldt.pfotenwissen.data.db.ActivityDayEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CategoryEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.MAX_SQL_ARGS
import io.github.michaelstetefeldt.pfotenwissen.data.db.ProgressEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.QuestionEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TagEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Wall clock and local calendar day; replaceable in tests. */
interface AppClock {
    fun now(): Long
    fun today(): Long

    companion object {
        val System: AppClock = object : AppClock {
            override fun now(): Long = java.lang.System.currentTimeMillis()
            override fun today(): Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        }
    }
}

/** A question as shown on screen: options already shuffled, correct options as display indices. */
data class QuizQuestion(
    val id: String,
    val categoryId: String,
    val categoryTitle: String,
    val text: String,
    val options: List<String>,
    val correct: Set<Int>,
    val explanation: String,
    val nuance: String?,
    val source: String?,
    val difficulty: Int,
    val tags: List<String>,
    /** Original answer index for each shown option - kept so that a round can be restored exactly. */
    val answerOrder: List<Int> = options.indices.toList(),
    /** Background article that explains this question ("Mehr dazu"), if there is one. */
    val article: ArticleRef? = null,
    /** Links for [source], from the question's own pack; empty if there are none. */
    val sourceLinks: List<SourceLink> = emptyList(),
) {
    val isMulti: Boolean get() = correct.size > 1
}

data class BoxStats(val counts: IntArray, val total: Int) {
    /** counts[0] = never answered, counts[1..5] = compartments. */
    val answered: Int get() = total - counts[0]
    val safe: Int get() = (Leitner.SAFE_BOX..Leitner.MAX_BOX).sumOf { counts[it] }

    override fun equals(other: Any?): Boolean = other is BoxStats && other.total == total && other.counts.contentEquals(counts)
    override fun hashCode(): Int = 31 * counts.contentHashCode() + total
}

data class CategoryStat(val id: String, val title: String, val total: Int, val answered: Int, val safe: Int)

data class TagOption(val id: String, val label: String, val count: Int)

class QuizRepository(private val db: AppDatabase, private val clock: AppClock) {

    private val questions = db.questionDao()
    private val progress = db.progressDao()
    private val activity = db.activityDao()

    suspend fun buildRound(
        topicId: String,
        mode: SessionMode,
        focus: Focus,
        categoryId: String?,
        size: Int,
        seed: Long,
        practiceWeakestIfNothingDue: Boolean = false,
    ): List<QuizQuestion> = withContext(Dispatchers.IO) {
        val random = Random(seed)
        val all = questions.forTopic(topicId)
        val pool = all.filter { q ->
            if (categoryId != null) q.categoryId == categoryId else focus.matches(q.tags, q.categoryId, q.difficulty)
        }
        val states = progress.forTopic(topicId).associateBy { it.questionId }
        val candidates = pool.map { Candidate(it.id, it.difficulty, states[it.id]?.toState()) }
        var ids = SessionBuilder.build(candidates, mode, size, clock.today(), random)
        if (ids.isEmpty() && mode == SessionMode.REVIEW && practiceWeakestIfNothingDue) {
            ids = SessionBuilder.weakest(candidates, size, random)
        }
        val byId = pool.associateBy { it.id }
        val titles = db.contentDao().categories(topicId).associate { it.id to it.title }
        withArticles(ids.mapNotNull { byId[it] }.map { it.toQuiz(titles[it.categoryId] ?: it.categoryId, AnswerOrder.shuffled(it.answers.size, random)) })
    }

    /** Adds the "Mehr dazu" article to each question that has one (first in the authors' order). */
    private suspend fun withArticles(questions: List<QuizQuestion>): List<QuizQuestion> {
        if (questions.isEmpty()) return questions
        val links = questions.map { it.id }.chunked(MAX_SQL_ARGS).flatMap { db.articleDao().linksFor(it) }
        val first = mutableMapOf<String, ArticleRef>()
        links.forEach { first.putIfAbsent(it.questionId, ArticleRef(it.articleId, it.title)) }
        return questions.map { q -> first[q.id]?.let { q.copy(article = it) } ?: q }
    }

    /**
     * The same round again - same questions, same answer order - after Android ended the app in the
     * background. Null if a question is gone or has a different number of answers by now (e.g. after a
     * pack update); then the caller starts a new round instead.
     */
    suspend fun restoreRound(ids: List<String>, answerOrders: List<List<Int>>): List<QuizQuestion>? = withContext(Dispatchers.IO) {
        if (ids.isEmpty() || ids.size != answerOrders.size || ids.size > MAX_SQL_ARGS) return@withContext null
        val byId = questions.byIds(ids).associateBy { it.id }
        val titles = mutableMapOf<String, Map<String, String>>()
        val restored = ids.mapIndexed { i, id ->
            val q = byId[id] ?: return@withContext null
            val order = answerOrders[i]
            if (order.sorted() != q.answers.indices.toList()) return@withContext null
            val categoryTitles = titles.getOrPut(q.topicId) { db.contentDao().categories(q.topicId).associate { it.id to it.title } }
            q.toQuiz(categoryTitles[q.categoryId] ?: q.categoryId, AnswerOrder(order))
        }
        withArticles(restored)
    }

    /** Number of due questions in the flashcard box (respects the focus). */
    fun observeDueCount(topicId: String, focus: Focus): Flow<Int> =
        combine(
            questions.observeMeta(topicId),
            progress.observeForTopic(topicId),
            questions.observeQuestionTags(topicId),
        ) { meta, states, tagRows ->
            val today = clock.today()
            val byId = states.associateBy { it.questionId }
            val tagsById = tagRows.groupBy({ it.questionId }, { it.tagId })
            meta.count { m ->
                val p = byId[m.id] ?: return@count false
                Leitner.isDue(p.toState(), today) && focus.matches(tagsById[m.id].orEmpty(), m.categoryId, m.difficulty)
            }
        }

    fun observeBoxStats(topicId: String): Flow<BoxStats> =
        combine(questions.observeMeta(topicId), progress.observeForTopic(topicId)) { meta, states ->
            val boxes = states.associate { it.questionId to it.box }
            val counts = IntArray(Leitner.MAX_BOX + 1)
            meta.forEach { counts[(boxes[it.id] ?: 0).coerceIn(0, Leitner.MAX_BOX)]++ }
            BoxStats(counts, meta.size)
        }

    fun observeCategoryStats(topicId: String): Flow<List<CategoryStat>> =
        combine(
            db.contentDao().observeCategories(topicId),
            questions.observeMeta(topicId),
            progress.observeForTopic(topicId),
        ) { categories: List<CategoryEntity>, meta, states ->
            val boxes = states.associate { it.questionId to it.box }
            val byCategory = meta.groupBy { it.categoryId }
            categories.map { c ->
                val items = byCategory[c.id].orEmpty()
                CategoryStat(
                    id = c.id,
                    title = c.title,
                    total = items.size,
                    answered = items.count { (boxes[it.id] ?: 0) > 0 },
                    safe = items.count { (boxes[it.id] ?: 0) >= Leitner.SAFE_BOX },
                )
            }.filter { it.total > 0 }
        }

    /** Tags available in a topic with the number of questions per tag, for the focus screen. */
    suspend fun tagOptions(topicId: String): List<TagOption> = withContext(Dispatchers.IO) {
        val labels = tagLabels()
        questions.forTopic(topicId).flatMap { it.tags }.groupingBy { it }.eachCount()
            .map { (id, n) -> TagOption(id, labels[id] ?: id, n) }
            .sortedWith(compareByDescending<TagOption> { it.count }.thenBy { it.label })
    }

    suspend fun countMatching(topicId: String, focus: Focus): Int = withContext(Dispatchers.IO) {
        questions.forTopic(topicId).count { focus.matches(it.tags, it.categoryId, it.difficulty) }
    }

    private suspend fun tagLabels(): Map<String, String> = db.contentDao().tags().associate { it.id to it.label }

    fun observeTags(): Flow<Map<String, String>> = db.contentDao().observeTags().map { list: List<TagEntity> ->
        list.associate { it.id to it.label }
    }

    suspend fun recordAnswer(questionId: String, correct: Boolean) = withContext(Dispatchers.IO) {
        val today = clock.today()
        val now = clock.now()
        db.withTransaction {
            val before = progress.get(questionId)?.toState()
            val next = Leitner.next(before, correct, today)
            progress.upsert(
                ProgressEntity(questionId, next.box, next.dueDay, next.seen, next.correct, next.wrong, now),
            )
            val day = activity.get(today) ?: ActivityDayEntity(today, 0, 0, 0)
            activity.upsert(day.copy(questions = day.questions + 1, correct = day.correct + if (correct) 1 else 0))
        }
    }

    suspend fun recordGamePlayed() = withContext(Dispatchers.IO) {
        val today = clock.today()
        db.withTransaction {
            val day = activity.get(today) ?: ActivityDayEntity(today, 0, 0, 0)
            activity.upsert(day.copy(games = day.games + 1))
        }
    }

    fun observeWeeks(goalDays: Flow<Int>, weeks: Int): Flow<List<WeeklyGoal.Week>> =
        combine(activity.observeAll(), goalDays) { days, goal ->
            WeeklyGoal.history(clock.today(), days.map { DayActivity(it.epochDay, it.questions, it.correct, it.games) }, goal, weeks)
        }

    fun observeTotals(): Flow<Totals> = activity.observeAll().map { days ->
        Totals(
            answered = days.sumOf { it.questions },
            correct = days.sumOf { it.correct },
            games = days.sumOf { it.games },
        )
    }

    fun today(): Long = clock.today()

    /**
     * "Lernfortschritt zurücksetzen": answers, active days, game results, read articles and ticked exercise steps.
     * Comments are the user's own words and stay (they can delete them separately).
     */
    suspend fun resetProgress() = withContext(Dispatchers.IO) {
        db.withTransaction {
            progress.clear()
            activity.clear()
            db.gameDao().clearResults()
            db.articleDao().clearReads()
            db.exerciseDao().clearAllDone()
        }
    }

    private fun QuestionEntity.toQuiz(categoryTitle: String, order: AnswerOrder): QuizQuestion {
        return QuizQuestion(
            id = id,
            categoryId = categoryId,
            categoryTitle = categoryTitle,
            text = text,
            options = order.order.map { answers[it] },
            correct = correct.map { order.toDisplay(it) }.toSet(),
            explanation = explanation,
            nuance = nuance,
            source = source,
            difficulty = difficulty,
            tags = tags,
            answerOrder = order.order,
            // Links the app cannot read cost only the links: the source stays as text.
            sourceLinks = sourceLinks?.let { runCatching { ContentJson.decodeSourceLinks(it) }.getOrNull() }.orEmpty(),
        )
    }
}

data class Totals(val answered: Int, val correct: Int, val games: Int)

internal fun ProgressEntity.toState() = ReviewState(box, dueDay, seen, correct, wrong)
