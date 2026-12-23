package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ElevatedCard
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
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleChapter
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleListItem
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class KnowledgeUiState(val loading: Boolean = true, val chapters: List<ArticleChapter> = emptyList()) {
    val total: Int get() = chapters.sumOf { it.articles.size }
    val read: Int get() = chapters.sumOf { c -> c.articles.count { it.read } }
}

@OptIn(ExperimentalCoroutinesApi::class)
class KnowledgeViewModel(c: AppContainer) : ViewModel() {
    val state: StateFlow<KnowledgeUiState> = c.currentTopic().flatMapLatest { topic ->
        if (topic == null) flowOf(KnowledgeUiState(loading = false))
        else c.articles.observeChapters(topic.id).map { KnowledgeUiState(loading = false, chapters = it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KnowledgeUiState())
}

@Composable
fun KnowledgeRoute(onOpen: (String) -> Unit, onSettings: () -> Unit) {
    val vm = appViewModel { KnowledgeViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    KnowledgeScreen(state, onOpen, onSettings)
}

@Composable
fun KnowledgeScreen(state: KnowledgeUiState, onOpen: (String) -> Unit, onSettings: () -> Unit) {
    Scaffold(
        topBar = {
            AppTopBar("Wissen", actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Einstellungen") }
            })
        },
    ) { padding ->
        if (state.loading) {
            LoadingBox(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                InfoNote(
                    "Hintergrundwissen zum Nachlesen – jeweils kurz gefasst, „Mehr Tiefe“ klappst du bei Interesse auf. " +
                        "Ganz freiwillig: Lernen und Spielen klappt auch ohne.",
                    emoji = "📖",
                )
            }
            if (state.total == 0) {
                item {
                    EmptyState(
                        emoji = "📚",
                        title = "Noch keine Artikel",
                        text = "Für dieses Thema gibt es noch keine Hintergrund-Artikel. Neue Inhalte kommen über die Bibliothek.",
                    )
                }
                return@LazyColumn
            }
            item {
                Text(
                    "${state.read} von ${state.total} ${if (state.total == 1) "Artikel" else "Artikeln"} gelesen",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.chapters.forEach { chapter ->
                // ':' never occurs in ids, so chapter and article keys cannot collide (duplicate keys crash a LazyColumn).
                item(key = "chapter:${chapter.categoryId}") { SectionTitle(chapter.title) }
                items(chapter.articles, key = { "article:${it.id}" }) { article -> ArticleCard(article) { onOpen(article.id) } }
            }
        }
    }
}

@Composable
private fun ArticleCard(article: ArticleListItem, onClick: () -> Unit) {
    val feedback = LocalFeedbackColors.current
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(article.title, style = MaterialTheme.typography.titleMedium)
                if (article.teaser.isNotBlank()) {
                    Text(article.teaser, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    if (article.read) "Gelesen · etwa ${article.minutes} Min." else "Etwa ${article.minutes} Min. Lesezeit",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (article.read) {
                // The line above already says "Gelesen" for screen readers.
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = feedback.good, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}
