package io.github.michaelstetefeldt.pfotenwissen.games.sequence

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.SequenceItem
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.GameStatusRow
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.ReviewEntry
import io.github.michaelstetefeldt.pfotenwissen.games.elapsedSince
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import io.github.michaelstetefeldt.pfotenwissen.games.rememberStartTime
import io.github.michaelstetefeldt.pfotenwissen.games.shuffledDifferently
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlin.random.Random

/**
 * Put steps in order by tapping them one after another. Tapping instead of dragging works one-handed,
 * with screen readers and without fine motor precision.
 */
object SequenceGame : MiniGame {
    override val id = "sequence"
    override val title = "Reihenfolge"
    override val emoji = "🔢"
    override val tagline = "Bring Abläufe in die richtige Reihenfolge."
    override val howTo = "Tippe die Schritte der Reihe nach an – zuerst den ersten, dann den zweiten und so weiter. " +
        "Passt ein Schritt noch nicht, bekommst du einen Hinweis und versuchst es nochmal. " +
        "Punkte gibt es für jeden Schritt, der beim ersten Versuch sitzt. Keine Zeitbegrenzung."
    override val kind = GameContentKind.SEQUENCE
    override val minItems = 1
    override val calm = true

    const val ROUNDS = 2

    @Composable
    override fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
        val items = (content as GameContent.Sequences).items
        val game = remember(seed) {
            val random = Random(seed)
            SequenceSession(items.shuffled(random).take(ROUNDS), random)
        }
        SequenceScreen(game, settings, onFinish)
    }
}

/** One sequence to solve. */
class SequenceRound(val item: SequenceItem, random: Random) {
    /** Step indices in the order they are offered on screen. */
    val offered: List<Int> = item.steps.indices.toList().shuffledDifferently(random)
    val placed = mutableStateListOf<Int>()
    var lastWrong by mutableStateOf<Int?>(null)
        private set
    var mistakes by mutableIntStateOf(0)
        private set
    var firstTryCorrect by mutableIntStateOf(0)
        private set
    private var currentHadMistake = false

    val done: Boolean get() = placed.size == item.steps.size

    /** The last step is placed automatically, so it does not count. */
    val maxScore: Int get() = item.steps.size - 1

    /** Returns true if [stepIndex] is the correct next step. */
    fun tap(stepIndex: Int): Boolean {
        if (done || stepIndex in placed || stepIndex !in item.steps.indices) return false
        if (stepIndex != placed.size) {
            mistakes++
            currentHadMistake = true
            lastWrong = stepIndex
            return false
        }
        placed += stepIndex
        if (!currentHadMistake) firstTryCorrect++
        currentHadMistake = false
        lastWrong = null
        if (placed.size == item.steps.size - 1) placed += item.steps.size - 1
        return true
    }
}

class SequenceSession(items: List<SequenceItem>, random: Random) {
    val rounds: List<SequenceRound> = items.map { SequenceRound(it, random) }
    var index by mutableIntStateOf(0)
        private set

    val current: SequenceRound get() = rounds[index]
    val isLast: Boolean get() = index == rounds.lastIndex

    fun next() {
        if (!isLast) index++
    }

    fun outcome(durationMs: Long): GameOutcome {
        val score = rounds.sumOf { it.firstTryCorrect }
        val max = rounds.sumOf { it.maxScore }
        return GameOutcome(
            score = score,
            maxScore = max,
            durationMs = durationMs,
            headline = if (score == max) "Alle Schritte auf Anhieb richtig!" else "$score von $max Schritten auf Anhieb richtig",
            review = rounds.map { r ->
                ReviewEntry(
                    prompt = r.item.title,
                    answer = r.item.steps.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"),
                    explanation = r.item.explanation.ifBlank { null },
                    correct = r.mistakes == 0,
                )
            },
        )
    }
}

@Composable
internal fun SequenceScreen(game: SequenceSession, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
    val haptics = rememberHaptics(settings)
    val start = rememberStartTime()
    val feedback = LocalFeedbackColors.current
    val round = game.current
    val scroll = rememberScrollState()
    LaunchedEffect(game.index) { scroll.scrollTo(0) }

    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GameStatusRow(left = "Ablauf ${game.index + 1} von ${game.rounds.size}", right = "Fehlversuche: ${round.mistakes}")
        Text(round.item.title, style = MaterialTheme.typography.titleLarge)
        Text(
            round.item.instruction.ifBlank { "Tippe die Schritte in der richtigen Reihenfolge an." },
            style = MaterialTheme.typography.bodyMedium,
        )

        // Already placed steps.
        round.placed.forEachIndexed { position, stepIndex ->
            Card(
                colors = CardDefaults.cardColors(containerColor = feedback.goodContainer, contentColor = feedback.onGoodContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${position + 1}.", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(10.dp))
                    Text(round.item.steps[stepIndex], style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        if (!round.done) {
            Text(
                "Was kommt als ${round.placed.size + 1}.?",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            round.offered.filter { it !in round.placed }.forEach { stepIndex ->
                val wrong = round.lastWrong == stepIndex
                val container by animateColorAsState(
                    if (wrong) feedback.almostContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    label = "step",
                )
                OutlinedCard(
                    onClick = { if (round.tap(stepIndex)) haptics.good() else haptics.bad() },
                    colors = CardDefaults.outlinedCardColors(containerColor = container),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(round.item.steps[stepIndex], style = MaterialTheme.typography.bodyLarge)
                        if (wrong) {
                            Text(
                                "Das kommt erst später.",
                                style = MaterialTheme.typography.labelMedium,
                                color = feedback.almost,
                            )
                        }
                    }
                }
            }
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (round.mistakes == 0) "✓ Fehlerfrei!" else "Geschafft!",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (round.item.explanation.isNotBlank()) {
                        Text(round.item.explanation, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Button(
                onClick = {
                    if (game.isLast) onFinish(game.outcome(elapsedSince(start))) else game.next()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(if (game.isLast) "Fertig" else "Nächster Ablauf")
            }
        }
    }
}
