package io.github.michaelstetefeldt.pfotenwissen.ui.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.learn.AnswerCheck
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.core.learn.SessionMode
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
) {
    val current: QuizQuestion? get() = questions.getOrNull(index)
    val correctCount: Int get() = results.count { it }
    val isLastQuestion: Boolean get() = index == questions.lastIndex
}

class QuizViewModel(
    private val c: AppContainer,
    private val mode: QuizMode,
    private val categoryId: String?,
    private val seedSource: () -> Long = { System.nanoTime() },
) : ViewModel() {

    private val _state = MutableStateFlow(QuizUiState(title = titleFor(null)))
    val state: StateFlow<QuizUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.value = QuizUiState(loading = true, title = _state.value.title)
            val topic = c.currentTopic().first()
            if (topic == null) {
                _state.value = QuizUiState(loading = false, emptyMessage = "Es sind noch keine Fragen installiert. Schau in die Bibliothek.")
                return@launch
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
                QuizUiState(loading = false, title = title, questions = questions)
            }
        }
    }

    private fun titleFor(categoryTitle: String?): String = when {
        categoryId != null && categoryTitle != null -> categoryTitle
        mode == QuizMode.LEARN -> "Lernrunde"
        else -> "Fehlertraining"
    }

    private fun emptyMessage(focus: Focus): String = when {
        mode == QuizMode.REVIEW -> "Im Fehlertraining ist gerade nichts fällig. Stark! 💪"
        mode == QuizMode.WEAKEST -> "Du hast noch keine Fragen beantwortet. Starte zuerst eine Lernrunde."
        !focus.isEmpty && categoryId == null -> "Zu deinem Fokus passen gerade keine Fragen. Passe den Fokus an oder wähle „Alles gemischt“."
        else -> "Hier gibt es noch keine Fragen."
    }

    /** Single choice answers immediately (one tap); multiple choice toggles and waits for "Prüfen". */
    fun select(option: Int) {
        val st = _state.value
        val q = st.current ?: return
        if (st.answered != null || option !in q.options.indices) return
        if (!q.isMulti) {
            submit(setOf(option), gaveUp = false)
            return
        }
        _state.value = st.copy(selected = if (option in st.selected) st.selected - option else st.selected + option)
    }

    fun check() {
        val st = _state.value
        if (st.current?.isMulti == true && st.selected.isNotEmpty()) submit(st.selected, gaveUp = false)
    }

    /** "Weiß ich nicht" is honest and counts like a wrong answer: the question comes back soon. */
    fun dontKnow() = submit(emptySet(), gaveUp = true)

    private fun submit(selected: Set<Int>, gaveUp: Boolean) {
        val st = _state.value
        val q = st.current ?: return
        if (st.answered != null) return
        val correct = !gaveUp && AnswerCheck.isCorrect(selected, q.correct)
        _state.value = st.copy(selected = selected, answered = Answered(correct, gaveUp), results = st.results + correct)
        viewModelScope.launch { c.quiz.recordAnswer(q.id, correct) }
    }

    fun next() {
        val st = _state.value
        if (st.answered == null) return
        if (!st.isLastQuestion) {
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
}
