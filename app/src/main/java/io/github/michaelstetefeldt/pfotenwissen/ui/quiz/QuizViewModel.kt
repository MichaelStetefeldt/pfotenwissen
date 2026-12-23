package io.github.michaelstetefeldt.pfotenwissen.ui.quiz

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.learn.AnswerCheck
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.data.repo.InterludeMode
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizQuestion
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class QuizMode(val key: String, val session: SessionMode) {
    LEARN("learn", SessionMode.LEARN),
    REVIEW("review", SessionMode.REVIEW),

    /** Review, but if nothing is due: the questions with the worst record. */
    WEAKEST("weakest", SessionMode.REVIEW),
    ;

    companion object {
        fun fromKey(key: String?): QuizMode = entries.firstOrNull { it.key == key } ?: LEARN
    }
}

data class Answered(val correct: Boolean, val gaveUp: Boolean)

data class QuizUiState(
    val loading: Boolean = true,
    val title: String = "Lernrunde",
    val questions: List<QuizQuestion> = emptyList(),
    val index: Int = 0,
    val selected: Set<Int> = emptySet(),
    val answered: Answered? = null,
    val results: List<Boolean> = emptyList(),
    val finished: Boolean = false,
    val interlude: MiniGame? = null,
    val emptyMessage: String? = null,
    /** Id of the question a comment was just saved for (shows a short confirmation). */
    val commentSavedFor: String? = null,
) {
    val current: QuizQuestion? get() = questions.getOrNull(index)
    val correctCount: Int get() = results.count { it }
    val isLastQuestion: Boolean get() = index == questions.lastIndex
}

