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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CategoryStat
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentNews
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ActionCard
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppUpdateNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.CategoryProgress
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.NoteButtons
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
    /** Comments not yet handed over; the start page points to them. */
    val unsentComments: Int = 0,
    /** A newer app version to download (see [io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdateRepository]). */
    val appUpdate: AppUpdate? = null,
    /** New packs and updates the last check found and that were not hidden yet. */
    val newContent: List<ContentNews> = emptyList(),
)

private data class Notes(val unsentComments: Int, val appUpdate: AppUpdate?, val newContent: List<ContentNews>)

private data class TopicData(
    val dueCount: Int = 0,
    val categories: List<CategoryStat> = emptyList(),
    val focusText: String = "Alles gemischt",
    val focusActive: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val c: AppContainer) : ViewModel() {
    private val topic = c.currentTopic()

    private val notes = combine(c.comments.observeUnsentCount(), c.startPageNews) { unsent, (app, news) -> Notes(unsent, app, news) }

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
    }.combine(notes) { home, n -> home.copy(unsentComments = n.unsentComments, appUpdate = n.appUpdate, newContent = n.newContent) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun selectTopic(id: String) = c.settings.update { it.copy(selectedTopic = id) }

    fun dismissAppUpdate(version: String) = c.appUpdates.dismiss(version)

    fun dismissNewContent(shown: List<ContentNews>) = c.content.dismissNews(shown)
}

@Composable
fun HomeRoute(
    onStartQuiz: (mode: String, category: String?) -> Unit,
    onFocus: () -> Unit,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
    onComments: () -> Unit,
) {
    val vm = appViewModel { HomeViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        onStartQuiz = onStartQuiz,
        onFocus = onFocus,
        onSettings = onSettings,
        onLibrary = onLibrary,
        onComments = onComments,
        onDismissAppUpdate = vm::dismissAppUpdate,
        onDismissNewContent = vm::dismissNewContent,
        onSelectTopic = vm::selectTopic,
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onStartQuiz: (mode: String, category: String?) -> Unit,
    onFocus: () -> Unit,
    onSettings: () -> Unit,
    onLibrary: () -> Unit,
    onComments: () -> Unit,
    /** "Später": the version that is put off. */
    onDismissAppUpdate: (String) -> Unit = {},
    /** "Ausblenden": the packs that were shown. */
    onDismissNewContent: (List<ContentNews>) -> Unit = {},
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
            // Full padding: side system bars in landscape.
            else -> HomeList(state, padding, onStartQuiz, onFocus, onLibrary, onComments, onDismissAppUpdate, onDismissNewContent, onSelectTopic)
        }
    }
}

@Composable
private fun HomeList(
    state: HomeUiState,
    padding: PaddingValues,
    onStartQuiz: (mode: String, category: String?) -> Unit,
    onFocus: () -> Unit,
    onLibrary: () -> Unit,
    onComments: () -> Unit,
    onDismissAppUpdate: (String) -> Unit,
    onDismissNewContent: (List<ContentNews>) -> Unit,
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
        // Below the main button, never in its place: learning comes first. Always in this order: own comments, a new
        // app version, new content. The last two can turn up a moment after the start, with the checks at start;
        // they appear together (see AppContainer.startPageNews), so neither pushes the other down under a finger.
        // Keys start with "note:" and the chapters' with "chapter:" - ':' never occurs in ids, so a chapter called
        // "app-update" cannot collide with a note (duplicate keys crash a LazyColumn).
        if (state.unsentComments > 0) {
            item(key = "note:unsent-comments") { UnsentCommentsNote(state.unsentComments, onComments) }
        }
        state.appUpdate?.let { update ->
            item(key = "note:app-update") { AppUpdateNote(update, onLater = { onDismissAppUpdate(update.version) }) }
        }
        if (state.newContent.isNotEmpty()) {
            item(key = "note:new-content") {
                NewContentNote(state.newContent, onShow = onLibrary, onHide = { onDismissNewContent(state.newContent) })
            }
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
            items(state.categories, key = { "chapter:${it.id}" }) { cat ->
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

@Composable
private fun UnsentCommentsNote(count: Int, onComments: () -> Unit) {
    InfoNote(
        text = if (count == 1) "Du hast 1 Kommentar, der noch nicht übertragen ist." else "Du hast $count Kommentare, die noch nicht übertragen sind.",
        emoji = "💬",
        action = {
            OutlinedButton(onClick = onComments, modifier = Modifier.padding(top = 8.dp)) { Text("Meine Kommentare übertragen") }
        },
    )
}

@Composable
private fun NewContentNote(news: List<ContentNews>, onShow: () -> Unit, onHide: () -> Unit) {
    InfoNote(
        title = "Neue Inhalte in der Bibliothek",
        text = newContentText(news),
        emoji = "📚",
        action = {
            NoteButtons {
                OutlinedButton(onClick = onShow) { Text("Ansehen") }
                TextButton(onClick = onHide) { Text("Ausblenden") }
            }
        },
    )
}

/** "„Mythen & Faktencheck“ ist neu. Für „Grundwissen“ gibt es ein Update." - up to three titles, then a count. */
private fun newContentText(news: List<ContentNews>): String {
    val (updates, added) = news.partition { it.isUpdate }
    return listOfNotNull(
        added.takeIf { it.isNotEmpty() }?.let { "${titles(it)} ${if (it.size == 1) "ist" else "sind"} neu." },
        updates.takeIf { it.isNotEmpty() }?.let { "Für ${titles(it)} gibt es ${if (it.size == 1) "ein Update" else "Updates"}." },
    ).joinToString(" ")
}

private fun titles(news: List<ContentNews>): String {
    val names = news.map { "„${it.title}“" }
    return when {
        names.size == 1 -> names.single()
        names.size <= 3 -> names.dropLast(1).joinToString(", ") + " und " + names.last()
        else -> names.take(2).joinToString(", ") + " und ${names.size - 2} weitere"
    }
}
