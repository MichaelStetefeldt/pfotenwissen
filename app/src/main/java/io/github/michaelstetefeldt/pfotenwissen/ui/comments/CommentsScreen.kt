package io.github.michaelstetefeldt.pfotenwissen.ui.comments

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.BuildConfig
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Comment
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentExport
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackLevel
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackProfile
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ConfirmDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class CommentsUiState(
    val loading: Boolean = true,
    val comments: List<Comment> = emptyList(),
    /** Name and experience from the settings, as they go into a hand-over. */
    val profile: FeedbackProfile = FeedbackProfile.None,
) {
    val unsent: List<Comment> get() = comments.filter { !it.sent }
    val sent: List<Comment> get() = comments.filter { it.sent }
}

/** Something was handed to the browser or the share sheet; the user tells us whether it went out. */
data class Handover(val ids: List<Long>, val left: Int, val viaGitHub: Boolean)

class CommentsViewModel(private val c: AppContainer) : ViewModel() {
    val state: StateFlow<CommentsUiState> = combine(
        c.comments.observeAll(),
        c.settings.settings.map { it.feedbackProfile }.distinctUntilChanged(),
    ) { comments, profile ->
        CommentsUiState(loading = false, comments = comments, profile = profile)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CommentsUiState())

    /** Only the packs the comments are about go into the text. */
    suspend fun packsFor(comments: List<Comment>): List<String> = c.comments.packLabelsFor(comments)

    fun update(comment: Comment, text: String) {
        viewModelScope.launch { c.comments.update(comment.id, text, comment.answerIndex, comment.answerText) }
    }

    fun delete(comment: Comment) {
        viewModelScope.launch { c.comments.delete(comment.id) }
    }

    fun addAppComment(text: String) {
        viewModelScope.launch { c.comments.add(CommentSubject.App, text, answerIndex = null) }
    }

    fun markSent(ids: List<Long>) {
        viewModelScope.launch { c.comments.markSent(ids) }
    }

    fun markUnsent(comment: Comment) {
        viewModelScope.launch { c.comments.markUnsent(comment.id) }
    }
}

