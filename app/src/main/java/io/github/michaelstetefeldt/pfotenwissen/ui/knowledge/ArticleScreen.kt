package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection
import io.github.michaelstetefeldt.pfotenwissen.data.db.CommentTarget
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Article
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentSubject
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.CommentDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.rememberCommentStarter
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.rememberFeedbackPrompt
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalReduceMotion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ArticleUiState(
    val loading: Boolean = true,
    val article: Article? = null,
    val read: Boolean = false,
    val comments: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ArticleViewModel(private val c: AppContainer, private val id: String) : ViewModel() {
    val state: StateFlow<ArticleUiState> = c.articles.observeArticle(id).flatMapLatest { article ->
        if (article == null) {
            flowOf(ArticleUiState(loading = false))
        } else {
            combine(c.articles.observeRead(id), c.comments.observeCountFor(subjectFor(article))) { read, comments ->
                ArticleUiState(loading = false, article = article, read = read, comments = comments)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArticleUiState())

    fun markRead() {
        viewModelScope.launch { c.articles.markRead(id) }
    }

    fun addComment(text: String) {
        val article = state.value.article ?: return
        viewModelScope.launch { c.comments.add(subjectFor(article), text, answerIndex = null) }
    }

    private fun subjectFor(article: Article) = CommentSubject(CommentTarget.ARTICLE, article.id, article.title)
}

/** [openDeeper]: „Mehr Tiefe“ starts unfolded, for a search hit found there. */
@Composable
fun ArticleRoute(articleId: String, onBack: () -> Unit, onComments: () -> Unit, openDeeper: Boolean = false) {
    val vm = appViewModel(key = "article-$articleId") { ArticleViewModel(it, articleId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val reader = remember { ArticleReader(context) }
    DisposableEffect(reader) { onDispose { reader.shutdown() } }
    val readerState by reader.state.collectAsStateWithLifecycle()
    val readAloud by reader.finished.collectAsStateWithLifecycle()
    // Listening to the whole article counts like reading it.
    LaunchedEffect(readAloud) { if (readAloud > 0) vm.markRead() }
    var deeperOpen by rememberSaveable { mutableStateOf(openDeeper) }

    ArticleScreen(
        state = state,
        deeperOpen = deeperOpen,
        onToggleDeeper = { deeperOpen = !deeperOpen },
        readerState = readerState,
        onRead = {
            state.article?.let { a -> reader.speak(ArticleReader.partsFor(a.title, a.teaser, a.body, withDeeper = deeperOpen)) }
        },
        onStopReading = reader::stop,
        onRetryReader = reader::retry,
        onOpenSpeechSettings = {
            // Not every device has this screen; then the general settings are the best we can do.
            val tts = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(tts) }
                .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        },
        onReachedEnd = vm::markRead,
        onAddComment = vm::addComment,
        onComments = onComments,
        onBack = onBack,
        feedbackPrompt = rememberFeedbackPrompt(),
    )
}

@Composable
fun ArticleScreen(
    state: ArticleUiState,
    deeperOpen: Boolean,
    onToggleDeeper: () -> Unit,
    readerState: ReaderState,
    onRead: () -> Unit,
    onStopReading: () -> Unit,
    onReachedEnd: () -> Unit,
    onAddComment: (String) -> Unit,
    onComments: () -> Unit,
    onBack: () -> Unit,
    /** Before the first comment anywhere: name and experience, once (see [rememberCommentStarter]). */
    feedbackPrompt: FeedbackPrompt,
    listState: LazyListState = rememberLazyListState(),
    onRetryReader: () -> Unit = {},
    onOpenSpeechSettings: () -> Unit = {},
) {
    val comment = rememberCommentStarter(feedbackPrompt)
    var explainReader by rememberSaveable { mutableStateOf(false) }
    val article = state.article
    Scaffold(
        topBar = {
            AppTopBar(article?.categoryTitle?.ifBlank { "Wissen" } ?: "Wissen", onBack = onBack, actions = {
                if (article != null) {
                    val speaking = readerState is ReaderState.Speaking || readerState is ReaderState.Preparing
                    val unavailable = readerState is ReaderState.Unavailable
                    // Stays visible when no voice is there: a tap explains why and tries again (a voice may be installed by now).
                    IconButton(onClick = {
                        when {
                            unavailable -> { onRetryReader(); explainReader = true }
                            speaking -> onStopReading()
                            else -> onRead()
                        }
                    }) {
                        Icon(
                            when {
                                unavailable -> Icons.AutoMirrored.Rounded.VolumeOff
                                speaking -> Icons.Rounded.Stop
                                else -> Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = when {
                                unavailable -> "Vorlesen nicht verfügbar"
                                speaking -> "Vorlesen stoppen"
                                else -> "Vorlesen"
                            },
                        )
                    }
                }
            })
        },
    ) { padding ->
        when {
            state.loading -> LoadingBox(Modifier.padding(padding))
            article == null -> EmptyState(
                emoji = "📭",
                title = "Artikel nicht gefunden",
                text = "Vielleicht wurde das Paket entfernt oder aktualisiert.",
                modifier = Modifier.padding(padding),
            )
            else -> ArticleContent(article, state, deeperOpen, onToggleDeeper, onReachedEnd, comment::open, onComments, listState, Modifier.padding(padding))
        }
    }
    if (explainReader && readerState is ReaderState.Unavailable) {
        AlertDialog(
            onDismissRequest = { explainReader = false },
            title = { Text("Vorlesen geht gerade nicht") },
            text = { Text(readerState.message) },
            confirmButton = {
                TextButton(onClick = {
                    explainReader = false
                    onOpenSpeechSettings()
                }) { Text("Zu den Einstellungen") }
            },
            dismissButton = { TextButton(onClick = { explainReader = false }) { Text("OK") } },
        )
    }
    if (article != null) {
        comment.Dialogs {
            CommentDialog(
                title = "Kommentar zum Artikel",
                context = article.title,
                onSave = { text, _ ->
                    onAddComment(text)
                    comment.close()
                },
                onDismiss = comment::close,
            )
        }
    }
}

@Composable
private fun ArticleContent(
    article: Article,
    state: ArticleUiState,
    deeperOpen: Boolean,
    onToggleDeeper: () -> Unit,
    onReachedEnd: () -> Unit,
    onWrite: () -> Unit,
    onComments: () -> Unit,
    listState: LazyListState,
    modifier: Modifier,
) {
    val feedback = LocalFeedbackColors.current
    val reduceMotion = LocalReduceMotion.current
    // Read = the end of the short part (the tip) was completely on screen, and the article was open for a
    // moment. Opening alone does not count - also not on a tablet that shows the whole article at once.
    LaunchedEffect(article.id, state.read) {
        if (state.read) return@LaunchedEffect
        coroutineScope {
            val minimumTime = launch { delay(MIN_OPEN_MS) }
            snapshotFlow {
                val info = listState.layoutInfo
                info.visibleItemsInfo.any { it.key == END_OF_SHORT_PART && it.offset + it.size <= info.viewportEndOffset }
            }.filter { it }.first()
            minimumTime.join()
        }
        onReachedEnd()
    }
    LazyColumn(
        modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "title") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(article.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                if (article.teaser.isNotBlank()) {
                    Text(article.teaser, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Etwa ${article.minutes} Min. Lesezeit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (article.body.summary.isNotEmpty()) {
            item(key = "summary") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Das Wichtigste in Kürze", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                        article.body.summary.forEach { Bullet(it, MaterialTheme.typography.bodyLarge) }
                    }
                }
            }
        }
        article.body.sections.forEachIndexed { i, section -> item(key = "section-$i") { Section(section) } }
        item(key = END_OF_SHORT_PART) {
            if (article.body.tip.isNotBlank()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("💡 Praxistipp", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                        Text(article.body.tip, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        if (article.body.deeper.isNotEmpty()) {
            item(key = "deeper-toggle") {
                OutlinedButton(onClick = onToggleDeeper, modifier = Modifier.fillMaxWidth()) {
                    Icon(if (deeperOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                    Text(if (deeperOpen) "Mehr Tiefe zuklappen" else "Mehr Tiefe: Studienlage und Hintergründe", modifier = Modifier.padding(start = 8.dp))
                }
            }
            item(key = "deeper") {
                AnimatedVisibility(
                    visible = deeperOpen,
                    enter = if (reduceMotion) EnterTransition.None else expandVertically(),
                    exit = if (reduceMotion) ExitTransition.None else shrinkVertically(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        article.body.deeper.forEach { Section(it) }
                    }
                }
            }
        }
        if (article.body.sources.isNotEmpty()) {
            item(key = "sources") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HorizontalDivider()
                    Text("Quellen", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
                    article.body.sources.forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item(key = "footer") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (state.read) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = feedback.good)
                        Text("Gelesen", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
                    }
                }
                TextButton(onClick = onWrite) { Text("Kommentar oder andere Meinung zu diesem Artikel") }
                if (state.comments > 0) {
                    TextButton(onClick = onComments) {
                        Text(if (state.comments == 1) "Dein Kommentar hierzu: unter „Meine Kommentare“" else "Deine ${state.comments} Kommentare hierzu: unter „Meine Kommentare“")
                    }
                }
                Text("Artikel-ID: ${article.id}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Section(section: ArticleSection) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(section.heading, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(section.text, style = MaterialTheme.typography.bodyLarge)
        section.points.forEach { Bullet(it, MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun Bullet(text: String, style: androidx.compose.ui.text.TextStyle) {
    // One TalkBack stop per point; the dot itself is decoration.
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text("•", style = style, modifier = Modifier.padding(end = 8.dp).clearAndSetSemantics {})
        Text(text, style = style, modifier = Modifier.weight(1f))
    }
}

private const val END_OF_SHORT_PART = "tip"

/** Minimum time an article is open before it can count as read. */
private const val MIN_OPEN_MS = 8_000L
