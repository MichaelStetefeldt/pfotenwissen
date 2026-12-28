package io.github.michaelstetefeldt.pfotenwissen.ui.quiz

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.heading
import androidx.compose.runtime.remember
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.michaelstetefeldt.pfotenwissen.data.repo.QuizQuestion
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModelWithState
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.CommentDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.rememberCommentStarter
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.rememberFeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SourceLine
import io.github.michaelstetefeldt.pfotenwissen.ui.components.sourceLinksEnabled
import io.github.michaelstetefeldt.pfotenwissen.ui.difficultyLabel
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors

@Composable
fun QuizRoute(
    mode: String,
    categoryId: String?,
    onClose: () -> Unit,
    onPlayGame: (String) -> Unit,
    onFocus: () -> Unit,
    onOpenArticle: (String) -> Unit,
) {
    val quizMode = QuizMode.fromKey(mode)
    val vm = appViewModelWithState(key = "quiz-$mode-$categoryId") { container, saved -> QuizViewModel(container, quizMode, categoryId, saved) }
    val state by vm.state.collectAsStateWithLifecycle()
    QuizScreen(
        state = state,
        onSelect = vm::select,
        onCheck = vm::check,
        onDontKnow = vm::dontKnow,
        onNext = vm::next,
        onAgain = vm::load,
        onClose = onClose,
        onPlayGame = onPlayGame,
        onFocus = onFocus,
        onOpenArticle = onOpenArticle,
        onComment = vm::addComment,
        feedbackPrompt = rememberFeedbackPrompt(),
        sourceLinks = sourceLinksEnabled(),
    )
}

@Composable
fun QuizScreen(
    state: QuizUiState,
    onSelect: (Int) -> Unit,
    onCheck: () -> Unit,
    onDontKnow: () -> Unit,
    onNext: () -> Unit,
    onAgain: () -> Unit,
    onClose: () -> Unit,
    onPlayGame: (String) -> Unit,
    onFocus: () -> Unit,
    onOpenArticle: (String) -> Unit = {},
    onComment: (text: String, shownAnswer: Int?) -> Unit = { _, _ -> },
    /** Before the first comment anywhere: name and experience, once (see [rememberCommentStarter]). */
    feedbackPrompt: FeedbackPrompt,
    /** The setting "Quellen als Links": off, the source under the explanation is plain text. */
    sourceLinks: Boolean = false,
) {
    Scaffold(topBar = { AppTopBar(state.title, onBack = onClose) }) { padding ->
        val modifier = Modifier.padding(padding)
        val question = state.current
        when {
            state.loading -> LoadingBox(modifier)
            state.emptyMessage != null -> EmptyState(
                emoji = "🐾",
                title = "Keine Fragen",
                text = state.emptyMessage,
                modifier = modifier,
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onFocus) { Text("Fokus ändern") }
                        Button(onClick = onClose) { Text("Zurück") }
                    }
                },
            )
            state.finished -> RoundSummary(state, onAgain, onClose, onPlayGame, modifier)
            question != null -> QuestionView(state, question, onSelect, onCheck, onDontKnow, onNext, onOpenArticle, onComment, feedbackPrompt, sourceLinks, modifier)
        }
    }
}

