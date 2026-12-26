package io.github.michaelstetefeldt.pfotenwissen.ui.knowledge

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.search.ArticleSearchIndex
import io.github.michaelstetefeldt.pfotenwissen.core.search.MatchRange
import io.github.michaelstetefeldt.pfotenwissen.core.search.SearchText
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleChapter
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ArticleListItem
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModelWithState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.EmptyState
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SearchField
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import io.github.michaelstetefeldt.pfotenwissen.ui.components.rememberSpeechInput
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One search hit as its card shows it.
 *
 * @property inDeeper the snippet comes from „Mehr Tiefe“: the card says so, and the article opens with it unfolded
 */
data class KnowledgeHit(
    val article: ArticleListItem,
    val chapterTitle: String,
    val titleMatches: List<MatchRange>,
    val snippet: String,
    val snippetMatches: List<MatchRange>,
    val inDeeper: Boolean = false,
)

sealed interface KnowledgeSearch {
    /** No query: the page shows the chapters. */
    data object Off : KnowledgeSearch

    /** The query has nothing to search for yet (a single letter, only filler words): chapters plus a hint. */
    data object NeedsWord : KnowledgeSearch

    /** The search index is still being built: right after opening the page or switching to another topic. */
    data object Pending : KnowledgeSearch

    /** [alsoSearched]: words of the thesaurus that were searched as well (the status line names them). */
    data class Results(val hits: List<KnowledgeHit>, val alsoSearched: List<String> = emptyList()) : KnowledgeSearch
}

data class KnowledgeUiState(
    val loading: Boolean = true,
    val chapters: List<ArticleChapter> = emptyList(),
    val query: String = "",
    val search: KnowledgeSearch = KnowledgeSearch.Off,
) {
    val total: Int get() = chapters.sumOf { it.articles.size }
    val read: Int get() = chapters.sumOf { c -> c.articles.count { it.read } }
}

@OptIn(ExperimentalCoroutinesApi::class)
class KnowledgeViewModel(c: AppContainer, private val saved: SavedStateHandle) : ViewModel() {
    /** In the saved state, so the search survives Android ending the app in the background. */
    private val query: StateFlow<String> = saved.getStateFlow(QUERY_KEY, "")

    /** Searched right away on every change; the search is fast enough for every keystroke. */
    fun setQuery(text: String) {
        saved[QUERY_KEY] = text.take(MAX_QUERY_LENGTH)
    }

    private val selectedTopic = c.currentTopic()

    private class TopicIndex(val topicId: String, val index: ArticleSearchIndex)

