package io.github.michaelstetefeldt.pfotenwissen.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.learn.Leitner
import io.github.michaelstetefeldt.pfotenwissen.core.learn.WeeklyGoal
import io.github.michaelstetefeldt.pfotenwissen.data.repo.BoxStats
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CategoryStat
import io.github.michaelstetefeldt.pfotenwissen.data.repo.Totals
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.CategoryProgress
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import io.github.michaelstetefeldt.pfotenwissen.ui.components.WeekGoalCard
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class ProgressUiState(
    val loading: Boolean = true,
    val weeks: List<WeeklyGoal.Week> = emptyList(),
    val today: Long = 0,
    val boxes: BoxStats? = null,
    val categories: List<CategoryStat> = emptyList(),
    val totals: Totals = Totals(0, 0, 0),
)

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModel(c: AppContainer) : ViewModel() {
    private val perTopic = c.currentTopic().flatMapLatest { t ->
        if (t == null) {
            flowOf<Pair<BoxStats?, List<CategoryStat>>>(null to emptyList())
        } else {
            combine(c.quiz.observeBoxStats(t.id), c.quiz.observeCategoryStats(t.id)) { b, cats -> b to cats }
        }
    }

    val state: StateFlow<ProgressUiState> = combine(
        c.quiz.observeWeeks(c.settings.settings.map { it.weeklyGoalDays }.distinctUntilChanged(), WEEKS),
        perTopic,
        c.quiz.observeTotals(),
    ) { weeks, (boxes, cats), totals ->
        ProgressUiState(false, weeks, c.quiz.today(), boxes, cats, totals)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState())

    companion object {
        const val WEEKS = 8
    }
}

@Composable
fun ProgressRoute(onSettings: () -> Unit) {
    val vm = appViewModel { ProgressViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    ProgressScreen(state, onSettings)
}

@Composable
fun ProgressScreen(state: ProgressUiState, onSettings: () -> Unit) {
    Scaffold(
        topBar = {
            AppTopBar("Fortschritt", actions = {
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
            state.weeks.lastOrNull()?.let { current -> item { WeekGoalCard(current, state.today) } }
            if (state.weeks.size > 1) item { WeekHistory(state.weeks) }
            item {
                InfoNote(
                    "Warum ein Wochenziel statt einer Tages-Serie? Ein verpasster Tag macht hier nichts kaputt. " +
                        "Serien erzeugen oft Druck und enden mit „jetzt ist es eh vorbei“ – ein Wochenziel bleibt erreichbar.",
                    emoji = "📅",
                )
            }
            state.boxes?.let { boxes -> item { BoxCard(boxes) } }
            item { TotalsCard(state.totals) }
            if (state.categories.isNotEmpty()) {
                item {
                    Column {
                        SectionTitle("Kapitel")
                        Text(
                            "Dunkler Balken: sitzt sicher (ab Fach 3). Heller Balken: schon geübt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.categories, key = { it.id }) { cat ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        CategoryProgress(cat.title, cat.safe, cat.answered, cat.total, Modifier.padding(14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekHistory(weeks: List<WeeklyGoal.Week>) {
    val feedback = LocalFeedbackColors.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val reached = weeks.count { it.reached }
            Text("Letzte ${weeks.size} Wochen", style = MaterialTheme.typography.titleMedium)
            Row(
                Modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics {
                    contentDescription = "In $reached von ${weeks.size} Wochen Ziel erreicht"
                },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                weeks.forEach { w ->
                    val fraction = (w.activeCount.toFloat() / 7f).coerceIn(0.08f, 1f)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(fraction)
                            .background(
                                if (w.reached) feedback.good else MaterialTheme.colorScheme.surfaceContainerHighest,
                                RoundedCornerShape(6.dp),
                            ),
                    )
                }
            }
            Text("Ziel erreicht in $reached von ${weeks.size} Wochen", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun BoxCard(boxes: BoxStats) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Karteikasten", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..Leitner.MAX_BOX).forEach { box ->
                    val safe = box >= Leitner.SAFE_BOX
                    Column(
                        Modifier
                            .weight(1f)
                            .background(
                                if (safe) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(vertical = 8.dp)
                            .semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("${boxes.counts[box]}", style = MaterialTheme.typography.titleMedium)
                        Text(if (box == 0) "neu" else "Fach $box", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                }
            }
            Text(
                "${boxes.safe} von ${boxes.total} Fragen sitzen sicher (ab Fach ${Leitner.SAFE_BOX}). " +
                    "Richtige Antworten wandern ein Fach weiter und kommen seltener, falsche zurück in Fach 1.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun TotalsCard(totals: Totals) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        FlowRow(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceAround) {
            Stat("${totals.answered}", "Antworten")
            Stat(if (totals.answered == 0) "–" else "${totals.correct * 100 / totals.answered} %", "richtig")
            Stat("${totals.games}", "Lernspiele")
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
