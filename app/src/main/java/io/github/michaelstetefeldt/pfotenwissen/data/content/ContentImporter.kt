package io.github.michaelstetefeldt.pfotenwissen.data.content

import androidx.room.withTransaction
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameItemCodec
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CategoryEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameItemEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.QuestionEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.QuestionTagEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TagEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity

/**
 * Writes a validated pack into the database in one transaction: either the whole pack is
 * replaced or nothing changes. Learning progress is untouched (it is keyed by question id).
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
        // Tags used by items but not labelled by the pack get their id as label.
        val usedTags = (pack.questions.flatMap { it.tags } + games.flatMap { it.tags }).toSet()
        val tags = (pack.tags.keys + usedTags).map { TagEntity(it, pack.tags[it] ?: it) }

        db.withTransaction {
            val content = db.contentDao()
            val questionDao = db.questionDao()
            val gameDao = db.gameDao()
            content.upsertTopic(TopicEntity(topicId, pack.topic.title, pack.topic.description, pack.topic.icon))
            content.upsertCategories(
                pack.categories.mapIndexed { i, c -> CategoryEntity(topicId, c.id, c.title, c.description, i) },
            )
            content.upsertTags(tags)
            questionDao.deleteTagsForPack(pack.id)
            questionDao.deleteForPack(pack.id)
            gameDao.deleteForPack(pack.id)
            questionDao.insertAll(questions)
            questionDao.insertTags(questionTags)
            gameDao.insertAll(games)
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
                ),
            )
            content.deleteUnusedCategories(topicId)
        }
    }

    suspend fun uninstall(packId: String) {
        db.withTransaction {
            val content = db.contentDao()
            val pack = content.pack(packId) ?: return@withTransaction
            db.questionDao().deleteTagsForPack(packId)
            db.questionDao().deleteForPack(packId)
            db.gameDao().deleteForPack(packId)
            content.deletePack(packId)
            if (content.packCount(pack.topicId) == 0) {
                content.deleteCategories(pack.topicId)
                content.deleteTopic(pack.topicId)
            } else {
                content.deleteUnusedCategories(pack.topicId)
            }
        }
    }
}
