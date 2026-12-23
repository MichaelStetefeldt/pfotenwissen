package io.github.michaelstetefeldt.pfotenwissen.data.content

import androidx.room.withTransaction
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameItemCodec
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.ArticleEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.ArticleQuestionEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.CategoryEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameItemEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.IdOwner
import io.github.michaelstetefeldt.pfotenwissen.data.db.MAX_SQL_ARGS
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.QuestionEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.QuestionTagEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TagEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity

/** A pack reuses ids that belong to another installed pack; nothing was changed. */
class ForeignIdException(message: String) : IllegalStateException(message)

/**
 * Writes a validated pack into the database in one transaction: either the whole pack is
 * replaced or nothing changes. Learning progress, read articles and comments are untouched (they are
 * keyed by question or article id).
 *
 * Item ids are owned by the pack that brought them. A pack that reuses another pack's ids is
 * refused: otherwise it would silently take over those questions (and removing it would delete them).
 */
class ContentImporter(private val db: AppDatabase) {

    suspend fun import(pack: ContentPack, origin: PackOrigin, sourceUrl: String?, now: Long) {
        val topicId = pack.topic.id
        val questions = pack.questions.map { q ->
            QuestionEntity(
                id = q.id,
                packId = pack.id,
                topicId = topicId,
                categoryId = q.category,
                text = q.question.trim(),
                answers = q.answers.map { it.trim() },
                correct = q.correct,
                explanation = q.explanation.trim(),
                nuance = q.nuance?.trim()?.takeIf { it.isNotEmpty() },
                source = q.source?.trim()?.takeIf { it.isNotEmpty() },
                difficulty = q.difficulty,
                tags = q.tags,
            )
        }
        val questionTags = pack.questions.flatMap { q -> q.tags.distinct().map { QuestionTagEntity(q.id, it) } }
        val games = buildList {
            pack.games.truefalse.forEach {
                add(GameItemEntity(it.id, pack.id, topicId, it.category, GameContentKind.TRUE_FALSE.key, GameItemCodec.encode(it), it.tags))
            }
            pack.games.pairs.forEach {
                add(GameItemEntity(it.id, pack.id, topicId, it.category, GameContentKind.PAIRS.key, GameItemCodec.encode(it), it.tags))
            }
            pack.games.categorize.forEach {
                add(GameItemEntity(it.id, pack.id, topicId, it.category, GameContentKind.CATEGORIZE.key, GameItemCodec.encode(it), it.tags))
            }
            pack.games.sequences.forEach {
                add(GameItemEntity(it.id, pack.id, topicId, it.category, GameContentKind.SEQUENCE.key, GameItemCodec.encode(it), it.tags))
            }
            pack.games.scenarios.forEach {
                add(GameItemEntity(it.id, pack.id, topicId, it.category, GameContentKind.SCENARIO.key, GameItemCodec.encode(it), it.tags))
            }
        }
        val articles = pack.articles.mapIndexed { i, a ->
            val body = a.body()
            ArticleEntity(
                id = a.id,
                packId = pack.id,
                topicId = topicId,
                categoryId = a.category,
                title = a.title.trim(),
                teaser = a.teaser.trim(),
                body = ContentJson.encodeArticleBody(body),
                tags = a.tags,
                sortOrder = i,
                words = body.shortWords,
            )
        }
        val articleLinks = pack.articles.flatMap { a -> a.questions.distinct().map { ArticleQuestionEntity(a.id, it) } }
        // Tags used by items but not labelled by the pack get their id as label.
        val usedTags = (pack.questions.flatMap { it.tags } + games.flatMap { it.tags } + articles.flatMap { it.tags }).toSet()
        val tags = (pack.tags.keys + usedTags).map { TagEntity(it, pack.tags[it] ?: it) }

        db.withTransaction {
            val content = db.contentDao()
            val questionDao = db.questionDao()
            val gameDao = db.gameDao()
            val articleDao = db.articleDao()

            val foreign = buildList<IdOwner> {
                questions.map { it.id }.chunked(MAX_SQL_ARGS).forEach { addAll(questionDao.ownedByOtherPacks(it, pack.id)) }
                games.map { it.id }.chunked(MAX_SQL_ARGS).forEach { addAll(gameDao.ownedByOtherPacks(it, pack.id)) }
                articles.map { it.id }.chunked(MAX_SQL_ARGS).forEach { addAll(articleDao.ownedByOtherPacks(it, pack.id)) }
            }
            if (foreign.isNotEmpty()) {
                val owners = foreign.map { it.packId }.distinct().map { content.pack(it)?.title ?: it }
                throw ForeignIdException(
                    "${foreign.size} Einträge haben IDs, die schon zu „${owners.joinToString("“, „")}“ gehören " +
                        "(z. B. ${foreign.first().id}). Ein Paket braucht eigene IDs – es wurde nichts geändert.",
                )
            }
            val previous = content.pack(pack.id)

            content.upsertTopic(TopicEntity(topicId, pack.topic.title, pack.topic.description, pack.topic.icon))
            content.upsertCategories(
                pack.categories.mapIndexed { i, c -> CategoryEntity(topicId, c.id, c.title, c.description, i) },
            )
            content.upsertTags(tags)
            questionDao.deleteTagsForPack(pack.id)
            questionDao.deleteForPack(pack.id)
            gameDao.deleteForPack(pack.id)
            articleDao.deleteLinksForPack(pack.id)
            articleDao.deleteForPack(pack.id)
            questionDao.insertAll(questions)
            questionDao.insertTags(questionTags)
            gameDao.insertAll(games)
            articleDao.insertAll(articles)
            articleDao.insertLinks(articleLinks)
            content.upsertPack(
                PackEntity(
                    id = pack.id,
                    topicId = topicId,
                    title = pack.title,
                    description = pack.description,
                    version = pack.version,
                    origin = origin,
                    sourceUrl = sourceUrl,
                    installedAt = now,
                    questionCount = questions.size,
                    gameItemCount = games.size,
                    articleCount = articles.size,
                ),
            )
            content.deleteUnusedCategories(topicId)
            // The pack moved to another topic: tidy up the old one like an uninstall would.
            if (previous != null && previous.topicId != topicId) removeTopicIfUnused(previous.topicId)
        }
    }

    suspend fun uninstall(packId: String) {
        db.withTransaction {
            val content = db.contentDao()
            val pack = content.pack(packId) ?: return@withTransaction
            db.questionDao().deleteTagsForPack(packId)
            db.questionDao().deleteForPack(packId)
            db.gameDao().deleteForPack(packId)
            db.articleDao().deleteLinksForPack(packId)
            db.articleDao().deleteForPack(packId)
            content.deletePack(packId)
            removeTopicIfUnused(pack.topicId)
        }
    }

    /** Call inside a transaction. */
    private suspend fun removeTopicIfUnused(topicId: String) {
        val content = db.contentDao()
        if (content.packCount(topicId) == 0) {
            content.deleteCategories(topicId)
            content.deleteTopic(topicId)
        } else {
            content.deleteUnusedCategories(topicId)
        }
    }
}
