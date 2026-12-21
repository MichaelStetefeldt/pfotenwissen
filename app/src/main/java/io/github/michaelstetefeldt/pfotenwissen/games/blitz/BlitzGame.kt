package io.github.michaelstetefeldt.pfotenwissen.games.blitz

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.GameStatusRow
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.ReviewEntry
import io.github.michaelstetefeldt.pfotenwissen.games.TimerBar
import io.github.michaelstetefeldt.pfotenwissen.games.elapsedSince
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import io.github.michaelstetefeldt.pfotenwissen.games.rememberStartTime
import io.github.michaelstetefeldt.pfotenwissen.games.runFrames
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlin.random.Random

/**
 * "Blitzrunde": up to 10 statements, 60 seconds, true or false.
 *
 * The deck is deliberately limited: score = correct answers out of the deck. Guessing fast therefore does not pay
 * (expected half of them), reading carefully does. The time limit only adds a little urgency.
 * With a narrow focus the deck can be smaller (at least [minItems]), so the texts say "bis zu 10".
 */
object BlitzGame : MiniGame {
    override val id = "blitz"
    override val title = "Blitzrunde"
    override val emoji = "⚡"
    override val tagline = "Bis zu 10 Aussagen in 60 Sekunden: wahr oder falsch?"
    override val howTo = "Lies jede Aussage und tippe auf „Wahr“ oder „Falsch“. " +
        "Du hast 60 Sekunden für bis zu 10 Aussagen. Raten lohnt sich nicht – es zählt, wie viele stimmen. " +
        "Am Ende siehst du jede Aussage mit Erklärung."
    override val kind = GameContentKind.TRUE_FALSE
    override val minItems = 6
    override val calm = false

    const val DECK_SIZE = 10
    const val DURATION_MS = 60_000L

    @Composable
    override fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
        val items = (content as GameContent.TrueFalse).items
        val state = remember(seed) { BlitzState(items.shuffled(Random(seed)).take(DECK_SIZE), DURATION_MS) }
        BlitzScreen(state, settings, onFinish)
    }
}

class BlitzState(val deck: List<TrueFalseItem>, val durationMs: Long) {
    data class Answer(val item: TrueFalseItem, val saidTrue: Boolean) {
        val correct: Boolean get() = item.isTrue == saidTrue
    }

    var remainingMs by mutableLongStateOf(durationMs)
        private set
    var index by mutableIntStateOf(0)
        private set
    var last by mutableStateOf<Answer?>(null)
        private set
    val answers = mutableStateListOf<Answer>()

    /** Game time of the last accepted answer; game time pauses with the game, unlike the wall clock. */
    private var lastAnswerAt = -READ_DELAY_MS

    val current: TrueFalseItem? get() = deck.getOrNull(index)
    val timeUp: Boolean get() = remainingMs <= 0
    val finished: Boolean get() = timeUp || index >= deck.size
    val correctCount: Int get() = answers.count { it.correct }

    fun tick(deltaMs: Long) {
        if (!finished) remainingMs = (remainingMs - deltaMs).coerceAtLeast(0)
    }

    /**
     * Returns the answer, or null if the game is over or the tap came within [READ_DELAY_MS] of the
     * previous answer. Such a tap is a double tap or a bouncing finger: the next statement is not even
     * visible yet, so it must not be answered by accident.
     */
    fun answer(saysTrue: Boolean): Answer? {
        val item = current ?: return null
        if (finished) return null
        val now = durationMs - remainingMs
        if (now - lastAnswerAt < READ_DELAY_MS) return null
        lastAnswerAt = now
        val answer = Answer(item, saysTrue)
        answers += answer
        last = answer
        index++
        return answer
    }

    companion object {
        /** Nobody reads a new statement this fast; Android's own double-tap window is 300 ms. */
        const val READ_DELAY_MS = 350L
    }

    fun outcome(durationMs: Long): GameOutcome {
        val skipped = deck.size - answers.size
        val headline = when {
            answers.isEmpty() -> "Keine Aussage geschafft – beim nächsten Mal klappt’s!"
            skipped > 0 -> "$correctCount von ${deck.size} richtig ($skipped nicht mehr geschafft)"
            else -> "$correctCount von ${deck.size} richtig"
        }
        return GameOutcome(
            score = correctCount,
            maxScore = deck.size,
            durationMs = durationMs,
            headline = headline,
            review = answers.map {
                ReviewEntry(
                    prompt = it.item.statement,
                    answer = if (it.item.isTrue) "Stimmt." else "Stimmt nicht.",
                    explanation = it.item.explanation.ifBlank { null },
                    correct = it.correct,
                )
            },
        )
    }
}

@Composable
internal fun BlitzScreen(state: BlitzState, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
    val haptics = rememberHaptics(settings)
    val start = rememberStartTime()
    val feedback = LocalFeedbackColors.current
    val finish by rememberUpdatedState(onFinish)

    LaunchedEffect(state) {
        runFrames { delta ->
            state.tick(delta)
            !state.finished
        }
        finish(state.outcome(elapsedSince(start)))
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val seconds = ((state.remainingMs + 999) / 1000).toInt()
        GameStatusRow(
            left = "⏱ $seconds s",
            right = "${(state.index + 1).coerceAtMost(state.deck.size)} / ${state.deck.size}",
        )
        TimerBar(state.remainingMs.toFloat() / state.durationMs, label = "Noch $seconds Sekunden")

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val item = state.current
            if (item != null) {
                AnimatedContent(
                    targetState = item,
                    transitionSpec = {
                        if (settings.reduceMotion) {
                            fadeIn() togetherWith fadeOut()
                        } else {
                            (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
                        }
                    },
                    label = "statement",
                ) { shown ->
                    Card(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Box(Modifier.fillMaxWidth().heightIn(min = 180.dp).padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                shown.statement,
                                style = MaterialTheme.typography.headlineSmall,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        // Short, non-blocking feedback for the previous statement.
        val last = state.last
        Box(
            Modifier.fillMaxWidth().height(28.dp).semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.Center,
        ) {
            if (last != null) {
                Text(
                    text = if (last.correct) "✓ Richtig" else if (last.item.isTrue) "↻ Die Aussage stimmte" else "↻ Die Aussage stimmte nicht",
                    color = if (last.correct) feedback.good else feedback.almost,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AnswerButton("Falsch", Icons.Rounded.Close, Modifier.weight(1f), enabled = !state.finished) {
                state.answer(false)?.let { if (it.correct) haptics.good() else haptics.bad() }
            }
            AnswerButton("Wahr", Icons.Rounded.Check, Modifier.weight(1f), enabled = !state.finished) {
                state.answer(true)?.let { if (it.correct) haptics.good() else haptics.bad() }
            }
        }
    }
}

@Composable
private fun AnswerButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    FilledTonalButton(onClick = onClick, modifier = modifier.height(72.dp), enabled = enabled) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}
