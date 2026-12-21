package io.github.michaelstetefeldt.pfotenwissen.games.memory

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.PairItem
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
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.random.Random

/**
 * Memory with a learning twist: a pair is a term and its meaning, not two identical pictures.
 * The back of each card says whether it is a term or a meaning, which halves the search and keeps frustration low.
 */
object MemoryGame : MiniGame {
    override val id = "memory"
    override val title = "Memory"
    override val emoji = "🧠"
    override val tagline = "Finde zu jedem Begriff die passende Bedeutung."
    override val howTo = "Decke zwei Karten auf: einen Begriff und eine Bedeutung. Passen sie zusammen, bleiben sie offen. " +
        "Sonst drehen sie sich wieder um – merk dir, wo was lag. Je weniger Züge, desto mehr Punkte. Keine Zeitbegrenzung."
    override val kind = GameContentKind.PAIRS
    override val minItems = MemoryBoard.PAIRS
    override val calm = true

    @Composable
    override fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
        val items = (content as GameContent.Pairs).items
        val board = remember(seed) {
            val random = Random(seed)
            MemoryBoard(items.shuffled(random).take(MemoryBoard.PAIRS), random)
        }
        MemoryScreen(board, settings, onFinish)
    }
}

class MemoryBoard(val pairs: List<PairItem>, random: Random) {
    data class Card(val pairIndex: Int, val isTerm: Boolean, val text: String)

    enum class TapResult { IGNORED, OPENED, MATCH, MISMATCH }

    val cards: List<Card> = pairs
        .flatMapIndexed { i, p -> listOf(Card(i, true, p.term), Card(i, false, p.definition)) }
        .shuffled(random)

    val matched = mutableStateListOf<Int>()

    /** Face-up cards that are not matched yet (0, 1 or 2 card indices). */
    var open by mutableStateOf(emptyList<Int>())
        private set
    var moves by mutableIntStateOf(0)
        private set

    val showingMismatch: Boolean get() = open.size == 2
    val finished: Boolean get() = matched.size == pairs.size

    fun isFaceUp(cardIndex: Int): Boolean = cardIndex in open || cards[cardIndex].pairIndex in matched
    fun isMatched(cardIndex: Int): Boolean = cards[cardIndex].pairIndex in matched

    fun tap(cardIndex: Int): TapResult {
        val card = cards.getOrNull(cardIndex) ?: return TapResult.IGNORED
        if (card.pairIndex in matched) return TapResult.IGNORED
        // A shown mismatch closes as soon as the next card is tapped (no waiting needed);
        // tapping one of the two mismatched cards keeps it open as the first card of the next move.
        val before = if (open.size == 2) emptyList() else open
        if (cardIndex in before) return TapResult.IGNORED
        val now = before + cardIndex
        if (now.size < 2) {
            open = now
            return TapResult.OPENED
        }
        moves++
        val (a, b) = now.map { cards[it] }
        return if (a.pairIndex == b.pairIndex) {
            matched += a.pairIndex
            open = emptyList()
            TapResult.MATCH
        } else {
            open = now
            TapResult.MISMATCH
        }
    }

    fun closeMismatch() {
        if (open.size == 2) open = emptyList()
    }

    /** 100 points for a perfect game, 6 points less for each extra move, at least 10. */
    fun score(): Int = max(MIN_SCORE, MAX_SCORE - PENALTY * (moves - pairs.size).coerceAtLeast(0))

    fun outcome(durationMs: Long): GameOutcome = GameOutcome(
        score = score(),
        maxScore = MAX_SCORE,
        durationMs = durationMs,
        headline = if (moves == pairs.size) {
            "Perfekt: alle ${pairs.size} Paare ohne Fehlversuch!"
        } else {
            "Alle ${pairs.size} Paare in $moves Zügen gefunden"
        },
        review = pairs.map { ReviewEntry(prompt = it.term, answer = it.definition, explanation = null, correct = true) },
    )

    companion object {
        const val PAIRS = 6
        const val MAX_SCORE = 100
        const val MIN_SCORE = 10
        const val PENALTY = 6
    }
}

@Composable
internal fun MemoryScreen(board: MemoryBoard, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
    val haptics = rememberHaptics(settings)
    val start = rememberStartTime()
    val finish by rememberUpdatedState(onFinish)

    LaunchedEffect(board.open) {
        if (board.showingMismatch) {
            delay(1500)
            board.closeMismatch()
        }
    }
    LaunchedEffect(board.finished) {
        if (board.finished) {
            delay(700)
            finish(board.outcome(elapsedSince(start)))
        }
    }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GameStatusRow(left = "Züge: ${board.moves}", right = "Paare: ${board.matched.size} / ${board.pairs.size}")
        val columns = 3
        val rows = (board.cards.size + columns - 1) / columns
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in 0 until columns) {
                        val index = r * columns + c
                        Box(Modifier.weight(1f).fillMaxSize()) {
                            if (index < board.cards.size) {
                                MemoryCard(
                                    card = board.cards[index],
                                    faceUp = board.isFaceUp(index),
                                    matched = board.isMatched(index),
                                    reduceMotion = settings.reduceMotion,
                                    onClick = {
                                        when (board.tap(index)) {
                                            MemoryBoard.TapResult.MATCH -> haptics.good()
                                            MemoryBoard.TapResult.MISMATCH -> haptics.bad()
                                            else -> Unit
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        val hint = when {
            board.showingMismatch -> "Passt nicht – tippe einfach weiter."
            board.open.size == 1 -> if (board.cards[board.open.first()].isTerm) "Welche Bedeutung gehört dazu?" else "Welcher Begriff gehört dazu?"
            else -> "Tippe eine Karte an."
        }
        Text(hint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    }
}

@Composable
private fun MemoryCard(
    card: MemoryBoard.Card,
    faceUp: Boolean,
    matched: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val feedback = LocalFeedbackColors.current
    val colors = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(
        targetValue = if (faceUp) 180f else 0f,
        animationSpec = if (reduceMotion) tween(0) else tween(280),
        label = "flip",
    )
    val showFront = rotation > 90f
    val typeLabel = if (card.isTerm) "Begriff" else "Bedeutung"
    val (container, content) = when {
        matched -> feedback.goodContainer to feedback.onGoodContainer
        !showFront -> (if (card.isTerm) colors.primary else colors.tertiary) to (if (card.isTerm) colors.onPrimary else colors.onTertiary)
        card.isTerm -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Card(
        onClick = onClick,
        enabled = !matched,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 12f * density
            }
            .semantics {
                role = Role.Button
                contentDescription = if (faceUp) "$typeLabel: ${card.text}" else "Verdeckte Karte, $typeLabel"
            },
        colors = CardDefaults.cardColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container,
            disabledContentColor = content,
        ),
    ) {
        // Content is mirrored back when the card shows its front.
        Column(
            Modifier.fillMaxSize().graphicsLayer { rotationY = if (showFront) 180f else 0f }.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (showFront) {
                Text(
                    if (matched) "✓ $typeLabel" else typeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = content.copy(alpha = 0.8f),
                )
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    BasicText(
                        text = card.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = content,
                            textAlign = TextAlign.Center,
                            fontWeight = if (card.isTerm) androidx.compose.ui.text.font.FontWeight.SemiBold else null,
                        ),
                        autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = if (card.isTerm) 17.sp else 15.sp),
                    )
                }
            } else {
                Text("🐾", style = MaterialTheme.typography.headlineMedium, color = Color.Unspecified)
                Text(typeLabel, style = MaterialTheme.typography.labelMedium, color = content)
            }
        }
    }
}