@Composable
private fun QuestionView(
    state: QuizUiState,
    q: QuizQuestion,
    onSelect: (Int) -> Unit,
    onCheck: () -> Unit,
    onDontKnow: () -> Unit,
    onNext: () -> Unit,
    onOpenArticle: (String) -> Unit,
    onComment: (text: String, shownAnswer: Int?) -> Unit,
    feedbackPrompt: FeedbackPrompt,
    sourceLinks: Boolean,
    modifier: Modifier,
) {
    val comment = rememberCommentStarter(feedbackPrompt, q.id)
    comment.Dialogs {
        CommentDialog(
            title = "Kommentar zur Frage",
            context = q.text,
            answers = q.options,
            onSave = { text, answer ->
                onComment(text, answer)
                comment.close()
            },
            onDismiss = comment::close,
        )
    }
    val scroll = rememberScrollState()
    val answered = state.answered
    val feedback = LocalFeedbackColors.current
    // These run once per question - not again when coming back from an article ("Mehr dazu"): the saved
    // scroll position is kept then.
    var shownIndex by rememberSaveable { mutableIntStateOf(-1) }
    var revealedIndex by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(state.index) {
        if (shownIndex != state.index) {
            scroll.scrollTo(0)
            shownIndex = state.index
        }
    }
    // After answering, scroll the explanation into view: it is the point of the learning mode.
    val explanation = remember { BringIntoViewRequester() }
    LaunchedEffect(state.index, answered != null) {
        if (answered != null && revealedIndex != state.index) {
            explanation.bringIntoView()
            revealedIndex = state.index
        }
    }

    Column(modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(scroll).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Frage ${state.index + 1} von ${state.questions.size}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(difficultyLabel(q.difficulty), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LinearProgressIndicator(
                progress = { (state.index + if (answered != null) 1 else 0).toFloat() / state.questions.size },
                modifier = Modifier.fillMaxWidth(),
                drawStopIndicator = {},
            )
            // A plain label, not a (disabled) chip: it is information, not a control.
            Text(
                q.categoryTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Text(q.text, style = MaterialTheme.typography.titleLarge)
            if (q.isMulti) {
                Text(
                    "Wähle ${q.correct.size} Antworten und tippe dann auf „Prüfen“.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            q.options.forEachIndexed { i, option ->
                OptionCard(
                    text = option,
                    selected = i in state.selected,
                    isCorrect = i in q.correct,
                    revealed = answered != null,
                    multi = q.isMulti,
                    onClick = { onSelect(i) },
                )
            }

            if (answered != null) {
                Column(
                    Modifier.bringIntoViewRequester(explanation),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (answered.correct) feedback.goodContainer else feedback.almostContainer,
                            contentColor = if (answered.correct) feedback.onGoodContainer else feedback.onAlmostContainer,
                        ),
                        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                when {
                                    answered.correct -> "✓ Richtig!"
                                    answered.gaveUp -> "Kein Problem – so ist es:"
                                    else -> "Fast! So ist es richtig:"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(q.explanation, style = MaterialTheme.typography.bodyLarge)
                            q.nuance?.takeIf { it.isNotBlank() }?.let {
                                Text("Gut zu wissen: $it", style = MaterialTheme.typography.bodyMedium)
                            }
                            q.source?.takeIf { it.isNotBlank() }?.let { SourceLine(it, q.sourceLinks, enabled = sourceLinks) }
                        }
                    }
                    if (!answered.correct) {
                        Text(
                            "Diese Frage kommt ins Fehlertraining und taucht bald wieder auf.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    q.article?.let { article ->
                        TextButton(onClick = { onOpenArticle(article.id) }) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null)
                            Text("Mehr dazu: ${article.title}", modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    TextButton(onClick = comment::open) { Text("Kommentar oder andere Meinung") }
                    if (state.commentSavedFor == q.id) {
                        Text(
                            "✓ Gespeichert. Übertragen kannst du ihn unter Einstellungen → „Meine Kommentare“.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    // Outside the live-region card, so TalkBack does not read it after every answer. Copyable,
                    // because an error report needs it (see "Über" in the settings).
                    SelectionContainer {
                        Text(
                            "Frage-ID: ${q.id}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // The next step stays on screen: nobody has to hunt for the button below the fold.
        if (scroll.canScrollForward) HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (answered == null) {
                TextButton(onClick = onDontKnow, modifier = Modifier.heightIn(min = 48.dp)) { Text("Weiß ich nicht") }
                Spacer(Modifier.weight(1f))
                if (q.isMulti) {
                    Button(onClick = onCheck, enabled = state.selected.isNotEmpty(), modifier = Modifier.heightIn(min = 52.dp)) {
                        Text("Prüfen")
                    }
                }
            } else {
                Button(onClick = onNext, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(if (state.isLastQuestion) "Zur Auswertung" else "Weiter")
                }
            }
        }
    }
}

@Composable
private fun OptionCard(
    text: String,
    selected: Boolean,
    isCorrect: Boolean,
    revealed: Boolean,
    multi: Boolean,
    onClick: () -> Unit,
) {
    val feedback = LocalFeedbackColors.current
    val scheme = MaterialTheme.colorScheme
    val (container, content, border) = when {
        revealed && isCorrect -> Triple(feedback.goodContainer, feedback.onGoodContainer, feedback.good)
        revealed && selected -> Triple(feedback.almostContainer, feedback.onAlmostContainer, feedback.almost)
        revealed -> Triple(scheme.surface, scheme.onSurfaceVariant, scheme.outlineVariant)
        selected -> Triple(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary)
        else -> Triple(scheme.surfaceContainerLow, scheme.onSurface, scheme.outlineVariant)
    }
    val marker = when {
        revealed && isCorrect -> "✓"
        revealed && selected -> "↻"
        multi -> if (selected) "☑" else "☐"
        else -> null
    }
    OutlinedCard(
        onClick = onClick,
        enabled = !revealed,
        colors = CardDefaults.outlinedCardColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container,
            disabledContentColor = content,
        ),
        border = BorderStroke(if (selected || (revealed && isCorrect)) 2.dp else 1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics {
                role = if (multi) Role.Checkbox else Role.RadioButton
                this.selected = selected
                if (revealed) stateDescription = if (isCorrect) "richtige Antwort" else if (selected) "deine Antwort, nicht richtig" else ""
            },
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (marker != null) {
                // Fixed width so the answer texts line up whatever the marker glyph is.
                Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                    Text(marker, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.width(12.dp))
            }
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun RoundSummary(
    state: QuizUiState,
    onAgain: () -> Unit,
    onClose: () -> Unit,
    onPlayGame: (String) -> Unit,
    modifier: Modifier,
) {
    val feedback = LocalFeedbackColors.current
    var interludeDismissed by rememberSaveable { mutableStateOf(false) }
    val total = state.results.size
    val correct = state.correctCount
    val (emoji, cheer) = when {
        total > 0 && correct == total -> "🏆" to "Alles richtig – stark!"
        total > 0 && correct * 10 >= total * 6 -> "💪" to "Gut gemacht!"
        else -> "🌱" to "Jede Runde bringt dich weiter."
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Decoration, as in EmptyState: TalkBack starts with "4 von 5 richtig", not with "Pokal".
        Text(emoji, style = MaterialTheme.typography.displaySmall, modifier = Modifier.clearAndSetSemantics {})
        Text("$correct von $total richtig", style = MaterialTheme.typography.headlineMedium)
        Text(cheer, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (correct < total) {
            Text(
                "Was nicht geklappt hat, kommt ins Fehlertraining: heute noch einmal, danach in wachsenden Abständen. " +
                    "So bleibt es langfristig hängen.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }

        val game = state.interlude
        if (game != null && !interludeDismissed) {
            InterludeOffer(game, onPlay = { onPlayGame(game.id) }, onDismiss = { interludeDismissed = true })
        }

        Button(onClick = onAgain, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Noch eine Runde") }
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Fertig") }

        Text(
            "Deine Antworten",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { heading() },
        )
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.questions.forEachIndexed { i, q ->
                    val ok = state.results.getOrNull(i) == true
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                if (ok) "✓" else "↻",
                                color = if (ok) feedback.good else feedback.almost,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(q.text, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** The optional break: always skippable, never forced. */
@Composable
private fun InterludeOffer(game: MiniGame, onPlay: () -> Unit, onDismiss: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Kleine Pause gefällig?", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Decoration, as on the cards of "Spiele" (ActionCard): the name of the game comes first.
                Text(game.emoji, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(end = 12.dp).clearAndSetSemantics {})
                Column(Modifier.weight(1f)) {
                    Text(game.title, style = MaterialTheme.typography.titleMedium)
                    Text(game.tagline, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onDismiss) { Text("Nein danke") }
                Spacer(Modifier.weight(1f))
                Button(onClick = onPlay, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)) {
                    Text("Spielen")
                }
            }
        }
    }
}

