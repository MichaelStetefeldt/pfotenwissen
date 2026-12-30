package io.github.michaelstetefeldt.pfotenwissen.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameScore
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGames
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class GameCardState(val game: MiniGame, val playable: Boolean, val best: GameScore?)

/** A game "Zum Abschalten". [started]: it was left before its end and can go on. */
data class RelaxCardState(val game: RelaxGame, val recordLine: String?, val started: Boolean)

data class GamesUiState(
    val loading: Boolean = true,
    val games: List<GameCardState> = emptyList(),
    val relax: List<RelaxCardState> = emptyList(),
)

/** The two kinds of games under "Spiele". */
enum class GameSection(val label: String) {
    LEARN("Mit Lernstoff"),
    RELAX("Zum Abschalten"),
}

@OptIn(ExperimentalCoroutinesApi::class)
class GamesViewModel(c: AppContainer) : ViewModel() {
    private val learning = c.currentTopic().flatMapLatest { t ->
        if (t == null) {
            flowOf(MiniGames.all.map { GameCardState(it, false, null) })
        } else {
            combine(c.games.observeCounts(t.id), c.games.observeBests()) { counts, bests ->
                MiniGames.all.map { GameCardState(it, (counts[it.kind] ?: 0) >= it.minItems, bests[it.id]) }
            }
        }
    }

    private val relaxing = c.relax.entries.map { entries ->
        RelaxGames.all.map { game ->
            val entry = entries[game.id]
            RelaxCardState(game, entry?.let { game.recordLine(it.record) }, started = game.canGoOn(entry?.saved))
        }
    }

    val state: StateFlow<GamesUiState> = combine(learning, relaxing) { games, relax -> GamesUiState(loading = false, games, relax) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GamesUiState())
}

@Composable
fun GamesRoute(onPlay: (String) -> Unit, onRelax: (String) -> Unit, onSettings: () -> Unit) {
    val vm = appViewModel { GamesViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    // Kept when a game is closed and when another tab was open: who plays one patience after the other stays there.
    var section by rememberSaveable { mutableStateOf(GameSection.LEARN) }
    GamesScreen(state, section, { section = it }, onPlay, onRelax, onSettings)
}

@Composable
fun GamesScreen(
    state: GamesUiState,
    section: GameSection,
    onSection: (GameSection) -> Unit,
    onPlay: (String) -> Unit,
    onRelax: (String) -> Unit,
    onSettings: () -> Unit,
) {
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
            item { SectionChips(section, onSection) }
            item {
                when (section) {
                    GameSection.LEARN -> InfoNote(
                        "Kurze Spiele mit deinem Lernstoff – etwa eine Minute. Jedes Spiel zählt für dein Wochenziel.",
                        emoji = "🎲",
                    )
                    GameSection.RELAX -> InfoNote(
                        "Einfach spielen, ohne Lernstoff und ohne Zeitdruck. Diese Spiele zählen nicht für dein Wochenziel. " +
                            "Was du angefangen hast, merkt sich die App.",
                        emoji = "🛋️",
                    )
                }
            }
            if (section == GameSection.RELAX) {
                items(state.relax, key = { it.game.id }) { card ->
                    val status = listOfNotNull(if (card.started) "Angefangen" else null, card.recordLine).joinToString(" · ")
                    ActionCard(
                        emoji = card.game.emoji,
                        title = card.game.title,
                        subtitle = if (status.isEmpty()) card.game.tagline else "${card.game.tagline}\n$status",
                        onClick = { onRelax(card.game.id) },
                    )
                }
                return@LazyColumn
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

/** Only one kind at a time: both lists below each other would hide the second one behind a long scroll. */
@Composable
private fun SectionChips(selected: GameSection, onSelect: (GameSection) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GameSection.entries.forEach { section ->
            FilterChip(
                selected = section == selected,
                onClick = { onSelect(section) },
                label = { Text(section.label) },
                // One of two, not a checkbox (the chip's own role).
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}
