package io.github.michaelstetefeldt.pfotenwissen.ui.practice

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ExerciseStep
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Exercise
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.CommentDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.rememberCommentStarter
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.rememberFeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.Bullet
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ConfirmDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ReaderUnavailableDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.components.Section
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SourceList
import io.github.michaelstetefeldt.pfotenwissen.ui.components.openSpeechSettings
import io.github.michaelstetefeldt.pfotenwissen.ui.components.sourceLinksEnabled
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ArticleReader
import io.github.michaelstetefeldt.pfotenwissen.ui.knowledge.ReaderState
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExerciseUiState(
    val loading: Boolean = true,
    /** null once loaded: the exercise is not there (any more), for example after its pack was removed. */
    val exercise: Exercise? = null,
    /** The ids of the ticked steps, only of the steps the exercise has today. */
    val done: Set<String> = emptySet(),
    val comments: Int = 0,
)

/** What a read button reads: the whole exercise (top bar) or one step (the button next to it). */
sealed interface ReadAloud {
    data object Whole : ReadAloud

    data class Step(val id: String) : ReadAloud
}

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseViewModel(private val c: AppContainer, private val id: String) : ViewModel() {
    val state: StateFlow<ExerciseUiState> = c.exercises.observeExercise(id).flatMapLatest { exercise ->
        if (exercise == null) {
            flowOf(ExerciseUiState(loading = false))
        } else {
            combine(c.exercises.observeDoneSteps(id), c.comments.observeCountFor(exercise.commentSubject)) { done, comments ->
                ExerciseUiState(loading = false, exercise = exercise, done = done, comments = comments)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseUiState())

    /** Saved right away; there is nothing to keep in a saved state. */
    fun setStepDone(stepId: String, done: Boolean) {
        viewModelScope.launch { c.exercises.setStepDone(id, stepId, done) }
    }

    /** "Übung zurücksetzen": the ticks of this exercise go, all others stay. */
    fun reset() {
        viewModelScope.launch { c.exercises.reset(id) }
    }

    fun addComment(text: String) {
        val exercise = state.value.exercise ?: return
        viewModelScope.launch { c.comments.add(exercise.commentSubject, text, answerIndex = null) }
    }
}

@Composable
fun ExerciseRoute(exerciseId: String, onBack: () -> Unit, onOpenArticle: (articleId: String) -> Unit, onComments: () -> Unit) {
    val vm = appViewModel(key = "exercise-$exerciseId") { ExerciseViewModel(it, exerciseId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val reader = remember { ArticleReader(context) }
    // Leaving the page ends the reading, also for an article opened from here, as on an article page.
    DisposableEffect(reader) { onDispose { reader.shutdown() } }
    val readerState by reader.state.collectAsStateWithLifecycle()
    // During training the hands are busy: the screen stays on while an exercise is open.
    if (state.exercise != null) KeepScreenOn()

    ExerciseScreen(
        state = state,
        readerState = readerState,
        onRead = { what ->
            state.exercise?.let { exercise ->
                reader.speak(
                    when (what) {
                        ReadAloud.Whole -> wholeExerciseParts(exercise)
                        is ReadAloud.Step -> ExerciseSpeech.partsForStep(exercise, what.id)
                    },
                )
            }
        },
        onStopReading = reader::stop,
        onStepDone = vm::setStepDone,
        onReset = vm::reset,
        onAddComment = vm::addComment,
        onOpenArticle = onOpenArticle,
        onComments = onComments,
        onBack = onBack,
        feedbackPrompt = rememberFeedbackPrompt(),
        onRetryReader = reader::retry,
        onOpenSpeechSettings = { openSpeechSettings(context) },
        sourceLinks = sourceLinksEnabled(),
    )
}

/**
 * What the button in the top bar reads: the whole exercise ([ExerciseSpeech.partsFor]) and, as the page shows it right
 * under the title, the pack of an exercise that is not Pfotenwissen's own. The reading says "Grundlage: …" as well; it
 * must not leave out whose plan it is.
 */
internal fun wholeExerciseParts(exercise: Exercise): List<String> {
    val parts = ExerciseSpeech.partsFor(exercise)
    val pack = exercise.foreignPack ?: return parts
    // partsFor starts with the title.
    return parts.take(1) + foreignPackSpoken(pack) + parts.drop(1)
}

/** The window's screen stays on while this is in the composition. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
fun ExerciseScreen(
    state: ExerciseUiState,
    readerState: ReaderState,
    onRead: (ReadAloud) -> Unit,
    onStopReading: () -> Unit,
    onStepDone: (stepId: String, done: Boolean) -> Unit,
    onReset: () -> Unit,
    onAddComment: (String) -> Unit,
    onOpenArticle: (articleId: String) -> Unit,
    onComments: () -> Unit,
    onBack: () -> Unit,
    /** Before the first comment anywhere: name and experience, once (see [rememberCommentStarter]). */
    feedbackPrompt: FeedbackPrompt,
    listState: LazyListState = rememberLazyListState(),
    onRetryReader: () -> Unit = {},
    onOpenSpeechSettings: () -> Unit = {},
    /** The setting "Quellen als Links": off, the sources are plain text. */
    sourceLinks: Boolean = false,
) {
    val comment = rememberCommentStarter(feedbackPrompt)
    var explainReader by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val exercise = state.exercise
    // One reading at a time: while one runs, every read button stops it. A second one started on top would get mixed up
    // with the end of the first.
    val read: (ReadAloud) -> Unit = { what ->
        when {
            readerState is ReaderState.Unavailable -> {
                // A tap explains why and tries again (a voice may be installed by now).
                onRetryReader()
                explainReader = true
            }
            readerState.isBusy -> onStopReading()
            else -> onRead(what)
        }
    }
    Scaffold(
        topBar = {
            AppTopBar(exercise?.categoryTitle?.ifBlank { "Üben" } ?: "Üben", onBack = onBack, actions = {
                if (exercise != null) IconButton(onClick = { read(ReadAloud.Whole) }) { ReadIcon(readerState, readLabel = "Vorlesen") }
            })
        },
    ) { padding ->
        when {
            state.loading -> LoadingBox(Modifier.padding(padding))
            exercise == null -> EmptyState(
                emoji = "📭",
                title = "Diese Übung gibt es nicht mehr",
                text = "Vielleicht wurde das Paket entfernt oder aktualisiert.",
                modifier = Modifier.padding(padding),
                action = { OutlinedButton(onClick = onBack) { Text("Zurück") } },
            )
            else -> ExerciseContent(
                exercise = exercise,
                state = state,
                readerState = readerState,
                onRead = read,
                onStepDone = onStepDone,
                onOpenArticle = onOpenArticle,
                onWrite = comment::open,
                onComments = onComments,
                onAskReset = { confirmReset = true },
                listState = listState,
                sourceLinks = sourceLinks,
                modifier = Modifier.padding(padding),
            )
        }
    }
    if (explainReader && readerState is ReaderState.Unavailable) {
        ReaderUnavailableDialog(readerState.message, onOpenSettings = onOpenSpeechSettings, onDismiss = { explainReader = false })
    }
    if (exercise != null) {
        if (confirmReset) {
            ConfirmDialog(
                title = "Übung zurücksetzen?",
                text = "Alle Häkchen bei „${exercise.title}“ werden entfernt. Deine anderen Übungen und dein Lernfortschritt bleiben.",
                confirmLabel = "Zurücksetzen",
                onConfirm = {
                    onReset()
                    confirmReset = false
                },
                onDismiss = { confirmReset = false },
            )
        }
        comment.Dialogs {
            CommentDialog(
                title = "Kommentar zur Übung",
                context = exercise.title,
                onSave = { text, _ ->
                    onAddComment(text)
                    comment.close()
                },
                onDismiss = comment::close,
            )
        }
    }
}

private val ReaderState.isBusy: Boolean get() = this is ReaderState.Speaking || this is ReaderState.Preparing

/** Read, stop or "not available", like the button on an article page; [readLabel] says what it reads. */
@Composable
private fun ReadIcon(readerState: ReaderState, readLabel: String) {
    val unavailable = readerState is ReaderState.Unavailable
    val busy = readerState.isBusy
    Icon(
        when {
            unavailable -> Icons.AutoMirrored.Rounded.VolumeOff
            busy -> Icons.Rounded.Stop
            else -> Icons.AutoMirrored.Rounded.VolumeUp
        },
        contentDescription = when {
            unavailable -> "Vorlesen nicht verfügbar"
            busy -> "Vorlesen stoppen"
            else -> readLabel
        },
    )
}

@Composable
private fun ExerciseContent(
    exercise: Exercise,
    state: ExerciseUiState,
    readerState: ReaderState,
    onRead: (ReadAloud) -> Unit,
    onStepDone: (stepId: String, done: Boolean) -> Unit,
    onOpenArticle: (articleId: String) -> Unit,
    onWrite: () -> Unit,
    onComments: () -> Unit,
    onAskReset: () -> Unit,
    listState: LazyListState,
    sourceLinks: Boolean,
    modifier: Modifier,
) {
    val body = exercise.body
    val current = exercise.currentStep(state.done)
    LazyColumn(
        modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "title") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(exercise.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                exercise.foreignPack?.let { pack ->
                    Text(foreignPackNote(pack), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (exercise.goal.isNotBlank()) {
            item(key = "goal") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Ziel", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                        Text(exercise.goal, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        if (body.distinction.isNotBlank()) item(key = "distinction") { Section("Abgrenzung", body.distinction) }
        if (body.expectation.isNotBlank()) item(key = "expectation") { Section("Realistische Erwartung", body.expectation) }
        if (body.safety.isNotEmpty()) item(key = "safety") { SafetyNotes(body.safety) }
        if (exercise.steps.isNotEmpty()) {
            item(key = "steps") { StepsHeading(done = exercise.steps.count { it.id in state.done }, total = exercise.steps.size) }
            // By position: the validator keeps step ids unique, but a repeated key would crash the list.
            exercise.steps.forEachIndexed { i, step ->
                item(key = "step:$i") {
                    StepCard(
                        number = i + 1,
                        step = step,
                        done = step.id in state.done,
                        current = step.id == current?.id,
                        readerState = readerState,
                        onDone = { done -> onStepDone(step.id, done) },
                        onRead = { onRead(ReadAloud.Step(step.id)) },
                    )
                }
            }
        }
        if (body.rules.isNotEmpty()) item(key = "rules") { Points("Regeln", body.rules) }
        if (body.alternatives.isNotEmpty()) item(key = "alternatives") { Points("Andere Wege", body.alternatives) }
        if (body.basis.isNotBlank()) {
            item(key = "basis") {
                Text("Grundlage: ${body.basis}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Only articles the app has: the repository leaves out the others.
        if (exercise.articles.isNotEmpty()) {
            item(key = "articles") {
                Column {
                    Text("Passende Artikel", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    exercise.articles.forEach { article ->
                        TextButton(onClick = { onOpenArticle(article.id) }) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null)
                            Text(article.title, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
        if (body.sources.isNotEmpty()) {
            item(key = "sources") { SourceList(body.sources, body.sourceLinks, enabled = sourceLinks) }
        }
        item(key = "footer") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Small corners, not the full rounding: with a large font the labels wrap to three lines, and the round
                // ends would cut into their first letters (the shape clips the content).
                TextButton(onClick = onWrite, shape = MaterialTheme.shapes.small) { Text("Kommentar oder andere Meinung zu dieser Übung") }
                if (state.comments > 0) {
                    TextButton(onClick = onComments, shape = MaterialTheme.shapes.small) {
                        Text(if (state.comments == 1) "Dein Kommentar hierzu: unter „Meine Kommentare“" else "Deine ${state.comments} Kommentare hierzu: unter „Meine Kommentare“")
                    }
                }
                if (state.done.isNotEmpty()) OutlinedButton(onClick = onAskReset) { Text("Übung zurücksetzen") }
                // Copyable, because an error report needs it (see "Über" in the settings).
                SelectionContainer {
                    Text("Übungs-ID: ${exercise.id}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Safety notes in a neutral box: neither the alarm red of `error` nor the amber that stands for wrong answers. The icon
 * and the heading say what it is.
 */
@Composable
private fun SafetyNotes(notes: List<String>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Sicherheit", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                notes.forEach { Bullet(it) }
            }
        }
    }
}

/** A heading with a list of points (rules, other ways). */
@Composable
private fun Points(title: String, points: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        points.forEach { Bullet(it) }
    }
}

/**
 * "Schritte" and, in plain text below it, how far the user is. Nothing here is announced: the checkbox already says
 * each tick. A live region for "Alle Schritte geschafft" would not help either: it only speaks while it is on screen,
 * and when the last step is ticked further down, this item mostly is not.
 */
@Composable
private fun StepsHeading(done: Int, total: Int) {
    val feedback = LocalFeedbackColors.current
    val all = done >= total
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Schritte", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(
            if (all) ALL_STEPS_DONE else "$done von ${stepCount(total)} geschafft",
            style = MaterialTheme.typography.bodyMedium,
            color = if (all) feedback.good else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One step: the whole line with its number and title is the checkbox, at least 48 dp high, so TalkBack reads the title
 * with the state. The read button stands next to it as a control of its own. "Jetzt dran" marks the first open step
 * in words and with a frame; every step can be ticked in any order.
 */
@Composable
private fun StepCard(
    number: Int,
    step: ExerciseStep,
    done: Boolean,
    current: Boolean,
    readerState: ReaderState,
    onDone: (Boolean) -> Unit,
    onRead: () -> Unit,
) {
    OutlinedCard(
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = if (current) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .toggleable(value = done, onValueChange = onDone, role = Role.Checkbox)
                        .padding(start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = done, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                    Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        // With a large font "Jetzt dran" moves below the number as a whole.
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Schritt $number", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (current) NowLabel()
                        }
                        Text(step.title, style = MaterialTheme.typography.titleMedium)
                    }
                }
                IconButton(onClick = onRead, modifier = Modifier.padding(end = 4.dp)) { ReadIcon(readerState, readLabel = "Schritt $number vorlesen") }
            }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(step.text, style = MaterialTheme.typography.bodyLarge)
                if (step.criterion.isNotBlank()) {
                    // The packs write "Weiter, wenn …" themselves: then only that beginning is bold, nothing goes in front.
                    val (lead, rest) = StepCriterion.parts(step.criterion)
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(lead) }
                            append(rest)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

/** "Jetzt dran": visible text, read with the step's title - not a state of its own that would hide the checkbox's. */
@Composable
private fun NowLabel(modifier: Modifier = Modifier) {
    Text(
        "Jetzt dran",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimary,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