@Composable
fun CommentsRoute(onBack: () -> Unit) {
    val vm = appViewModel { CommentsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    // Not saveable (no Bundle type); losing the question after Android ended the app is harmless.
    var handover by remember { mutableStateOf<Handover?>(null) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    CommentsScreen(
        state = state,
        onBack = onBack,
        onEdit = vm::update,
        onDelete = vm::delete,
        onAddAppComment = vm::addAppComment,
        onToggleSent = { comment -> if (comment.sent) vm.markUnsent(comment) else vm.markSent(listOf(comment.id)) },
        onGitHub = { withName ->
            scope.launch {
                val comments = state.unsent
                val draft = CommentExport.githubIssue(
                    BuildConfig.PROJECT_URL, comments, BuildConfig.VERSION_NAME, vm.packsFor(comments), state.profile, withName,
                )
                if (draft.included.isEmpty()) {
                    problem = "Der Kommentar ist zu lang für einen GitHub-Link. Nutze bitte „Teilen“."
                } else {
                    runCatching { uriHandler.openUri(draft.url) }
                        .onSuccess { handover = Handover(draft.included, draft.left, viaGitHub = true) }
                        .onFailure { problem = "Kein Browser gefunden. Nutze bitte „Teilen“." }
                }
            }
        },
        onShare = {
            scope.launch {
                val comments = state.unsent
                val draft = CommentExport.share(comments, BuildConfig.VERSION_NAME, vm.packsFor(comments), state.profile)
                when (share(context, CommentExport.shareSubject(draft.included.size), draft.text)) {
                    ShareResult.STARTED -> handover = Handover(draft.included, draft.left, viaGitHub = false)
                    ShareResult.NO_APP -> problem = "Auf diesem Gerät gibt es keine App, die Text teilen kann."
                    ShareResult.FAILED -> problem = "Das Teilen hat nicht geklappt. Versuch es bitte noch einmal oder nutze GitHub."
                }
            }
        },
        feedbackPrompt = rememberFeedbackPrompt(),
    )

    handover?.let { h ->
        AlertDialog(
            onDismissRequest = { handover = null },
            title = { Text("Abgeschickt?") },
            text = {
                Text(
                    buildString {
                        append(
                            if (h.viaGitHub) {
                                "Im Browser öffnet sich ein vorausgefülltes GitHub-Issue – der Text ist damit schon bei GitHub. " +
                                    "Öffentlich wird er erst, wenn du dort auf den Knopf zum Erstellen („Create“) tippst. " +
                                    "Dann erscheint das Issue unter deinem GitHub-Konto."
                            } else {
                                "Unterwegs ist die Nachricht erst, wenn du sie in der gewählten App abschickst."
                            },
                        )
                        when {
                            h.left == 1 -> append(" Ein weiterer Kommentar passt nicht mehr hinein – sende ihn danach noch einmal.")
                            h.left > 1 -> append(" ${h.left} weitere passen nicht mehr hinein – sende sie danach noch einmal.")
                        }
                        append(if (h.ids.size == 1) " Soll der Kommentar als übertragen markiert werden?" else " Sollen die ${h.ids.size} Kommentare als übertragen markiert werden?")
                        append(" Das geht auch später noch bei jedem Kommentar einzeln.")
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.markSent(h.ids)
                    handover = null
                }) { Text("Ja, abgeschickt") }
            },
            dismissButton = { TextButton(onClick = { handover = null }) { Text("Noch nicht") } },
        )
    }
    problem?.let { p ->
        AlertDialog(
            onDismissRequest = { problem = null },
            title = { Text("Das hat nicht geklappt") },
            text = { Text(p) },
            confirmButton = { TextButton(onClick = { problem = null }) { Text("OK") } },
        )
    }
}

private enum class ShareResult { STARTED, NO_APP, FAILED }

private fun share(context: Context, subject: String, text: String): ShareResult {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    // The chooser itself never fails, it just shows "no apps" - so look first (see <queries> in the manifest).
    if (send.resolveActivity(context.packageManager) == null) return ShareResult.NO_APP
    return try {
        context.startActivity(Intent.createChooser(send, "Kommentare teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ShareResult.STARTED
    } catch (_: ActivityNotFoundException) {
        ShareResult.NO_APP
    } catch (_: RuntimeException) {
        ShareResult.FAILED // e.g. a too large transaction
    }
}

@Composable
fun CommentsScreen(
    state: CommentsUiState,
    onBack: () -> Unit,
    onEdit: (Comment, String) -> Unit,
    onDelete: (Comment) -> Unit,
    onAddAppComment: (String) -> Unit,
    /** [withName]: the user ticked that their name goes into the (public) issue. */
    onGitHub: (withName: Boolean) -> Unit,
    onShare: () -> Unit,
    /** Before the first comment anywhere: name and experience, once (see [rememberCommentStarter]). */
    feedbackPrompt: FeedbackPrompt,
    onToggleSent: (Comment) -> Unit = {},
) {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val appComment = rememberCommentStarter(feedbackPrompt)
    // Off whenever the page opens: the name goes into a public issue only when ticked.
    var nameOnGitHub by rememberSaveable { mutableStateOf(false) }
    Scaffold(topBar = { AppTopBar("Meine Kommentare", onBack = onBack) }) { padding ->
        if (state.loading) {
            LoadingBox(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                InfoNote(
                    "Deine Kommentare bleiben auf diesem Handy (und in deiner Android-Sicherung, falls du sie eingeschaltet hast), bis du sie überträgst. " +
                        "Du kannst sie jederzeit ändern oder löschen – eine Änderung macht einen schon übertragenen Kommentar wieder „neu“.",
                    emoji = "💬",
                )
            }
            if (state.unsent.isNotEmpty()) {
                item {
                    SendCard(
                        count = state.unsent.size,
                        profile = state.profile,
                        nameOnGitHub = nameOnGitHub,
                        onNameOnGitHubChange = { nameOnGitHub = it },
                        onGitHub = { onGitHub(nameOnGitHub && state.profile.name.isNotBlank()) },
                        onShare = onShare,
                    )
                }
            }
            item {
                OutlinedButton(onClick = appComment::open, modifier = Modifier.fillMaxWidth()) { Text("Rückmeldung zur App schreiben") }
            }
            if (state.comments.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "✍️",
                        title = "Noch keine Kommentare",
                        text = "Unter jeder Erklärung, am Ende jedes Artikels und jeder Übung kannst du einen Kommentar oder eine andere Meinung festhalten.",
                    )
                }
            }
            if (state.unsent.isNotEmpty()) {
                item { SectionTitle("Noch nicht übertragen") }
                items(state.unsent, key = { it.id }) { CommentCard(it, onEdit = { editing = it.id }, onDelete = { deleting = it.id }, onToggleSent = { onToggleSent(it) }) }
            }
            if (state.sent.isNotEmpty()) {
                item { SectionTitle("Übertragen") }
                items(state.sent, key = { it.id }) { CommentCard(it, onEdit = { editing = it.id }, onDelete = { deleting = it.id }, onToggleSent = { onToggleSent(it) }) }
            }
        }
    }
    state.comments.firstOrNull { it.id == editing }?.let { comment ->
        CommentDialog(
            title = "Kommentar ändern",
            context = contextLine(comment),
            fixedAnswer = comment.answerText,
            initialText = comment.text,
            onSave = { text, _ ->
                onEdit(comment, text)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
    state.comments.firstOrNull { it.id == deleting }?.let { comment ->
        ConfirmDialog(
            title = "Kommentar löschen?",
            text = "„${comment.text.take(80)}${if (comment.text.length > 80) "…" else ""}“ wird von diesem Handy gelöscht.",
            confirmLabel = "Löschen",
            onConfirm = {
                onDelete(comment)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
    appComment.Dialogs {
        CommentDialog(
            title = "Rückmeldung zur App",
            context = "Was gefällt dir, was stört, was fehlt? Auch Fehler in der Bedienung gern hier.",
            onSave = { text, _ ->
                onAddAppComment(text)
                appComment.close()
            },
            onDismiss = appComment::close,
        )
    }
}

@Composable
private fun SendCard(
    count: Int,
    profile: FeedbackProfile,
    nameOnGitHub: Boolean,
    onNameOnGitHubChange: (Boolean) -> Unit,
    onGitHub: () -> Unit,
    onShare: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (count == 1) "1 Kommentar noch nicht übertragen" else "$count Kommentare noch nicht übertragen",
                style = MaterialTheme.typography.titleMedium,
            )
            // Without a name there is nothing to decide. Only the issue is meant: "Teilen" always names the sender,
            // so the label says which name and where it would go.
            if (profile.name.isNotBlank()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = nameOnGitHub, onValueChange = onNameOnGitHubChange, role = Role.Checkbox),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = nameOnGitHub, onCheckedChange = null)
                    Text(
                        "Meinen Namen „${profile.name}“ im Issue nennen (bei GitHub öffentlich sichtbar)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onGitHub, modifier = Modifier.weight(1f)) { Text("Als GitHub-Issue") }
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) { Text("Teilen …") }
            }
            Text(sendHint(profile), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun sendHint(profile: FeedbackProfile): String = buildString {
    append(
        "Ein GitHub-Issue ist öffentlich und erscheint unter deinem GitHub-Konto. „Teilen“ schickt den Text über eine " +
            "App deiner Wahl, zum Beispiel per E-Mail an eine Adresse, die du selbst eingibst. Mitgeschickt werden die Frage, der " +
            "Artikel- oder Übungstitel, gegebenenfalls die gewählte Antwort sowie die Version der App und der betroffenen Pakete.",
    )
    val name = profile.name.isNotBlank()
    val level = profile.level != FeedbackLevel.NONE
    when {
        name && level -> append(" Beim Teilen stehen dein Name und deine Erfahrung immer oben im Text. Im Issue steht die Erfahrung, der Name nur mit Häkchen.")
        name -> append(" Beim Teilen steht dein Name immer oben im Text, im Issue nur mit Häkchen.")
        level -> append(" Oben im Text steht außerdem deine Erfahrung.")
    }
}

@Composable
private fun CommentCard(comment: Comment, onEdit: () -> Unit, onDelete: () -> Unit, onToggleSent: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(contextLine(comment), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
            comment.answerText?.let { Text("Zur Antwort: „$it“", style = MaterialTheme.typography.bodySmall) }
            Text(comment.text, style = MaterialTheme.typography.bodyLarge)
            Text(
                buildString {
                    append(if (comment.updatedAt != comment.createdAt) "Geändert am " else "Geschrieben am ")
                    append(day(comment.updatedAt))
                    comment.sentAt?.let { append(" · übertragen am ").append(day(it)) }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEdit) { Text("Ändern") }
                TextButton(onClick = onDelete) { Text("Löschen") }
                TextButton(onClick = onToggleSent) { Text(if (comment.sent) "Als neu markieren" else "Als übertragen markieren") }
            }
        }
    }
}

private fun contextLine(c: Comment): String = when (c.target) {
    CommentTarget.QUESTION -> "Frage ${c.targetId.orEmpty()}: ${c.context}"
    CommentTarget.ARTICLE -> "Artikel: ${c.context}"
    CommentTarget.EXERCISE -> "Übung: ${c.context}"
    CommentTarget.APP -> "Zur App"
}

/** The app speaks German, so dates do too - whatever language the phone is set to. */
private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

private fun day(epochMs: Long): String = DAY_FORMAT.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
