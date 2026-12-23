package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.ArticleReadEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.ArticleRow
import io.github.michaelstetefeldt.pfotenwissen.data.db.MAX_SQL_ARGS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class ArticleListItem(
    val id: String,
    val title: String,
    val teaser: String,
    val minutes: Int,
    val read: Boolean,
)

/** The articles of one chapter, in the authors' order. */
data class ArticleChapter(val categoryId: String, val title: String, val articles: List<ArticleListItem>)

data class Article(
    val id: String,
    val topicId: String,
    val categoryTitle: String,
    val title: String,
    val teaser: String,
    val body: ArticleBody,
    val minutes: Int,
)

/** Where "Mehr dazu" under an explanation leads. */
data class ArticleRef(val id: String, val title: String)

/** Background articles ("Wissen") and whether they have been read. */
class ArticleRepository(private val db: AppDatabase, private val clock: AppClock) {
    private val articles = db.articleDao()

    fun observeChapters(topicId: String): Flow<List<ArticleChapter>> =
        combine(articles.observeForTopic(topicId), db.contentDao().observeCategories(topicId)) { rows, categories ->
            val byCategory = rows.groupBy { it.categoryId }
            val known = categories.mapNotNull { c ->
                byCategory[c.id]?.let { list -> ArticleChapter(c.id, c.title, list.map { it.toItem() }) }
            }
            val orphans = rows.filter { row -> categories.none { it.id == row.categoryId } }
            if (orphans.isEmpty()) known else known + ArticleChapter("", "Weitere", orphans.map { it.toItem() })
        }

    /** A row that cannot be read (should be impossible after validation) shows as "not found" instead of crashing. */
    fun observeArticle(id: String): Flow<Article?> = articles.observe(id).catch { emit(null) }.map { e ->
        if (e == null) return@map null
        val title = withContext(Dispatchers.IO) { db.contentDao().categories(e.topicId) }.firstOrNull { it.id == e.categoryId }?.title.orEmpty()
        Article(
            id = e.id,
            topicId = e.topicId,
            categoryTitle = title,
            title = e.title,
            teaser = e.teaser,
            body = ContentJson.decodeArticleBody(e.body),
            minutes = minutesFor(e.words),
        )
    }

    fun observeRead(id: String): Flow<Boolean> = articles.observeReadAt(id).map { it != null }

    suspend fun markRead(id: String) = withContext(Dispatchers.IO) { articles.markRead(ArticleReadEntity(id, clock.now())) }

    /** First article (authors' order) per question, for the given question ids. */
    suspend fun linksFor(questionIds: List<String>): Map<String, ArticleRef> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, ArticleRef>()
        questionIds.distinct().chunked(MAX_SQL_ARGS).forEach { chunk ->
            articles.linksFor(chunk).forEach { link -> result.putIfAbsent(link.questionId, ArticleRef(link.articleId, link.title)) }
        }
        result
    }

    private fun ArticleRow.toItem() = ArticleListItem(id, title, teaser, minutesFor(words), read = readAt != null)

    companion object {
        /** Calm reading pace; rounded, at least one minute. */
        fun minutesFor(words: Int): Int = (words / 180.0).roundToInt().coerceAtLeast(1)
    }
}
