package io.github.michaelstetefeldt.pfotenwissen.ui.games

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import io.github.michaelstetefeldt.pfotenwissen.data.repo.RelaxRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SavedRelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxGames
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxVariant
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface RelaxHostState {
    data class Intro(
        /** Selected for a new game; null if the game has no variants. */
        val variant: RelaxVariant?,
        /** The game was left before its end and can go on. */
        val started: Boolean,
        /** The variant of the game that can go on. */
        val startedVariant: RelaxVariant?,
        /** Played before: then the buttons come first and the rules after them. */
        val known: Boolean,
        val recordLine: String?,
    ) : RelaxHostState

    data class Playing(val session: RelaxSession) : RelaxHostState

    data class Result(val outcome: RelaxOutcome, val newBest: Boolean, val recordLine: String?) : RelaxHostState
}

/** Runs the games "Zum Abschalten" (see [RelaxGame]). [state] is null only if [game] is. */
class RelaxHostViewModel(
    private val relax: RelaxRepository,
    gameId: String,
    private val seedSource: () -> Long = { System.nanoTime() },
) : ViewModel() {
    val game: RelaxGame? = RelaxGames.byId(gameId)

    private val _state = MutableStateFlow(game?.let(::intro))
    val state: StateFlow<RelaxHostState?> = _state.asStateFlow()

    private fun intro(g: RelaxGame): RelaxHostState {
        val entry = relax.entry(g.id)
        val saved = entry.saved
        return RelaxHostState.Intro(
            variant = g.variant(entry.variant) ?: g.variants.firstOrNull(),
            started = g.canGoOn(saved),
            startedVariant = g.variant(saved?.variant),
            known = saved != null || entry.record != RelaxRecord(),
            recordLine = g.recordLine(entry.record),
        )
    }

    private fun RelaxGame.variant(id: String?): RelaxVariant? = variants.firstOrNull { it.id == id }

    fun choose(variant: RelaxVariant) {
        val g = game ?: return
        val intro = _state.value as? RelaxHostState.Intro ?: return
        relax.chooseVariant(g.id, variant.id)
        _state.value = intro.copy(variant = variant)
    }

    /** A new game. One that was left stays stored until the new one has its first move to store. */
    fun start() {
        val g = game ?: return
        // "Nochmal" stays with the variant just played, which need not be the one selected (see [resume]).
        val again = if (_state.value is RelaxHostState.Result) played else null
        play(g, seedSource(), again ?: g.variant(relax.entry(g.id).variant) ?: g.variants.firstOrNull(), saved = null)
    }

    private var played: RelaxVariant? = null

    /** Goes on with the game that was left. */
    fun resume() {
        val g = game ?: return
        val saved = relax.entry(g.id).saved
        if (saved == null || !g.canGoOn(saved)) return start()
        play(g, saved.seed, g.variant(saved.variant), saved.state)
    }

    private fun play(g: RelaxGame, seed: Long, variant: RelaxVariant?, saved: String?) {
        played = variant
        _state.value = RelaxHostState.Playing(
            RelaxSession(
                seed = seed,
                variant = variant,
                saved = saved,
                onSave = {
                    countTheGameThatWasLeft(g, seed)
                    relax.save(g.id, SavedRelaxGame(it, seed, variant?.id))
                },
                onFinish = { outcome ->
                    // "Langer Dackel" can end before it had anything to store.
                    countTheGameThatWasLeft(g, seed)
                    val newBest = relax.record(g.id, outcome)
                    _state.value = RelaxHostState.Result(outcome, newBest, g.recordLine(relax.entry(g.id).record))
                },
            ),
        )
    }

    /** The first move or the end of a new game takes the place of the one that was left. What the player reached in that still counts. */
    private fun countTheGameThatWasLeft(g: RelaxGame, seed: Long) {
        val left = relax.entry(g.id).saved?.takeIf { it.seed != seed } ?: return
        g.endOf(RelaxSession(left.seed, g.variant(left.variant), left.state))?.let { relax.record(g.id, it) }
    }
}

/** Whether the game that was left can go on: not if its variant no longer exists (a backup of another app version, say). */
internal fun RelaxGame.canGoOn(saved: SavedRelaxGame?): Boolean =
    saved != null && (variants.isEmpty() || variants.any { it.id == saved.variant })

