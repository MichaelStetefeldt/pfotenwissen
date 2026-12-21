package io.github.michaelstetefeldt.pfotenwissen.games.baskets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.GameStatusRow
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.SortDeck
import io.github.michaelstetefeldt.pfotenwissen.games.SortResult
import io.github.michaelstetefeldt.pfotenwissen.games.elapsedSince
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import io.github.michaelstetefeldt.pfotenwissen.games.rememberStartTime
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlinx.coroutines.delay

/** The calm sorting game: no timer, one card at a time, with the reason after each choice. */
object BasketsGame : MiniGame {
    override val id = "baskets"
    override val title = "Sortierkörbe"
    override val emoji = "🧺"
    override val tagline = "In Ruhe sortieren – ohne Zeitdruck."
    override val howTo = "Du siehst eine Karte und zwei oder drei Körbe. Tippe auf den Korb, in den die Karte gehört. " +
        "Nach jeder Karte siehst du kurz, warum. Kein Zeitlimit – perfekt zum Runterkommen."
    override val kind = GameContentKind.CATEGORIZE
    override val minItems = 1
    override val calm = true

    @Composable
    override fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
        val state = remember(seed) { BasketsState(SortDeck.pick(content, seed)) }
        BasketsScreen(state, settings, onFinish)
    }
}

class BasketsState(val deck: SortDeck) {
    /** The card just sorted, shown with its reason until [next]. */
    var last by mutableStateOf<SortResult?>(null)
        private set

    val over: Boolean get() = deck.finished && last == null

    fun choose(basket: Int): SortResult? {
        if (last != null) return null
        val result = deck.sort(basket) ?: return null
        last = result
        return result
    }

    fun next() {
        last = null
    }
}

@Composable
internal fun BasketsScreen(state: BasketsState, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
    val haptics = rememberHaptics(settings)
    val start = rememberStartTime()
    val finish by rememberUpdatedState(onFinish)
    val colors = LocalFeedbackColors.current
    val deck = state.deck
    val last = state.last

    // Correct answers move on by themselves, wrong ones wait so the reason can be read.
    LaunchedEffect(last) {
        if (last != null && last.correct) {
            delay(if (last.entry.why.isNullOrBlank()) 900 else 1800)
            state.next()
        }
    }
    LaunchedEffect(state.over) {
        if (state.over) finish(deck.outcome(elapsedSince(start)))
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GameStatusRow(
            left = "Karte ${(deck.position + if (last == null) 1 else 0).coerceIn(1, deck.entries.size)} von ${deck.entries.size}",
            right = "✓ ${deck.correctCount}",
        )
        Text(deck.set.title, style = MaterialTheme.typography.titleMedium)

        val entry = last?.entry ?: deck.current
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            if (entry != null) {
                val (container, content) = when {
                    last == null -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
                    last.correct -> colors.goodContainer to colors.onGoodContainer
                    else -> colors.almostContainer to colors.onAlmostContainer
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 160.dp).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                    ) {
                        Text(entry.text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                        if (last != null) {
                            val target = deck.categories.getOrElse(last.entry.category) { "?" }
                            Text(
                                if (last.correct) "✓ Richtig: $target" else "↻ Gehört zu „$target“",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            last.entry.why?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            }
        }

        if (last != null && !last.correct) {
            Button(onClick = { state.next() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (deck.finished) "Zum Ergebnis" else "Weiter")
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            deck.categories.forEachIndexed { i, name ->
                val highlight = when {
                    last == null -> null
                    i == last.entry.category -> colors.goodContainer to colors.onGoodContainer
                    i == last.chosen -> colors.almostContainer to colors.onAlmostContainer
                    else -> null
                }
                FilledTonalButton(
                    onClick = { state.choose(i)?.let { if (it.correct) haptics.good() else haptics.bad() } },
                    enabled = last == null,
                    modifier = Modifier.weight(1f).height(104.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = if (highlight != null) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = highlight.first,
                            contentColor = highlight.second,
                            disabledContainerColor = highlight.first,
                            disabledContentColor = highlight.second,
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🧺", style = MaterialTheme.typography.titleLarge)
                        Text(name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 3)
                    }
                }
            }
        }
    }
}
