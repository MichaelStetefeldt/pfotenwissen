package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseBody
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.db.ExerciseListRow
import io.github.michaelstetefeldt.pfotenwissen.data.db.ExerciseStepDoneEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.MAX_SQL_ARGS
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** One exercise in the list ("Üben"): title, goal and how far the user is ("2 von 4 Schritten"). */
data class ExerciseListItem(
    val id: String,
    val title: String,
    val goal: String,
    /** Ticked steps among the steps the exercise has today. */
    val stepsDone: Int,
    val stepsTotal: Int,
    /** The title of the pack it comes from if that is not one of Pfotenwissen's own, otherwise null (see [Exercise.foreignPack]). */
    val foreignPack: String? = null,
) {
    val started: Boolean get() = stepsDone > 0
    val finished: Boolean get() = stepsTotal > 0 && stepsDone >= stepsTotal
}

/** The exercises of one chapter, in the authors' order. */
data class ExerciseGroup(val categoryId: String, val title: String, val exercises: List<ExerciseListItem>)

/** An exercise as its page shows it. */
data class Exercise(
    val id: String,
    val topicId: String,
    val categoryId: String,
    val categoryTitle: String,
    val title: String,
    /** "Ziel". */
    val goal: String,
    /** Everything else: steps, rules, other ways, expectation, safety notes, basis, sources with their links. */
    val body: ExerciseBody,
    /** "Passende Artikel": the linked articles the app has, in the exercise's order. */
    val articles: List<ArticleRef>,
    /**
     * The title of the pack the exercise comes from if that pack is not one of Pfotenwissen's own (bundled with the app
     * or loaded from the official source), otherwise null. The tab says Pfotenwissen put the plans together; an
     * exercise of another pack must not pass for one of them.
     */
    val foreignPack: String? = null,
) {
    val steps: List<ExerciseStep> get() = body.steps

    /** "Jetzt dran": the first step that is not ticked; null when all are. Nothing is locked, it only shows the way. */
    fun currentStep(done: Set<String>): ExerciseStep? = steps.firstOrNull { it.id !in done }

    /** What a comment on this exercise refers to ("Übung" in the comment list and the hand-over). */
    val commentSubject: CommentSubject get() = CommentSubject(CommentTarget.EXERCISE, id, title)
}

/**
 * Practical exercises ("Üben") and the ticked steps. A tick is stored by exercise and step id alone, so it survives
 * pack updates, reordered and reworded steps; only ticks of the steps an exercise has today count and show.
 *
 * Any pack can bring exercises into the chapters of the official ones. Pfotenwissen's own exercises are those of a pack
 * bundled with the app or loaded from [officialIndexUrl]; every other one carries the title of its pack and comes after
 * them. That goes by where the pack came from, not by its id: a file can bring a pack with the official id.
 */
class ExerciseRepository(private val db: AppDatabase, private val clock: AppClock, private val officialIndexUrl: String) {
    private val exercises = db.exerciseDao()

    /**
     * The exercises of a topic by chapter, each with its state. Chapters without exercises are left out. In a chapter
     * Pfotenwissen's own exercises come first, the others after them, each in the authors' order.
     */
    fun observeGroups(topicId: String): Flow<List<ExerciseGroup>> =
        combine(exercises.observeRowsForTopic(topicId), exercises.observeAllDone(), db.contentDao().observeCategories(topicId)) { all, done, categories ->
            val doneByExercise = done.groupBy({ it.exerciseId }, { it.stepId })
            fun ExerciseListRow.foreignPack(): String? = foreignPack(packId, packOrigin, packSourceUrl, packTitle)
            // Stable, so each part keeps the authors' order.
            val rows = all.sortedBy { it.foreignPack() != null }
            fun ExerciseListRow.toItem(): ExerciseListItem {
                val ticked = doneByExercise[id].orEmpty().toSet()
                val steps = stepIds.distinct()
                return ExerciseListItem(id, title, goal, stepsDone = steps.count { it in ticked }, stepsTotal = steps.size, foreignPack = foreignPack())
            }
            val byCategory = rows.groupBy { it.categoryId }
            val known = categories.mapNotNull { c -> byCategory[c.id]?.let { list -> ExerciseGroup(c.id, c.title, list.map { it.toItem() }) } }
            val chapterIds = categories.map { it.id }.toSet()
            val orphans = rows.filter { it.categoryId !in chapterIds }
            if (orphans.isEmpty()) known else known + ExerciseGroup("", "Weitere", orphans.map { it.toItem() })
        }

    /** null for a pack of Pfotenwissen's own; otherwise its title, or its id if the pack is not there (any more). */
    private fun foreignPack(packId: String, origin: PackOrigin?, sourceUrl: String?, title: String?): String? = when {
        origin == PackOrigin.BUNDLED || (origin == PackOrigin.DOWNLOAD && sourceUrl == officialIndexUrl) -> null
        else -> title ?: packId
    }

    /**
     * One exercise with its text and the titles of its articles; null if it does not exist (any more), for example after
     * its pack was removed. A row that cannot be read shows as "not there" instead of crashing.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeExercise(id: String): Flow<Exercise?> =
        exercises.observe(id).catch { emit(null) }.flatMapLatest { e ->
            val body = e?.let { runCatching { ContentJson.decodeExerciseBody(it.body) }.getOrNull() }
            if (e == null || body == null) return@flatMapLatest flowOf(null)
            val ids = e.articleIds.distinct().take(MAX_SQL_ARGS)
            val titles = if (ids.isEmpty()) flowOf(emptyList()) else db.articleDao().observeTitlesFor(ids)
            combine(titles, db.contentDao().observeCategories(e.topicId), db.contentDao().observePack(e.packId)) { found, categories, pack ->
                val byId = found.associateBy { it.id }
                Exercise(
                    id = e.id,
                    topicId = e.topicId,
                    categoryId = e.categoryId,
                    categoryTitle = categories.firstOrNull { it.id == e.categoryId }?.title.orEmpty(),
                    title = e.title,
                    goal = e.goal,
                    body = body,
                    articles = ids.mapNotNull { byId[it] }.map { ArticleRef(it.id, it.title) },
                    foreignPack = foreignPack(e.packId, pack?.origin, pack?.sourceUrl, pack?.title),
                )
            }
        }

    /** The ticked steps of an exercise: only those it has today (a removed step's tick waits unseen). */
    fun observeDoneSteps(exerciseId: String): Flow<Set<String>> =
        combine(exercises.observe(exerciseId).catch { emit(null) }, exercises.observeDone(exerciseId)) { e, done ->
            val steps = e?.stepIds.orEmpty().toSet()
            done.filterTo(linkedSetOf()) { it in steps }
        }.distinctUntilChanged()

    /** Ticks or unticks one step, saved right away. Ticking again keeps the first time. */
    suspend fun setStepDone(exerciseId: String, stepId: String, done: Boolean) = withContext(Dispatchers.IO) {
        if (done) exercises.markDone(ExerciseStepDoneEntity(exerciseId, stepId, clock.now())) else exercises.unmark(exerciseId, stepId)
    }

    /** "Übung zurücksetzen": every tick of this exercise goes; other exercises keep theirs. */
    suspend fun reset(exerciseId: String) = withContext(Dispatchers.IO) { exercises.clearDone(exerciseId) }
}
