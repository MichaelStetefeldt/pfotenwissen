package io.github.michaelstetefeldt.pfotenwissen.ui.comments

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.BuildConfig
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Comment
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentExport
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class CommentsUiState(
    val loading: Boolean = true,
    val comments: List<Comment> = emptyList(),
    val packs: List<String> = emptyList(),
) {
    val unsent: List<Comment> get() = comments.filter { !it.sent }
    val sent: List<Comment> get() = comments.filter { it.sent }
}

/** Something was handed to the browser or the share sheet; the user tells us whether it went out. */
data class Handover(val ids: List<Long>, val left: Int, val viaGitHub: Boolean)

class CommentsViewModel(private val c: AppContainer) : ViewModel() {
    val state: StateFlow<CommentsUiState> = combine(c.comments.observeAll(), c.content.packs) { comments, packs ->
        CommentsUiState(loading = false, comments = comments, packs = packs.map(PackEntity::label))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CommentsUiState())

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
}

private fun PackEntity.label() = "$id v$version"

@Composable
fun CommentsRoute(onBack: () -> Unit) {
    val vm = appViewModel { CommentsViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    // Not saveable (no Bundle type); losing the question after Android ended the app is harmless.
    var handover by remember { mutableStateOf<Handover?>(null) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }

    CommentsScreen(
        state = state,
        onBack = onBack,
        onEdit = vm::update,
        onDelete = vm::delete,
        onAddAppComment = vm::addAppComment,
        onGitHub = {
            val draft = CommentExport.githubIssue(BuildConfig.PROJECT_URL, state.unsent, BuildConfig.VERSION_NAME, state.packs)
            if (draft.included.isEmpty()) {
                problem = "Der Kommentar ist zu lang für einen GitHub-Link. Nutze bitte „Teilen“."
            } else {
                runCatching { uriHandler.openUri(draft.url) }
                    .onSuccess { handover = Handover(draft.included, draft.left, viaGitHub = true) }
                    .onFailure { problem = "Kein Browser gefunden. Nutze bitte „Teilen“." }
            }
        },
        onShare = {
            val comments = state.unsent
            val ok = share(context, CommentExport.shareSubject(comments.size), CommentExport.shareText(comments, BuildConfig.VERSION_NAME, state.packs))
            if (ok) handover = Handover(comments.map { it.id }, left = 0, viaGitHub = false) else problem = "Keine App zum Teilen gefunden."
        },
    )

    handover?.let { h ->
        AlertDialog(
            onDismissRequest = { handover = null },
            title = { Text("Abgeschickt?") },
            text = {
                Text(
                    buildString {
                        append(
                            if (h.viaGitHub) "Im Browser öffnet sich ein vorausgefülltes GitHub-Issue. Erst mit „Submit new issue“ ist es abgeschickt (dafür brauchst du ein GitHub-Konto)."
                            else "Erst wenn du die Nachricht in der gewählten App abschickst, ist sie unterwegs.",
                        )
                        if (h.left > 0) append(" ${h.left} weitere passen nicht in ein Issue – sende sie danach noch einmal.")
                        append(" Sollen die Kommentare als übertragen markiert werden?")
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

private fun share(context: Context, subject: String, text: String): Boolean {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    return try {
        context.startActivity(Intent.createChooser(send, "Kommentare teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

@Composable
fun CommentsScreen(
    state: CommentsUiState,
    onBack: () -> Unit,
    onEdit: (Comment, String) -> Unit,
    onDelete: (Comment) -> Unit,
    onAddAppComment: (String) -> Unit,
    onGitHub: () -> Unit,
    onShare: () -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    var writing by rememberSaveable { mutableStateOf(false) }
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
                    "Deine Kommentare bleiben auf diesem Handy, bis du sie überträgst. Du kannst sie jederzeit ändern oder löschen – " +
                        "eine Änderung macht einen schon übertragenen Kommentar wieder „neu“.",
                    emoji = "💬",
                )
            }
            if (state.unsent.isNotEmpty()) {
                item { SendCard(state.unsent.size, onGitHub, onShare) }
            }
            item {
                OutlinedButton(onClick = { writing = true }, modifier = Modifier.fillMaxWidth()) { Text("Rückmeldung zur App schreiben") }
            }
            if (state.comments.isEmpty()) {
                item {
                    EmptyState(
                        emoji = "✍️",
                        title = "Noch keine Kommentare",
                        text = "Unter jeder Erklärung und am Ende jedes Artikels kannst du einen Kommentar oder eine andere Meinung festhalten.",
                    )
                }
            }
            if (state.unsent.isNotEmpty()) {
                item { SectionTitle("Noch nicht übertragen") }
                items(state.unsent, key = { it.id }) { CommentCard(it, onEdit = { editing = it.id }, onDelete = { deleting = it.id }) }
            }
            if (state.sent.isNotEmpty()) {
                item { SectionTitle("Übertragen") }
                items(state.sent, key = { it.id }) { CommentCard(it, onEdit = { editing = it.id }, onDelete = { deleting = it.id }) }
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
    if (writing) {
        CommentDialog(
            title = "Rückmeldung zur App",
            context = "Was gefällt dir, was stört, was fehlt? Auch Fehler in der Bedienung gern hier.",
            onSave = { text, _ ->
                onAddAppComment(text)
                writing = false
            },
            onDismiss = { writing = false },
        )
    }
}

@Composable
private fun SendCard(count: Int, onGitHub: () -> Unit, onShare: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (count == 1) "1 Kommentar noch nicht übertragen" else "$count Kommentare noch nicht übertragen",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onGitHub, modifier = Modifier.weight(1f)) { Text("Als GitHub-Issue") }
                OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) { Text("Teilen …") }
            }
            Text(
                "GitHub-Issues sind öffentlich sichtbar und brauchen ein GitHub-Konto. „Teilen“ schickt den Text über eine App deiner Wahl, " +
                    "zum Beispiel per E-Mail – die Adresse gibst du dort selbst ein. Mitgeschickt werden nur App- und Paketversion.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun CommentCard(comment: Comment, onEdit: () -> Unit, onDelete: () -> Unit) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEdit) { Text("Ändern") }
                TextButton(onClick = onDelete) { Text("Löschen") }
            }
        }
    }
}

private fun contextLine(c: Comment): String = when (c.target) {
    CommentTarget.QUESTION -> "Frage ${c.targetId.orEmpty()}: ${c.context}"
    CommentTarget.ARTICLE -> "Artikel: ${c.context}"
    CommentTarget.APP -> "Zur App"
}

/** The app speaks German, so dates do too - whatever language the phone is set to. */
private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

private fun day(epochMs: Long): String = DAY_FORMAT.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