@Composable
fun RelaxHostRoute(gameId: String, onClose: () -> Unit) {
    val vm = appViewModel(key = "relax-$gameId") { RelaxHostViewModel(it.relax, gameId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    RelaxHostScreen(
        game = vm.game,
        state = state,
        settings = GameSettings(reduceMotion = settings.reduceMotion || LocalReduceMotion.current, haptics = settings.haptics),
        onChoose = vm::choose,
        onStart = vm::start,
        onResume = vm::resume,
        onClose = onClose,
    )
}

@Composable
fun RelaxHostScreen(
    game: RelaxGame?,
    state: RelaxHostState?,
    settings: GameSettings,
    onChoose: (RelaxVariant) -> Unit,
    onStart: () -> Unit,
    onResume: () -> Unit,
    onClose: () -> Unit,
) {
    Scaffold(topBar = { AppTopBar(game?.title ?: "Spiel", onBack = onClose, emoji = game?.emoji) }) { padding ->
        val modifier = Modifier.padding(padding)
        if (game == null || state == null) {
            EmptyState(
                emoji = "🧩",
                title = "Gerade nicht spielbar",
                text = "Dieses Spiel gibt es (noch) nicht.",
                modifier = modifier,
                action = { Button(onClick = onClose) { Text("Zurück") } },
            )
            return@Scaffold
        }
        // With what the screen opened: a game only if it was turned.
        val atFirst = remember { state }
        when (state) {
            is RelaxHostState.Intro -> RelaxIntro(game, state, onChoose, onStart, onResume, modifier)
            is RelaxHostState.Playing -> Box(modifier.fillMaxSize()) {
                key(state.session) {
                    game.Play(state.session, settings)
                    IgnoreStrayTaps(justStarted = state != atFirst)
                }
            }
            is RelaxHostState.Result -> RelaxResult(state, onAgain = onStart, onClose = onClose, modifier = modifier)
        }
    }
}

/**
 * Keeps off the game what is not meant for it, as it could be a move that cannot be undone: the second half of a double tap
 * on the button that started it, and a tap on the list while the game still fades out (then it is no longer resumed).
 * Never for longer than that takes: a page that stays in sight without being resumed does not stay locked.
 */
@Composable
private fun BoxScope.IgnoreStrayTaps(justStarted: Boolean) {
    var opening by remember { mutableStateOf(justStarted) }
    val doubleTap = LocalViewConfiguration.current.doubleTapTimeoutMillis
    LaunchedEffect(Unit) {
        delay(doubleTap)
        opening = false
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    // Counts anew with every step away: a back gesture can hold the page for long before it leaves.
    var leaving by remember(lifecycle) { mutableStateOf(!lifecycle.isAtLeast(Lifecycle.State.RESUMED)) }
    LaunchedEffect(lifecycle) {
        delay(FADE_OUT_MS)
        leaving = false
    }
    if (opening || leaving) Spacer(Modifier.matchParentSize().pointerInput(Unit) {})
}

@Composable
private fun RelaxIntro(
    game: RelaxGame,
    state: RelaxHostState.Intro,
    onChoose: (RelaxVariant) -> Unit,
    onStart: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Decoration, as on the cards of "Spiele" (ActionCard): TalkBack starts with the name of the game.
            Text(game.emoji, style = MaterialTheme.typography.displaySmall, modifier = Modifier.clearAndSetSemantics {})
            Text(game.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
            // Who knows the game wants to play, not to scroll past the rules every time.
            if (!state.known) Text(game.howTo, style = MaterialTheme.typography.bodyLarge)
            state.recordLine?.let { Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
            if (state.started) {
                Button(onClick = onResume, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(if (state.startedVariant == null) "Weiterspielen" else "Weiterspielen: ${state.startedVariant.label}", textAlign = TextAlign.Center)
                }
            }
            if (game.variants.isNotEmpty()) VariantChoice(game.variants, state.variant, onChoose)
            if (state.started) {
                OutlinedButton(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Neues Spiel") }
            } else if (state.known) {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Los geht’s") }
            }
            if (state.known) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("So geht’s", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text(game.howTo, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(
                "Spielregeln nach „${game.origin.work}“ von ${game.origin.author} (${game.origin.license}).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // The first time the rules come first, and on many phones they are longer than the screen: the button stays in sight.
        if (!state.known) {
            Button(
                onClick = onStart,
                modifier = Modifier.padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 16.dp).fillMaxWidth().heightIn(min = 56.dp),
            ) { Text("Los geht’s") }
        }
    }
}

@Composable
private fun VariantChoice(variants: List<RelaxVariant>, selected: RelaxVariant?, onChoose: (RelaxVariant) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        variants.forEach { variant ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = variant == selected, onClick = { onChoose(variant) }, role = Role.RadioButton),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = variant == selected, onClick = null)
                // The space above and below shows which lines belong together once the labels take two.
                Text(variant.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp))
            }
        }
    }
}

@Composable
private fun RelaxResult(state: RelaxHostState.Result, onAgain: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    val outcome = state.outcome
    // A double tap on the last button of a game would hit "Fertig" below it and close the result before anyone saw it.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(DOUBLE_TAP_MS)
        ready = true
    }
    Column(
        // With the name of a pane TalkBack says that something new is there; the button pressed last is gone.
        modifier.fillMaxSize().semantics { paneTitle = "Ergebnis" }.verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (outcome.solved || state.newBest) "🎉" else "✨",
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(
            outcome.headline,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        outcome.detail?.let { Text(it, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center) }
        if (state.newBest) {
            Text("Neuer Bestwert!", style = MaterialTheme.typography.titleMedium, color = LocalFeedbackColors.current.good)
        }
        state.recordLine?.let { Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
        ResultButtons({ if (ready) onAgain() }, { if (ready) onClose() }, Modifier.padding(top = 8.dp))
    }
}

private const val DOUBLE_TAP_MS = 500L

/** A little more than the 700 ms in which the navigation fades a page out. */
private const val FADE_OUT_MS = 1_000L