class QuizViewModel(
    private val c: AppContainer,
    private val mode: QuizMode,
    private val categoryId: String?,
    /** Keeps the running round when Android ends the app in the background (see [restore]). */
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val seedSource: () -> Long = { System.nanoTime() },
    private val uptimeMs: () -> Long = { SystemClock.uptimeMillis() },
) : ViewModel() {

    private val _state = MutableStateFlow(QuizUiState(title = titleFor(null)))
    val state: StateFlow<QuizUiState> = _state.asStateFlow()

    /**
     * Answers are ignored for a moment after a question appears. "Weiß ich nicht" and "Prüfen" sit
     * where "Weiter" was: without this, the second tap of a double tap would answer a question
     * nobody has read yet - and send it back to compartment 1.
     */
    private var inputAllowedAt = 0L

    private fun settle() {
        inputAllowedAt = uptimeMs() + SETTLE_MS
    }

    private fun settling(): Boolean = uptimeMs() < inputAllowedAt

    init {
        viewModelScope.launch { if (!restore()) newRound() }
        viewModelScope.launch { state.collect { if (!it.loading) persist(it) } }
    }

    /** Deals a new round ("Noch eine Runde"). */
    fun load() {
        viewModelScope.launch { newRound() }
    }

    private suspend fun newRound() {
        _state.value = QuizUiState(loading = true, title = _state.value.title)
        val topic = c.currentTopic().first()
        if (topic == null) {
            _state.value = QuizUiState(loading = false, emptyMessage = "Es sind noch keine Fragen installiert. Schau in die Bibliothek.")
            return
        }
        val settings = c.settings.current
        val focus = if (categoryId != null) Focus() else settings.focusFor(topic.id)
        val questions = c.quiz.buildRound(
            topicId = topic.id,
            mode = mode.session,
            focus = focus,
            categoryId = categoryId,
            size = settings.roundSize,
            seed = seedSource(),
            practiceWeakestIfNothingDue = mode == QuizMode.WEAKEST,
        )
        val title = titleFor(questions.firstOrNull()?.categoryTitle)
        _state.value = if (questions.isEmpty()) {
            QuizUiState(loading = false, title = title, emptyMessage = emptyMessage(focus))
        } else {
            settle()
            QuizUiState(loading = false, title = title, questions = questions)
        }
    }

    /**
     * Android may end the app while it is in the background - e.g. while you quickly check a message.
     * The ViewModel is gone then, but [saved] is not: we continue the same round at the same question
     * instead of dealing a new one. False if there is nothing (usable) to restore.
     */
    private suspend fun restore(): Boolean {
        val ids = saved.get<ArrayList<String>>(KEY_IDS)?.takeIf { it.isNotEmpty() } ?: return false
        val orders = saved.get<String>(KEY_ORDERS)?.split(";")?.map { part -> part.split(",").mapNotNull { it.toIntOrNull() } }
            ?: return false
        val questions = c.quiz.restoreRound(ids, orders) ?: return false
        val index = saved.get<Int>(KEY_INDEX) ?: return false
        val results = saved.get<BooleanArray>(KEY_RESULTS)?.toList().orEmpty()
        if (index !in questions.indices || results.size > questions.size) return false
        val answered = when (saved.get<Int>(KEY_ANSWERED)) {
            ANSWER_WRONG -> Answered(correct = false, gaveUp = false)
            ANSWER_RIGHT -> Answered(correct = true, gaveUp = false)
            ANSWER_GAVE_UP -> Answered(correct = false, gaveUp = true)
            else -> null
        }
        settle()
        _state.value = QuizUiState(
            loading = false,
            title = saved.get<String>(KEY_TITLE) ?: titleFor(questions.first().categoryTitle),
            questions = questions,
            index = index,
            selected = saved.get<IntArray>(KEY_SELECTED)?.toSet().orEmpty(),
            answered = answered,
            results = results,
            finished = saved.get<Boolean>(KEY_FINISHED) ?: false,
            interlude = saved.get<String>(KEY_INTERLUDE)?.let { MiniGames.byId(it) },
        )
        return true
    }

    /** Only small, Bundle-friendly values: ids and positions, never the question texts. */
    private fun persist(st: QuizUiState) {
        saved[KEY_IDS] = ArrayList(st.questions.map { it.id })
        saved[KEY_ORDERS] = st.questions.joinToString(";") { q -> q.answerOrder.joinToString(",") }
        saved[KEY_INDEX] = st.index
        saved[KEY_SELECTED] = st.selected.toIntArray()
        saved[KEY_ANSWERED] = when {
            st.answered == null -> ANSWER_NONE
            st.answered.gaveUp -> ANSWER_GAVE_UP
            st.answered.correct -> ANSWER_RIGHT
            else -> ANSWER_WRONG
        }
        saved[KEY_RESULTS] = st.results.toBooleanArray()
        saved[KEY_FINISHED] = st.finished
        saved[KEY_INTERLUDE] = st.interlude?.id
        saved[KEY_TITLE] = st.title
    }

    private fun titleFor(categoryTitle: String?): String = when {
        categoryId != null && categoryTitle != null -> categoryTitle
        mode == QuizMode.LEARN -> "Lernrunde"
        else -> "Fehlertraining"
    }

    private fun emptyMessage(focus: Focus): String = when {
        mode == QuizMode.REVIEW -> "Im Fehlertraining ist gerade nichts fällig. Stark! 💪"
        mode == QuizMode.WEAKEST && !focus.isEmpty ->
            "Zu deinem Fokus hast du noch keine Fragen beantwortet. Starte eine Lernrunde oder wähle „Alles gemischt“."
        mode == QuizMode.WEAKEST -> "Du hast noch keine Fragen beantwortet. Starte zuerst eine Lernrunde."
        !focus.isEmpty && categoryId == null -> "Zu deinem Fokus passen gerade keine Fragen. Passe den Fokus an oder wähle „Alles gemischt“."
        else -> "Hier gibt es noch keine Fragen."
    }

    /** Single choice answers immediately (one tap); multiple choice toggles and waits for "Prüfen". */
    fun select(option: Int) {
        val st = _state.value
        val q = st.current ?: return
        if (st.answered != null || option !in q.options.indices || settling()) return
        if (!q.isMulti) {
            submit(setOf(option), gaveUp = false)
            return
        }
        _state.value = st.copy(selected = if (option in st.selected) st.selected - option else st.selected + option)
    }

    fun check() {
        val st = _state.value
        if (settling()) return
        if (st.current?.isMulti == true && st.selected.isNotEmpty()) submit(st.selected, gaveUp = false)
    }

    /** "Weiß ich nicht" is honest and counts like a wrong answer: the question comes back soon. */
    fun dontKnow() {
        if (!settling()) submit(emptySet(), gaveUp = true)
    }

    private fun submit(selected: Set<Int>, gaveUp: Boolean) {
        val st = _state.value
        val q = st.current ?: return
        if (st.answered != null) return
        val correct = !gaveUp && AnswerCheck.isCorrect(selected, q.correct)
        _state.value = st.copy(selected = selected, answered = Answered(correct, gaveUp), results = st.results + correct)
        viewModelScope.launch { c.quiz.recordAnswer(q.id, correct) }
    }

    /**
     * Saves a comment on the current question. [shownAnswer] is the position on screen; the comment keeps the
     * original answer index and text, because the answer order is shuffled every round.
     */
    fun addComment(text: String, shownAnswer: Int?) {
        val q = _state.value.current ?: return
        val original = MutableList(q.options.size) { "" }
        q.answerOrder.forEachIndexed { shown, orig -> if (orig in original.indices) original[orig] = q.options[shown] }
        val subject = CommentSubject(CommentTarget.QUESTION, q.id, q.text, answers = original)
        viewModelScope.launch {
            c.comments.add(subject, text, answerIndex = shownAnswer?.let { q.answerOrder.getOrNull(it) })
            _state.value = _state.value.copy(commentSavedFor = q.id)
        }
    }

    fun next() {
        val st = _state.value
        if (st.answered == null) return
        if (!st.isLastQuestion) {
            settle()
            _state.value = st.copy(index = st.index + 1, selected = emptySet(), answered = null)
        } else {
            viewModelScope.launch {
                _state.value = st.copy(finished = true, interlude = pickInterlude())
            }
        }
    }

    private suspend fun pickInterlude(): MiniGame? {
        val s = c.settings.current
        val rounds = s.roundsSinceInterlude + 1
        val due = when (s.interlude) {
            InterludeMode.NEVER -> false
            InterludeMode.EVERY_ROUND -> true
            InterludeMode.EVERY_SECOND_ROUND -> rounds >= 2
        }
        if (!due) {
            c.settings.update { it.copy(roundsSinceInterlude = rounds) }
            return null
        }
        val topic = c.currentTopic().first() ?: return null
        val game = MiniGames.nextInterlude(c.games.observeCounts(topic.id).first(), s.lastGameId) ?: return null
        c.settings.update { it.copy(roundsSinceInterlude = 0, lastGameId = game.id) }
        return game
    }

    private companion object {
        const val SETTLE_MS = 400L

        const val KEY_IDS = "round_ids"
        const val KEY_ORDERS = "round_answer_orders"
        const val KEY_INDEX = "round_index"
        const val KEY_SELECTED = "round_selected"
        const val KEY_ANSWERED = "round_answered"
        const val KEY_RESULTS = "round_results"
        const val KEY_FINISHED = "round_finished"
        const val KEY_INTERLUDE = "round_interlude"
        const val KEY_TITLE = "round_title"

        const val ANSWER_NONE = -1
        const val ANSWER_WRONG = 0
        const val ANSWER_RIGHT = 1
        const val ANSWER_GAVE_UP = 2
    }
}
