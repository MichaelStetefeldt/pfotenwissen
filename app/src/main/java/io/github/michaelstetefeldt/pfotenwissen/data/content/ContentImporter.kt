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
import io.github.michaelstetefeldt.pfotenwissen.data.db.ExerciseEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameItemEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.IdOwner
import io.github.michaelstetefeldt.pfotenwissen.data.db.MAX_SQL_ARGS
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.QuestionEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.QuestionTagEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.SynonymGroupEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TagEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity

/** A pack reuses ids that belong to another installed pack; nothing was changed. */
class ForeignIdException(message: String) : IllegalStateException(message)

/**
 * Writes a validated pack into the database in one transaction: either the whole pack is
 * replaced or nothing changes. Learning progress, read articles, ticked exercise steps and comments are untouched
 * (they are keyed by question, article or exercise id).
 *
 * Item ids are owned by the pack that brought them. A pack that reuses another pack's ids is
 * refused: otherwise it would silently take over those questions (and removing it would delete them).
 *
 * The links of the sources are looked up here, once, in the pack's own [ContentPack.sourceLinks] only: another pack
 * that names the same source cannot change where it leads.
 */
class ContentImporter(private val db: AppDatabase) {

    suspend fun import(pack: ContentPack, origin: PackOrigin, sourceUrl: String?, now: Long) {
        val topicId = pack.topic.id
        // Validated packs name each source once; should one come twice, the last entry counts.
        val links = pack.sourceLinks.associate { it.source to it.links }
        val questions = pack.questions.map { q ->
            val source = q.source?.trim()?.takeIf { it.isNotEmpty() }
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
                source = source,
                difficulty = q.difficulty,
                tags = q.tags,
                // By the text as stored and shown: trimmed, like the validator counts it.
                sourceLinks = source?.let { links[it] }?.takeIf { it.isNotEmpty() }?.let { ContentJson.encodeSourceLinks(it) },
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
            val body = a.body(links)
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
        val exercises = pack.exercises.mapIndexed { i, e ->
            ExerciseEntity(
                id = e.id,
                packId = pack.id,
                topicId = topicId,
                categoryId = e.category,
                title = e.title.trim(),
                goal = e.goal.trim(),
                body = ContentJson.encodeExerciseBody(e.body(links)),
                stepIds = e.steps.map { it.id },
                articleIds = e.articles.distinct(),
                tags = e.tags,
                sortOrder = i,
            )
        }
        val synonyms = pack.synonyms.mapIndexed { i, g -> SynonymGroupEntity(pack.id, i, topicId, g.terms, g.to) }
        // Tags used by items but not labelled by the pack get their id as label.
        val usedTags = (pack.questions.flatMap { it.tags } + games.flatMap { it.tags } + articles.flatMap { it.tags } + exercises.flatMap { it.tags }).toSet()
        val tags = (pack.tags.keys + usedTags).map { TagEntity(it, pack.tags[it] ?: it) }

        db.withTransaction {
            val content = db.contentDao()
            val questionDao = db.questionDao()
            val gameDao = db.gameDao()
            val articleDao = db.articleDao()
            val exerciseDao = db.exerciseDao()
            val synonymDao = db.synonymDao()

            val foreign = buildList<IdOwner> {
                questions.map { it.id }.chunked(MAX_SQL_ARGS).forEach { addAll(questionDao.ownedByOtherPacks(it, pack.id)) }
                games.map { it.id }.chunked(MAX_SQL_ARGS).forEach { addAll(gameDao.ownedByOtherPacks(it, pack.id)) }
                articles.map { it.id }.chunked(MAX_SQL_ARGS).forEach { addAll(articleDao.ownedByOtherPacks(it, pack.id)) }
                exercises.map { it.id }.chunked(MAX_SQL_ARGS).forEach { addAll(exerciseDao.ownedByOtherPacks(it, pack.id)) }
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
            exerciseDao.deleteForPack(pack.id)
            synonymDao.deleteForPack(pack.id)
            questionDao.insertAll(questions)
            questionDao.insertTags(questionTags)
            gameDao.insertAll(games)
            articleDao.insertAll(articles)
            articleDao.insertLinks(articleLinks)
            exerciseDao.insertAll(exercises)
            synonymDao.insertAll(synonyms)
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
                    // The lengths of the pack's lists, as its index entry counts them (see PackEntity.exerciseCount).
                    articleCount = pack.articles.size,
                    exerciseCount = pack.exercises.size,
                    synonymCount = pack.synonyms.size,
                    sourceLinkCount = pack.sourceLinks.size,
                ),
            )
            content.deleteUnusedCategories(topicId)
            // The pack moved to another topic: tidy up the old one like an uninstall would.
            if (previous != null && previous.topicId != topicId) removeTopicIfUnused(previous.topicId)
        }
    }

    /** Removes the pack's content; what the user did (progress, reads, ticks, comments) stays for a reinstall. */
    suspend fun uninstall(packId: String) {
        db.withTransaction {
            val content = db.contentDao()
            val pack = content.pack(packId) ?: return@withTransaction
            db.questionDao().deleteTagsForPack(packId)
            db.questionDao().deleteForPack(packId)
            db.gameDao().deleteForPack(packId)
            db.articleDao().deleteLinksForPack(packId)
            db.articleDao().deleteForPack(packId)
            db.exerciseDao().deleteForPack(packId)
            db.synonymDao().deleteForPack(packId)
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
