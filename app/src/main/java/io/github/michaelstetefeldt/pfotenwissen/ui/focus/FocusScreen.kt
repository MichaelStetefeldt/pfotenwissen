package io.github.michaelstetefeldt.pfotenwissen.ui.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Focus
import io.github.michaelstetefeldt.pfotenwissen.data.db.CategoryEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.TagOption
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import io.github.michaelstetefeldt.pfotenwissen.ui.difficultyLabel
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class FocusUiState(
    val loading: Boolean = true,
    val topicId: String? = null,
    val focus: Focus = Focus(),
    val categories: List<CategoryEntity> = emptyList(),
    val tags: List<TagOption> = emptyList(),
    val matching: Int = 0,
    val total: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class FocusViewModel(private val c: AppContainer) : ViewModel() {
    private val topic = c.currentTopic()

    val state: StateFlow<FocusUiState> = topic.flatMapLatest { t ->
        if (t == null) {
            flowOf(FocusUiState(loading = false))
        } else {
            val options = flow { emit(c.quiz.tagOptions(t.id) to c.quiz.countMatching(t.id, Focus())) }
            val focus = c.settings.settings.map { it.focusFor(t.id) }.distinctUntilChanged()
            val matching = focus.map { c.quiz.countMatching(t.id, it) }
            combine(c.content.categoriesOf(t.id), options, focus, matching) { cats, (tags, total), f, n ->
                FocusUiState(false, t.id, f, cats, tags, n, total)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FocusUiState())

    private fun change(transform: (Focus) -> Focus) {
        val id = state.value.topicId ?: return
        c.settings.setFocus(id, transform(c.settings.current.focusFor(id)))
    }

    fun toggleCategory(id: String) = change { f -> f.copy(categories = f.categories.toggle(id)) }
    fun toggleTag(id: String) = change { f -> f.copy(tags = f.tags.toggle(id)) }
    fun toggleDifficulty(level: Int) = change { f -> f.copy(difficulties = f.difficulties.toggle(level)) }
    fun clear() = change { Focus() }

    private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value
}

@Composable
fun FocusRoute(onBack: () -> Unit) {
    val vm = appViewModel { FocusViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    FocusScreen(state, vm::toggleCategory, vm::toggleTag, vm::toggleDifficulty, vm::clear, onBack)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(
    state: FocusUiState,
    onToggleCategory: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onToggleDifficulty: (Int) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
) {
    val feedback = LocalFeedbackColors.current
    Scaffold(topBar = { AppTopBar("Fokus", onBack = onBack) }) { padding ->
        if (state.loading) {
            LoadingBox(Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoNote(
                "Wähle, was dich gerade interessiert. Kapitel und Themen werden kombiniert („oder“), " +
                    "die Schwierigkeit grenzt zusätzlich ein. Lernrunden und Lernspiele nehmen dann diese Inhalte.",
            )
            Text(
                text = when {
                    state.focus.isEmpty -> "Alles gemischt: ${state.total} Fragen"
                    state.matching == 0 -> "Keine Frage passt – wähle etwas weniger aus."
                    else -> "${state.matching} von ${state.total} Fragen passen"
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (!state.focus.isEmpty && state.matching == 0) feedback.almost else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )

            if (state.categories.isNotEmpty()) {
                SectionTitle("Kapitel")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.categories.forEach { cat ->
                        FilterChip(
                            selected = cat.id in state.focus.categories,
                            onClick = { onToggleCategory(cat.id) },
                            label = { Text(cat.title) },
                        )
                    }
                }
            }
            if (state.tags.isNotEmpty()) {
                SectionTitle("Themen")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.tags.forEach { tag ->
                        FilterChip(
                            selected = tag.id in state.focus.tags,
                            onClick = { onToggleTag(tag.id) },
                            label = { Text("${tag.label} (${tag.count})") },
                        )
                    }
                }
            }
            SectionTitle("Schwierigkeit")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..3).forEach { level ->
                    FilterChip(
                        selected = level in state.focus.difficulties,
                        onClick = { onToggleDifficulty(level) },
                        label = { Text(difficultyLabel(level)) },
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onClear, enabled = !state.focus.isEmpty, modifier = Modifier.weight(1f).height(52.dp)) {
                    Text("Alles gemischt")
                }
                Button(onClick = onBack, modifier = Modifier.weight(1f).height(52.dp)) { Text("Fertig") }
            }
        }
    }
}
