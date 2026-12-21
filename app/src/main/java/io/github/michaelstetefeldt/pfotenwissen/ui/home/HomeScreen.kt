package io.github.michaelstetefeldt.pfotenwissen.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.learn.WeeklyGoal
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CategoryStat
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ActionCard
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.CategoryProgress
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import io.github.michaelstetefeldt.pfotenwissen.ui.components.WeekGoalCard
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import io.github.michaelstetefeldt.pfotenwissen.ui.describeFocus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val loading: Boolean = true,
    val topics: List<TopicEntity> = emptyList(),
    val topic: TopicEntity? = null,
    val week: WeeklyGoal.Week? = null,
    val today: Long = 0,
    val dueCount: Int = 0,
    val roundSize: Int = 5,
    val focusText: String = "Alles gemischt",
    val focusActive: Boolean = false,
    val categories: List<CategoryStat> = emptyList(),
)

private data class TopicData(
    val dueCount: Int = 0,
    val categories: List<CategoryStat> = emptyList(),
    val focusText: String = "Alles gemischt",
    val focusActive: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val c: AppContainer) : ViewModel() {
    private val topic = c.currentTopic()

    private val topicData = combine(topic, c.settings.settings) { t, s -> t to s.focusFor(t?.id) }
        .distinctUntilChanged()
        .flatMapLatest { (t, focus) ->
            if (t == null) {
                flowOf(TopicData())
            } else {
                combine(c.quiz.observeDueCount(t.id, focus), c.quiz.observeCategoryStats(t.id), c.quiz.observeTags()) { due, cats, tags ->
                    TopicData(due, cats, describeFocus(focus, cats.associate { it.id to it.title }, tags), !focus.isEmpty)
                }
            }
        }

    val state: StateFlow<HomeUiState> = combine(
        c.content.topics,
        topic,
        c.settings.settings,
        c.quiz.observeWeeks(c.settings.settings.map { it.weeklyGoalDays }.distinctUntilChanged(), 1),
        topicData,
    ) { topics, t, s, weeks, data ->
        HomeUiState(
            loading = false,
            topics = topics,
            topic = t,
            week = weeks.lastOrNull(),
            today = c.quiz.today(),
            dueCount = data.dueCount,
            roundSize = s.roundSize,
            focusText = data.focusText,
            focusActive = data.focusActive,
            categories = data.categories,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun selectTopic(id: String) = c.settings.update { it.copy(selectedTopic = id) }
}

@Composable
fun HomeRoute(
    onStartQuiz: (mode: String, category: String?) -> Unit,
    onFocus: () -> Unit,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
) {
    val vm = appViewModel { HomeViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    HomeScreen(state, onStartQuiz, onFocus, onSettings, onLibrary, vm::selectTopic)
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onStartQuiz: (mode: String, category: String?) -> Unit,
    onFocus: () -> Unit,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
    onSelectTopic: (String) -> Unit,
) {
    Scaffold(
        topBar = {
            AppTopBar("Pfotenwissen", actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Einstellungen") }
            })
        },
    ) { padding ->
        when {
            state.loading -> LoadingBox(Modifier.padding(padding))
            state.topic == null -> EmptyState(
                emoji = "📦",
                title = "Noch keine Inhalte",
                text = "In der Bibliothek kannst du Fragenpakete laden – oder eine Paketdatei importieren.",
                modifier = Modifier.padding(padding),
                action = { Button(onClick = onLibrary) { Text("Zur Bibliothek") } },
            )
            else -> HomeList(state, padding, onStartQuiz, onFocus, onSelectTopic) // full padding: side system bars in landscape
        }
    }
}

@Composable
private fun HomeList(
    state: HomeUiState,
    padding: PaddingValues,
    onStartQuiz: (mode: String, category: String?) -> Unit,
    onFocus: () -> Unit,
    onSelectTopic: (String) -> Unit,
) {
    val topic = state.topic ?: return
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.topics.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.topics, key = { it.id }) { t ->
                        FilterChip(
                            selected = t.id == topic.id,
                            onClick = { onSelectTopic(t.id) },
                            label = { Text("${t.icon} ${t.title}") },
                        )
                    }
                }
            }
        } else {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${topic.icon} ${topic.title}", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        state.week?.let { week -> item { WeekGoalCard(week, state.today) } }
        item {
            ActionCard(
                emoji = "🎯",
                title = "Lernrunde starten",
                subtitle = "${state.roundSize} Fragen · etwa ${(state.roundSize + 1) / 2} Minuten",
                onClick = { onStartQuiz("learn", null) },
                highlighted = true,
            )
        }
        item {
            ActionCard(
                emoji = "🔁",
                title = "Fehlertraining",
                subtitle = if (state.dueCount > 0) {
                    "${state.dueCount} ${if (state.dueCount == 1) "Frage ist" else "Fragen sind"} heute dran"
                } else {
                    "Gerade nichts fällig – übe deine wackligsten Fragen"
                },
                onClick = { onStartQuiz(if (state.dueCount > 0) "review" else "weakest", null) },
            )
        }
        item {
            ActionCard(
                emoji = "🎛️",
                title = if (state.focusActive) "Fokus aktiv" else "Fokus wählen",
                subtitle = state.focusText,
                onClick = onFocus,
            )
        }
        if (state.categories.isNotEmpty()) {
            item { SectionTitle("Kapitel") }
            items(state.categories, key = { it.id }) { cat ->
                Card(onClick = { onStartQuiz("learn", cat.id) }) {
                    CategoryProgress(
                        title = cat.title,
                        safe = cat.safe,
                        answered = cat.answered,
                        total = cat.total,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }
    }
}
