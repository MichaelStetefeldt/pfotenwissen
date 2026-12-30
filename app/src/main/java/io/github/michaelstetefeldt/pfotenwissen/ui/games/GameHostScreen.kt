package io.github.michaelstetefeldt.pfotenwissen.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.data.db.GameScore
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGames
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalReduceMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface GameHostState {
    data object Loading : GameHostState
    data class Unavailable(val message: String) : GameHostState
    data class Intro(val focusIgnored: Boolean, val best: GameScore?) : GameHostState
    data class Playing(val seed: Long) : GameHostState
    data class Result(
        val outcome: GameOutcome,
        val newBest: Boolean,
        val saving: Boolean,
        /** Best result so far (this one included). */
        val best: GameScore? = null,
    ) : GameHostState
}

class GameHostViewModel(
    private val c: AppContainer,
    gameId: String,
    private val seedSource: () -> Long = { System.nanoTime() },
) : ViewModel() {
    val game: MiniGame? = MiniGames.byId(gameId)
    var content: GameContent? = null
        private set

    private val _state = MutableStateFlow<GameHostState>(GameHostState.Loading)
    val state: StateFlow<GameHostState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val g = game ?: run {
            _state.value = GameHostState.Unavailable("Dieses Spiel gibt es (noch) nicht.")
            return
        }
        val topic = c.currentTopic().first() ?: run {
            _state.value = GameHostState.Unavailable("Es sind noch keine Inhalte installiert. Schau in die Bibliothek.")
            return
        }
        val focus = c.settings.current.focusFor(topic.id)
        val loaded = c.games.load(topic.id, g.kind, focus, g.minItems)
        if (loaded == null) {
            _state.value = GameHostState.Unavailable(
                "Für dieses Spiel gibt es im Thema „${topic.title}“ noch zu wenig Inhalte. Neue Pakete findest du in der Bibliothek.",
            )
            return
        }
        content = loaded.content
        _state.value = GameHostState.Intro(focusIgnored = !focus.isEmpty && !loaded.focusApplied, best = c.games.best(g.id))
    }

    fun start() {
        if (content == null) return
        _state.value = GameHostState.Playing(seedSource())
        game?.let { g -> c.settings.update { it.copy(lastGameId = g.id) } }
    }

    fun finish(outcome: GameOutcome) {
        val g = game ?: return
        if (_state.value !is GameHostState.Playing) return
        _state.value = GameHostState.Result(outcome, newBest = false, saving = true)
        viewModelScope.launch {
            val newBest = c.games.record(g.id, outcome.score, outcome.maxScore, outcome.durationMs)
            _state.value = GameHostState.Result(outcome, newBest = newBest, saving = false, best = c.games.best(g.id))
        }
    }
}

@Composable
fun GameHostRoute(gameId: String, onClose: () -> Unit) {
    val vm = appViewModel(key = "game-$gameId") { GameHostViewModel(it, gameId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val container = io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val gameSettings = GameSettings(reduceMotion = settings.reduceMotion || LocalReduceMotion.current, haptics = settings.haptics)
    GameHostScreen(
        game = vm.game,
        content = vm.content,
        state = state,
        settings = gameSettings,
        onStart = vm::start,
        onFinish = vm::finish,
        onClose = onClose,
    )
}

@Composable
fun GameHostScreen(
    game: MiniGame?,
    content: GameContent?,
    state: GameHostState,
    settings: GameSettings,
    onStart: () -> Unit,
    onFinish: (GameOutcome) -> Unit,
    onClose: () -> Unit,
) {
    Scaffold(topBar = { AppTopBar(game?.title ?: "Spiel", onBack = onClose, emoji = game?.emoji) }) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            GameHostState.Loading -> LoadingBox(modifier)
            is GameHostState.Unavailable -> EmptyState(
                emoji = "🧩",
                title = "Gerade nicht spielbar",
                text = state.message,
                modifier = modifier,
                action = { Button(onClick = onClose) { Text("Zurück") } },
            )
            is GameHostState.Intro -> if (game != null) GameIntro(game, state, onStart, modifier)
            is GameHostState.Playing -> if (game != null && content != null) {
                Box(modifier.fillMaxSize()) {
                    key(state.seed) { game.Play(content, state.seed, settings, onFinish) }
                }
            }
            is GameHostState.Result -> GameResult(state, onAgain = onStart, onClose = onClose, modifier = modifier)
        }
    }
}

@Composable
private fun GameIntro(game: MiniGame, state: GameHostState.Intro, onStart: () -> Unit, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Decoration, as on the cards of "Spiele" (ActionCard): TalkBack starts with the name of the game.
        Text(game.emoji, style = MaterialTheme.typography.displaySmall, modifier = Modifier.clearAndSetSemantics {})
        Text(game.title, style = MaterialTheme.typography.headlineMedium)
        Text(game.howTo, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (state.focusIgnored) {
            InfoNote("Zu deinem Fokus gibt es für dieses Spiel zu wenig Inhalte – es nutzt deshalb alles aus dem Thema.", emoji = "🎛️")
        }
        state.best?.let { Text("Dein Bestwert: ${it.label}", style = MaterialTheme.typography.titleMedium) }
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Los geht’s") }
    }
}

@Composable
private fun GameResult(state: GameHostState.Result, onAgain: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    val feedback = LocalFeedbackColors.current
    val outcome = state.outcome
    Column(
        // With the name of a pane TalkBack says that something new is there.
        modifier.fillMaxSize().semantics { paneTitle = "Ergebnis" }.verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Decoration, as in the summary of a quiz round: TalkBack starts with the headline ("8 von 10 richtig").
        Text(if (state.newBest) "🎉" else "✨", style = MaterialTheme.typography.displaySmall, modifier = Modifier.clearAndSetSemantics {})
        Text(outcome.headline, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        // The headline already says how it went; below only the comparison with the best result.
        if (state.newBest) {
            Text("Neuer Bestwert!", style = MaterialTheme.typography.titleMedium, color = feedback.good)
        } else {
            state.best?.let { Text("Dein Bestwert: ${it.label}", style = MaterialTheme.typography.titleMedium) }
        }
        Text(
            "Zählt für dein Wochenziel ✓",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ResultButtons(onAgain, onClose, againEnabled = !state.saving)
        if (outcome.review.isNotEmpty()) {
            val sorted = outcome.review.sortedBy { it.correct }
            Text(
                if (sorted.any { !it.correct }) "Rückblick – zuerst, was noch nicht saß" else "Rückblick",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            sorted.forEach { entry ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (entry.correct) MaterialTheme.colorScheme.surfaceContainer else feedback.almostContainer,
                        contentColor = if (entry.correct) MaterialTheme.colorScheme.onSurface else feedback.onAlmostContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row {
                            Text(
                                if (entry.correct) "✓ " else "↻ ",
                                color = if (entry.correct) feedback.good else feedback.almost,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(entry.prompt, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Text(entry.answer, style = MaterialTheme.typography.bodyMedium)
                        entry.explanation?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
    }
}

/** Below the result of every kind of game. */
@Composable
internal fun ResultButtons(onAgain: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, againEnabled: Boolean = true) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Little padding: with a large font "Nochmal" would not fit into one line.
        val padding = PaddingValues(horizontal = 8.dp)
        val size = Modifier.weight(1f).heightIn(min = 52.dp)
        OutlinedButton(onClick = onAgain, enabled = againEnabled, modifier = size, contentPadding = padding) { Text("Nochmal") }
        Button(onClick = onClose, modifier = size, contentPadding = padding) { Text("Fertig") }
    }
}