    /**
     * The search index of the current topic. Building it reads the text of every article, so it is kept as long as the
     * page lives - also while an article is open on top of it or another tab is shown - and not built again each time
     * the page comes back. It follows changes of the articles all the same.
     */
    private val searchIndex: StateFlow<TopicIndex?> = selectedTopic.map { it?.id }.distinctUntilChanged().flatMapLatest { id ->
        if (id == null) flowOf(null) else c.articles.observeSearchIndex(id).map { TopicIndex(id, it) }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    val state: StateFlow<KnowledgeUiState> = selectedTopic.flatMapLatest { topic ->
        if (topic == null) {
            query.map { q -> KnowledgeUiState(loading = false, query = q, search = searchState(emptyList(), ArticleSearchIndex.EMPTY, q)) }
        } else {
            combine(
                c.articles.observeChapters(topic.id),
                // The chapters do not wait for the index; a search typed before it was ever built shows "Pending".
                searchIndex.map { it?.takeIf { built -> built.topicId == topic.id }?.index },
                query,
            ) { chapters, index, q -> Triple(chapters, index, q) }
                .mapLatest { (chapters, index, q) ->
                    KnowledgeUiState(loading = false, chapters = chapters, query = q, search = searchState(chapters, index, q))
                }
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), KnowledgeUiState(query = query.value))

    companion object {
        private const val QUERY_KEY = "query"

        /**
         * As much as the search reads ([SearchText.MAX_QUERY_CHARS]): a spoken question of up to that many characters
         * keeps its end, where the actual problem often is. Of a longer one the end is lost; speech input is cut after
         * its last whole word ([SearchText.cutQuery]).
         */
        const val MAX_QUERY_LENGTH = SearchText.MAX_QUERY_CHARS

        private fun searchState(chapters: List<ArticleChapter>, index: ArticleSearchIndex?, query: String): KnowledgeSearch {
            if (query.isBlank()) return KnowledgeSearch.Off
            if (!SearchText.hasSearchableWords(query)) return KnowledgeSearch.NeedsWord
            if (index == null) return KnowledgeSearch.Pending
            val listed = HashMap<String, Pair<ArticleListItem, String>>()
            for (chapter in chapters) for (article in chapter.articles) listed[article.id] = article to chapter.title
            val result = index.search(query)
            val hits = result.hits.mapNotNull { hit ->
                // An article that is not listed (yet) is left out; the index follows a moment later.
                listed[hit.articleId]?.let { (article, chapter) ->
                    KnowledgeHit(article, chapter, hit.titleMatches, hit.snippet, hit.snippetMatches, hit.inDeeper)
                }
            }
            return KnowledgeSearch.Results(hits, result.alsoSearched)
        }
    }
}

@Composable
fun KnowledgeRoute(onOpen: (articleId: String, deeper: Boolean) -> Unit, onSettings: () -> Unit) {
    val vm = appViewModelWithState { c, saved -> KnowledgeViewModel(c, saved) }
    val state by vm.state.collectAsStateWithLifecycle()
    KnowledgeScreen(state, onOpen, onSettings, onQueryChange = vm::setQuery)
}

/** [onOpen] gets [deeper] = true for a hit found in „Mehr Tiefe“: the article opens with it unfolded. */
@Composable
fun KnowledgeScreen(
    state: KnowledgeUiState,
    onOpen: (articleId: String, deeper: Boolean) -> Unit,
    onSettings: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    // The field keeps its own text and cursor, so typing never waits for the search. It survives rotation and the
    // way back from an article; the ViewModel learns every change and searches.
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(state.query, TextRange(state.query.length)))
    }
    val setQuery: (String) -> Unit = { text ->
        field = TextFieldValue(text, TextRange(text.length))
        onQueryChange(text)
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val speech = rememberSpeechInput(
        onResult = { setQuery(SearchText.cutQuery(it)) },
        onUnavailable = { scope.launch { snackbar.showSnackbar("Spracheingabe klappt auf diesem Gerät gerade nicht.") } },
    )
    val searchable = state.loading || state.total > 0
    // "Back" first ends the search, then leaves the page.
    BackHandler(enabled = searchable && field.text.isNotEmpty()) { setQuery("") }

    val chapterList = rememberLazyListState()
    val resultList = rememberLazyListState()
    // A new query starts at the best hit; the way back from an article keeps the place in the list.
    var listedQuery by rememberSaveable { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        if (state.query != listedQuery) {
            listedQuery = state.query
            resultList.scrollToItem(0)
        }
    }

    Scaffold(
        topBar = {
            AppTopBar("Wissen", actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Einstellungen") }
            })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (searchable) {
                SearchField(
                    value = field,
                    onValueChange = { value ->
                        // Pasted or dictated text beyond the limit is cut, not thrown away as a whole. By characters, unlike
                        // speech input: typing at the limit must not take back letters that are already there.
                        val fitting = if (value.text.length > KnowledgeViewModel.MAX_QUERY_LENGTH) {
                            value.copy(text = value.text.take(KnowledgeViewModel.MAX_QUERY_LENGTH))
                        } else {
                            value
                        }
                        val changed = fitting.text != field.text
                        field = fitting
                        if (changed) onQueryChange(fitting.text)
                    },
                    onClear = { setQuery("") },
                    placeholder = "Artikel durchsuchen",
                    onSpeech = speech,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
                // Always there, outside the lists: it stays in view however far a list is scrolled, and TalkBack
                // announces the change of its text (a line that only appears would not be announced reliably).
                Text(
                    searchStatus(state, small = SpanStyle(fontSize = MaterialTheme.typography.bodySmall.fontSize)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            val search = state.search
            when {
                state.loading -> LoadingBox()
                // Without articles there is no field either: the page says where articles come from.
                !searchable -> Chapters(state, chapterList, onOpen, top = 16.dp)
                search == KnowledgeSearch.Pending -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                search is KnowledgeSearch.Results -> SearchResults(search.hits, resultList, onOpen, onClear = { setQuery("") })
                else -> Chapters(state, chapterList, onOpen, top = LIST_TOP_BELOW_STATUS)
            }
        }
    }
}

/**
 * What the line below the search field says: how much was read, a hint, or how many hits there are - and, in [small]
 * letters, which words of the thesaurus were searched as well ("· auch gesucht: Rute").
 */
private fun searchStatus(state: KnowledgeUiState, small: SpanStyle): AnnotatedString {
    if (state.loading) return AnnotatedString("")
    return when (val search = state.search) {
        KnowledgeSearch.Off -> AnnotatedString("${state.read} von ${state.total} ${if (state.total == 1) "Artikel" else "Artikeln"} gelesen")
        KnowledgeSearch.NeedsWord -> AnnotatedString("Schreib ein Wort, nach dem du suchst, etwa „Leine“ oder „Angst“.")
        KnowledgeSearch.Pending -> AnnotatedString("Suche …")
        is KnowledgeSearch.Results -> buildAnnotatedString {
            append(if (search.hits.isEmpty()) "Keine Treffer" else "${search.hits.size} Treffer")
            if (search.alsoSearched.isNotEmpty()) withStyle(small) { append(" · auch gesucht: ${alsoSearchedWords(search.alsoSearched)}") }
        }
    }
}

/** At most [MAX_ALSO_SEARCHED] words, so that a long spoken question keeps the line short. */
internal fun alsoSearchedWords(words: List<String>): String =
    words.take(MAX_ALSO_SEARCHED).joinToString(", ") + if (words.size > MAX_ALSO_SEARCHED) " …" else ""

private const val MAX_ALSO_SEARCHED = 3

/** The lists start a little closer below the status line than below the top bar. */
private val LIST_TOP_BELOW_STATUS = 10.dp

@Composable
private fun Chapters(state: KnowledgeUiState, listState: LazyListState, onOpen: (String, Boolean) -> Unit, top: Dp) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "intro") {
            InfoNote(
                "Hintergrundwissen zum Nachlesen – jeweils kurz gefasst, „Mehr Tiefe“ klappst du bei Interesse auf. " +
                    "Ganz freiwillig: Lernen und Spielen klappt auch ohne.",
                emoji = "📖",
            )
        }
        if (state.total == 0) {
            item(key = "empty") {
                EmptyState(
                    emoji = "📚",
                    title = "Noch keine Artikel",
                    text = "Für dieses Thema gibt es noch keine Hintergrund-Artikel. Neue Inhalte kommen über die Bibliothek.",
                )
            }
            return@LazyColumn
        }
        state.chapters.forEach { chapter ->
            // ':' never occurs in ids, so chapter and article keys cannot collide (duplicate keys crash a LazyColumn).
            item(key = "chapter:${chapter.categoryId}") { SectionTitle(chapter.title) }
            items(chapter.articles, key = { "article:${it.id}" }) { article -> ArticleCard(article) { onOpen(article.id, false) } }
        }
    }
}

