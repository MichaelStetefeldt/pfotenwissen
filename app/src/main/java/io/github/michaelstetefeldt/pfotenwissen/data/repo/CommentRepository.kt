package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.db.MAX_SQL_ARGS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class Comment(
    val id: Long,
    val target: CommentTarget,
    val targetId: String?,
    val context: String,
    val answerIndex: Int?,
    val answerText: String?,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long,
    val sentAt: Long?,
) {
    val sent: Boolean get() = sentAt != null
}

/** What a new comment refers to. */
data class CommentSubject(
    val target: CommentTarget,
    val targetId: String?,
    /** Snapshot shown with the comment, e.g. the question text or the article title. */
    val context: String,
    /** For questions: the answers in their original order, so a comment can name one. */
    val answers: List<String> = emptyList(),
) {
    companion object {
        val App = CommentSubject(CommentTarget.APP, null, "Pfotenwissen allgemein")
    }
}

/**
 * Comments and different opinions. They stay on the device until the user hands them over (GitHub or
 * "Teilen"); the app itself never sends anything.
 */
class CommentRepository(private val db: AppDatabase, private val clock: AppClock) {
    private val comments = db.commentDao()

    fun observeAll(): Flow<List<Comment>> = comments.observeAll().map { rows -> rows.map { it.toComment() } }

    /** Comments not yet handed over (the start page and the settings point to them). */
    fun observeUnsentCount(): Flow<Int> = comments.observeAll().map { rows -> rows.count { it.sentAt == null } }.distinctUntilChanged()

    fun observeCountFor(subject: CommentSubject): Flow<Int> =
        comments.observeCountFor(subject.target.key, subject.targetId.orEmpty())

    suspend fun add(subject: CommentSubject, text: String, answerIndex: Int?): Long = withContext(Dispatchers.IO) {
        val now = clock.now()
        comments.insert(
            CommentEntity(
                targetType = subject.target.key,
                targetId = subject.targetId,
                answerIndex = answerIndex,
                context = subject.context.take(MAX_CONTEXT),
                answerText = answerIndex?.let { subject.answers.getOrNull(it) },
                text = text.trim().take(MAX_TEXT),
                createdAt = now,
                updatedAt = now,
                sentAt = null,
            ),
        )
    }

    /**
     * Editing a comment that was already handed over makes it "not yet sent" again - but only a real change:
     * saving the same text again must not send it twice.
     */
    suspend fun update(id: Long, text: String, answerIndex: Int?, answerText: String?) = withContext(Dispatchers.IO) {
        val clean = text.trim().take(MAX_TEXT)
        val current = comments.get(id) ?: return@withContext
        if (current.text == clean && current.answerIndex == answerIndex) return@withContext
        comments.update(id, clean, answerIndex, answerText, clock.now())
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) { comments.delete(id) }

    suspend fun markSent(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) comments.markSent(ids, clock.now())
    }

    suspend fun markUnsent(id: Long) = withContext(Dispatchers.IO) { comments.markUnsent(id) }

    /**
     * The packs the comments are about (not every installed pack: a private one is nobody's business). By kind: a
     * question, an article and an exercise may share an id, and only the pack of the one commented on is named.
     */
    suspend fun packLabelsFor(selected: List<Comment>): List<String> = withContext(Dispatchers.IO) {
        fun ids(target: CommentTarget) = selected.filter { it.target == target }.mapNotNull { it.targetId }.distinct()
        val none = emptyList<String>()
        buildList {
            ids(CommentTarget.QUESTION).chunked(MAX_SQL_ARGS).forEach { addAll(comments.packLabelsFor(questions = it, articles = none, exercises = none)) }
            ids(CommentTarget.ARTICLE).chunked(MAX_SQL_ARGS).forEach { addAll(comments.packLabelsFor(questions = none, articles = it, exercises = none)) }
            ids(CommentTarget.EXERCISE).chunked(MAX_SQL_ARGS).forEach { addAll(comments.packLabelsFor(questions = none, articles = none, exercises = it)) }
        }.distinct().sorted()
    }

    private fun CommentEntity.toComment() = Comment(
        id = id,
        target = CommentTarget.fromKey(targetType),
        targetId = targetId,
        context = context,
        answerIndex = answerIndex,
        answerText = answerText,
        text = text,
        createdAt = createdAt,
        updatedAt = updatedAt,
        sentAt = sentAt,
    )

    companion object {
        /** Long enough for a real argument, short enough for a GitHub issue link. */
        const val MAX_TEXT = 1_500
        private const val MAX_CONTEXT = 300
    }
}
