package io.github.michaelstetefeldt.pfotenwissen.games.scenario

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.ScenarioItem
import io.github.michaelstetefeldt.pfotenwissen.core.learn.AnswerOrder
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.GameStatusRow
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.ReviewEntry
import io.github.michaelstetefeldt.pfotenwissen.games.elapsedSince
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import io.github.michaelstetefeldt.pfotenwissen.games.rememberStartTime
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlin.random.Random

/** "Hund verstehen": short everyday situations, read the dog, pick the most plausible interpretation or reaction. */
object ScenarioGame : MiniGame {
    override val id = "scenario"
    override val title = "Hund verstehen"
    override val emoji = "🐕"
    override val tagline = "Drei Alltagssituationen: Was ist da los?"
    override val howTo = "Du liest eine kurze Situation und wählst die beste Deutung oder Reaktion. " +
        "Danach erfährst du, worauf es ankommt. Achte auf das Gesamtbild: Körpersprache und Umgebung. Keine Zeitbegrenzung."
    override val kind = GameContentKind.SCENARIO
    override val minItems = ScenarioSession.ROUNDS
    override val calm = true

    @Composable
    override fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
        val items = (content as GameContent.Scenarios).items
        val game = remember(seed) { ScenarioSession(items, Random(seed)) }
        ScenarioScreen(game, settings, onFinish)
    }
}

class ScenarioSession(items: List<ScenarioItem>, random: Random, rounds: Int = ROUNDS) {
    val picked: List<ScenarioItem> = items.shuffled(random).take(rounds)
    private val orders: List<AnswerOrder> = picked.map { AnswerOrder.shuffled(it.options.size, random) }
    val results = mutableStateListOf<Boolean>()

    var index by mutableIntStateOf(0)
        private set

    /** Display index chosen for the current situation, null while undecided. */
    var chosen by mutableStateOf<Int?>(null)
        private set

    val current: ScenarioItem get() = picked[index]
    val isLast: Boolean get() = index == picked.lastIndex
    val options: List<String> get() = orders[index].order.map { current.options[it] }
    val correctDisplay: Int get() = orders[index].toDisplay(current.correct)

    fun choose(displayIndex: Int): Boolean? {
        if (chosen != null || displayIndex !in options.indices) return null
        chosen = displayIndex
        val correct = displayIndex == correctDisplay
        results += correct
        return correct
    }

    fun next() {
        if (chosen == null || isLast) return
        index++
        chosen = null
    }

    fun outcome(durationMs: Long): GameOutcome {
        val score = results.count { it }
        return GameOutcome(
            score = score,
            maxScore = picked.size,
            durationMs = durationMs,
            headline = "$score von ${picked.size} Situationen richtig eingeschätzt",
            review = picked.mapIndexed { i, item ->
                ReviewEntry(
                    prompt = item.title + ": " + item.question,
                    answer = item.options[item.correct],
                    explanation = item.explanation.ifBlank { null },
                    correct = results.getOrNull(i) == true,
                )
            },
        )
    }

    companion object {
        const val ROUNDS = 3
    }
}

@Composable
internal fun ScenarioScreen(game: ScenarioSession, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
    val haptics = rememberHaptics(settings)
    val start = rememberStartTime()
    val feedback = LocalFeedbackColors.current
    val scroll = rememberScrollState()
    LaunchedEffect(game.index) { scroll.scrollTo(0) }
    val item = game.current
    val chosen = game.chosen

    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GameStatusRow(left = "Situation ${game.index + 1} von ${game.picked.size}", right = "✓ ${game.results.count { it }}")
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleLarge)
                Text(item.situation, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Text(item.question, style = MaterialTheme.typography.titleMedium)

        game.options.forEachIndexed { i, option ->
            val isCorrect = i == game.correctDisplay
            val (container, content) = when {
                chosen == null -> MaterialTheme.colorScheme.surfaceContainerLow to MaterialTheme.colorScheme.onSurface
                isCorrect -> feedback.goodContainer to feedback.onGoodContainer
                i == chosen -> feedback.almostContainer to feedback.onAlmostContainer
                else -> MaterialTheme.colorScheme.surfaceContainerLow to MaterialTheme.colorScheme.onSurfaceVariant
            }
            OutlinedCard(
                onClick = { game.choose(i)?.let { if (it) haptics.good() else haptics.bad() } },
                enabled = chosen == null,
                colors = CardDefaults.outlinedCardColors(
                    containerColor = container,
                    contentColor = content,
                    disabledContainerColor = container,
                    disabledContentColor = content,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                val prefix = when {
                    chosen == null -> ""
                    isCorrect -> "✓ "
                    i == chosen -> "↻ "
                    else -> ""
                }
                Text(prefix + option, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(14.dp))
            }
        }

        if (chosen != null) {
            val right = chosen == game.correctDisplay
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (right) "✓ Gut beobachtet!" else "Nicht ganz – so passt es besser:",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (item.explanation.isNotBlank()) Text(item.explanation, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Button(
                onClick = { if (game.isLast) onFinish(game.outcome(elapsedSince(start))) else game.next() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(if (game.isLast) "Fertig" else "Nächste Situation")
            }
        }
    }
}