@Composable
private fun SearchResults(hits: List<KnowledgeHit>, listState: LazyListState, onOpen: (String, Boolean) -> Unit, onClear: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = LIST_TOP_BELOW_STATUS, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (hits.isEmpty()) {
            item(key = "none") {
                EmptyState(
                    emoji = "🔍",
                    title = "Nichts gefunden",
                    text = "Versuch ein anderes oder kürzeres Wort.",
                    action = { OutlinedButton(onClick = onClear) { Text("Suche löschen") } },
                )
            }
            return@LazyColumn
        }
        items(hits, key = { "hit:${it.article.id}" }) { hit -> HitCard(hit) { onOpen(hit.article.id, hit.inDeeper) } }
    }
}

@Composable
private fun ArticleCard(article: ArticleListItem, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        CardRow(article.read) {
            Text(article.title, style = MaterialTheme.typography.titleMedium)
            if (article.teaser.isNotBlank()) {
                Text(article.teaser, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ReadingTime(article)
        }
    }
}

@Composable
private fun HitCard(hit: KnowledgeHit, onClick: () -> Unit) {
    val bold = SpanStyle(fontWeight = FontWeight.Bold)
    // In the grey snippet the matches also get the full text colour, so they stand out without colour vision too.
    val strong = SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        CardRow(hit.article.read) {
            Text(hit.chapterTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(highlighted(hit.article.title, hit.titleMatches, bold), style = MaterialTheme.typography.titleMedium)
            if (hit.snippet.isNotBlank()) {
                Text(
                    highlighted(hit.snippet, hit.snippetMatches, strong),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ReadingTime(hit.article, foundInDeeper = hit.inDeeper)
        }
    }
}

@Composable
private fun CardRow(read: Boolean, content: @Composable () -> Unit) {
    val feedback = LocalFeedbackColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
        if (read) {
            // The reading line already says "Gelesen" for screen readers.
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = feedback.good, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

/** [foundInDeeper]: the search hit stands in „Mehr Tiefe“, which the article opens unfolded then. */
@Composable
private fun ReadingTime(article: ArticleListItem, foundInDeeper: Boolean = false) {
    Text(
        (if (article.read) "Gelesen · etwa ${article.minutes} Min." else "Etwa ${article.minutes} Min. Lesezeit") +
            if (foundInDeeper) " · Fundstelle in „Mehr Tiefe“" else "",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** [text] with the [ranges] in [style]; ranges outside the text are ignored. */
internal fun highlighted(text: String, ranges: List<MatchRange>, style: SpanStyle): AnnotatedString = buildAnnotatedString {
    append(text)
    for (range in ranges) {
        val start = range.start.coerceIn(0, text.length)
        val end = range.end.coerceIn(start, text.length)
        if (end > start) addStyle(style, start, end)
    }
}
