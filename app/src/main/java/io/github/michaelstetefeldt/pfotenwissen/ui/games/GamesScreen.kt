package io.github.michaelstetefeldt.pfotenwissen.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameScore
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ActionCard
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class GameCardState(val game: MiniGame, val playable: Boolean, val best: GameScore?)

data class GamesUiState(val loading: Boolean = true, val games: List<GameCardState> = emptyList())

@OptIn(ExperimentalCoroutinesApi::class)
class GamesViewModel(c: AppContainer) : ViewModel() {
    val state: StateFlow<GamesUiState> = c.currentTopic().flatMapLatest { t ->
        if (t == null) {
            flowOf(GamesUiState(loading = false, games = MiniGames.all.map { GameCardState(it, false, null) }))
        } else {
            combine(c.games.observeCounts(t.id), c.games.observeBests()) { counts, bests ->
                GamesUiState(
                    loading = false,
                    games = MiniGames.all.map { GameCardState(it, (counts[it.kind] ?: 0) >= it.minItems, bests[it.id]) },
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GamesUiState())
}

@Composable
fun GamesRoute(onPlay: (String) -> Unit, onSettings: () -> Unit) {
    val vm = appViewModel { GamesViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    GamesScreen(state, onPlay, onSettings)
}

@Composable
fun GamesScreen(state: GamesUiState, onPlay: (String) -> Unit, onSettings: () -> Unit) {
    Scaffold(
        topBar = {
            AppTopBar("Spiele", actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Einstellungen") }
            })
        },
    ) { padding ->
        if (state.loading) {
            LoadingBox(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding), // full padding: side system bars in landscape
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InfoNote(
                    "Kurze Spiele mit deinem Lernstoff – etwa eine Minute. Jedes Spiel zählt für dein Wochenziel.",
                    emoji = "🎲",
                )
            }
            items(state.games, key = { it.game.id }) { card ->
                val game = card.game
                val details = buildString {
                    append(game.tagline)
                    append('\n')
                    append(if (game.calm) "Ohne Zeitdruck" else "Mit Zeitlimit")
                    if (card.best != null) append(" · Bestwert: ${card.best.label}")
                    if (!card.playable) append(" · Braucht mehr Inhalte")
                }
                ActionCard(
                    emoji = game.emoji,
                    title = game.title,
                    subtitle = details,
                    onClick = { onPlay(game.id) },
                    enabled = card.playable,
                )
            }
            item {
                Text(
                    "Neue Spiele lassen sich als Modul ergänzen – siehe README im Projekt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
    }
}
