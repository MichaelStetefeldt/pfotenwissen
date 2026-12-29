package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseGroup
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ExerciseListItem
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The tab "Üben": the exercises of the current topic by chapter, each with how far the user is. */
data class PracticeUiState(
    val loading: Boolean = true,
    /** Only chapters that have exercises; empty without a topic. */
    val groups: List<ExerciseGroup> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModel(c: AppContainer) : ViewModel() {
    val state: StateFlow<PracticeUiState> = c.currentTopic().map { it?.id }.distinctUntilChanged().flatMapLatest { topicId ->
        if (topicId == null) {
            flowOf(PracticeUiState(loading = false))
        } else {
            c.exercises.observeGroups(topicId).map { PracticeUiState(loading = false, groups = it) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PracticeUiState())
}

@Composable
fun PracticeRoute(onOpen: (exerciseId: String) -> Unit, onLibrary: () -> Unit, onSettings: () -> Unit) {
    val vm = appViewModel { PracticeViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    PracticeScreen(state, onOpen, onLibrary, onSettings)
}

@Composable
fun PracticeScreen(
    state: PracticeUiState,
    onOpen: (exerciseId: String) -> Unit,
    onLibrary: () -> Unit,
    onSettings: () -> Unit,
    listState: LazyListState = rememberLazyListState(),
) {
    Scaffold(
        topBar = {
            AppTopBar("Üben", actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Einstellungen") }
            })
        },
    ) { padding ->
        when {
            state.loading -> LoadingBox(Modifier.padding(padding))
            // No topic yet, or one without exercises: they come with the packs.
            state.groups.none { it.exercises.isNotEmpty() } -> EmptyState(
                emoji = "🐾",
                title = "Noch keine Übungen",
                text = "Übungspläne kommen mit den Inhalten. In der Bibliothek kannst du neue Inhalte laden.",
                modifier = Modifier.padding(padding),
                action = { Button(onClick = onLibrary) { Text("Zur Bibliothek") } },
            )
            else -> LazyColumn(
                // Full padding: in landscape a side navigation bar arrives as start/end padding.
                Modifier.fillMaxSize().padding(padding),
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "intro") { InfoNote(PRACTICE_INTRO, emoji = "🐾") }
                state.groups.forEach { group ->
                    // ':' never occurs in ids, so group and exercise keys cannot collide (duplicate keys crash a LazyColumn).
                    item(key = "group:${group.categoryId}") { SectionTitle(group.title) }
                    items(group.exercises, key = { "exercise:${it.id}" }) { exercise -> ExerciseCard(exercise) { onOpen(exercise.id) } }
                }
            }
        }
    }
}

/** M9: what the tab offers, and that nobody from the field has read the plans yet. */
internal const val PRACTICE_INTRO = "Übungspläne zum Mitmachen, Schritt für Schritt. Hak ab, was klappt. " +
    "Die Pläne hat Pfotenwissen selbst zusammengestellt und mit Fachliteratur abgeglichen. Fachlich gegengelesen sind sie noch nicht."

/**
 * The line under an exercise of a pack that is not Pfotenwissen's own, in the list and on its page: the intro says
 * Pfotenwissen put the plans together, so such an exercise names its pack and says it did not come from the official
 * library, whatever the pack calls itself. That is all the app knows: the way a pack came, not who made it (a file can
 * hold an official pack as well). The title is the pack's: without control and format characters, and set apart as a
 * bidi run of its own (U+2068 … U+2069), nothing in it can turn the rest of the line around.
 */
internal fun foreignPackNote(packTitle: String): String =
    "Aus dem Paket „\u2068${plainPackTitle(packTitle)}\u2069“ – nicht aus der offiziellen Bibliothek"

/**
 * The same line read aloud (see [wholeExerciseParts]), as a sentence of its own: the isolates around the title are for
 * the screen only.
 */
internal fun foreignPackSpoken(packTitle: String): String = "Aus dem Paket „${plainPackTitle(packTitle)}“ – nicht aus der offiziellen Bibliothek."

/** [packTitle] without control and format characters, line and paragraph separators and lone surrogates. */
private fun plainPackTitle(packTitle: String): String = buildString {
    packTitle.codePoints().forEach { c ->
        when (Character.getType(c).toByte()) {
            Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR, Character.SURROGATE -> Unit
            else -> appendCodePoint(c)
        }
    }
}.trim()

@Composable
private fun ExerciseCard(exercise: ExerciseListItem, onClick: () -> Unit) {
    val feedback = LocalFeedbackColors.current
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(exercise.title, style = MaterialTheme.typography.titleMedium)
                exercise.foreignPack?.let { pack ->
                    Text(foreignPackNote(pack), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (exercise.goal.isNotBlank()) {
                    // The whole goal stands on the exercise page.
                    Text(
                        exercise.goal,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(listProgress(exercise), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (exercise.finished) {
                // The line above already says it in words, for TalkBack too; the colour is never the only sign.
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = feedback.good, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/** How far the user is with an exercise, as its card in the list says it. */
internal fun listProgress(exercise: ExerciseListItem): String = when {
    exercise.finished -> ALL_STEPS_DONE
    !exercise.started -> "Noch nicht begonnen"
    else -> "${exercise.stepsDone} von ${stepCount(exercise.stepsTotal)}"
}

internal const val ALL_STEPS_DONE = "✓ Alle Schritte geschafft"

/** "1 Schritt", "4 Schritten": the number after "von". */
internal fun stepCount(n: Int): String = if (n == 1) "1 Schritt" else "$n Schritten"
