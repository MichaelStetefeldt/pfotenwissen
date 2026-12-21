package io.github.michaelstetefeldt.pfotenwissen.games.snooker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import io.github.michaelstetefeldt.pfotenwissen.core.content.GameContentKind
import io.github.michaelstetefeldt.pfotenwissen.core.content.TrueFalseItem
import io.github.michaelstetefeldt.pfotenwissen.games.GameContent
import io.github.michaelstetefeldt.pfotenwissen.games.GameHaptics
import io.github.michaelstetefeldt.pfotenwissen.games.GameOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.GameStatusRow
import io.github.michaelstetefeldt.pfotenwissen.games.MiniGame
import io.github.michaelstetefeldt.pfotenwissen.games.ReviewEntry
import io.github.michaelstetefeldt.pfotenwissen.games.elapsedSince
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import io.github.michaelstetefeldt.pfotenwissen.games.rememberStartTime
import io.github.michaelstetefeldt.pfotenwissen.games.runFrames
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import kotlin.random.Random

/**
 * "Snooker-Quiz": a statement is shown, two balls lie on a small snooker table – yellow "stimmt" and
 * blue "stimmt nicht". The player pots the ball that matches. Five statements, three shots each, no time limit.
 *
 * Only the sport's look and feel is used (green cloth, six pockets, baulk line and "D"); rules, graphics and
 * the learning twist are our own.
 */
object SnookerGame : MiniGame {
    override val id = "snooker"
    override val title = "Snooker-Quiz"
    override val emoji = "🎱"
    override val tagline = "Stimmt die Aussage? Loch die passende Kugel ein."
    override val howTo = "Oben steht eine Aussage. Stimmt sie, lochst du die gelbe Kugel „stimmt“ ein, sonst die blaue " +
        "„stimmt nicht“. Zum Zielen ziehst du den Finger zurück wie bei einer Steinschleuder – je weiter, desto fester. " +
        "Loslassen stößt. Die gestrichelte Linie zeigt, wohin die weiße Kugel rollt. " +
        "Pro Aussage hast du drei Stöße, insgesamt sind es fünf Aussagen."
    override val kind = GameContentKind.TRUE_FALSE
    override val minItems = DECK_SIZE
    override val calm = true

    const val DECK_SIZE = 5

    @Composable
    override fun Play(content: GameContent, seed: Long, settings: GameSettings, onFinish: (GameOutcome) -> Unit) {
        val items = (content as GameContent.TrueFalse).items
        val state = remember(seed) {
            SnookerState(items.shuffled(Random(seed)).take(DECK_SIZE)) { index ->
                SnookerTable.randomLayout(Random(seed * 31 + index))
            }
        }
        SnookerScreen(state, settings, onFinish)
    }
}

/** Rules of the snooker quiz, without UI, so they can be unit-tested. */
class SnookerState(
    val deck: List<TrueFalseItem>,
    private val layout: (index: Int) -> List<Ball>,
) {
    enum class Phase { AIMING, ROLLING, FEEDBACK, FINISHED }

    /** [saidTrue] = which ball was potted; null = no answer ball potted within the three shots. */
    data class Result(val item: TrueFalseItem, val saidTrue: Boolean?) {
        val correct: Boolean get() = saidTrue == item.isTrue
    }

    private var table = SnookerTable(if (deck.isEmpty()) emptyList() else layout(0))
    private var cueStart = cueSpotOf(table)
    private var answerThisShot: Boolean? = null
    private var cuePottedThisShot = false

    var index by mutableIntStateOf(0)
        private set
    var phase by mutableStateOf(if (deck.isEmpty()) Phase.FINISHED else Phase.AIMING)
        private set
    var shotsLeft by mutableIntStateOf(SHOTS_PER_STATEMENT)
        private set
    var balls by mutableStateOf(table.balls)
        private set

    /** Short note for the player, e.g. after potting the white ball. */
    var notice by mutableStateOf<String?>(null)
        private set
    var lastResult by mutableStateOf<Result?>(null)
        private set
    val results = mutableStateListOf<Result>()

    val current: TrueFalseItem? get() = deck.getOrNull(index)
    val correctCount: Int get() = results.count { it.correct }
    val isLastStatement: Boolean get() = index >= deck.size - 1

    fun aimGuide(direction: Vec): AimGuide? = if (phase == Phase.AIMING) table.aimGuide(direction) else null

    /** Starts a shot; [power] 0..1. Returns false when no shot is possible now or the push is too weak. */
    fun shoot(direction: Vec, power: Float): Boolean {
        if (phase != Phase.AIMING || power < MIN_POWER || direction.length < 1e-6f) return false
        notice = null
        answerThisShot = null
        cuePottedThisShot = false
        table.shoot(direction, power)
        balls = table.balls
        phase = Phase.ROLLING
        return true
    }

    /** Moves the rolling balls on by [deltaMs]. Returns the answer if an answer ball dropped just now. */
    fun tick(deltaMs: Long): Result? {
        if (phase != Phase.ROLLING) return null
        val answered = handle(table.advance(deltaMs / 1000f))
        balls = table.balls
        if (!table.moving) settle()
        return answered
    }

    /** "Reduce motion": the whole shot is played at once, nothing rolls across the screen. */
    fun finishShotInstantly(): Result? {
        if (phase != Phase.ROLLING) return null
        val answered = handle(table.runToRest())
        balls = table.balls
        settle()
        return answered
    }

    /** For screen-reader users: answer without a shot (offered as an accessibility action). */
    fun answerDirectly(saysTrue: Boolean): Result? {
        val item = current ?: return null
        if (phase != Phase.AIMING) return null
        return Result(item, saysTrue).also(::record)
    }

    /** From the feedback to the next statement, or to the end. */
    fun next() {
        if (phase != Phase.FEEDBACK) return
        if (index + 1 >= deck.size) {
            phase = Phase.FINISHED
            return
        }
        index++
        table = SnookerTable(layout(index))
        cueStart = cueSpotOf(table)
        balls = table.balls
        shotsLeft = SHOTS_PER_STATEMENT
        notice = null
        lastResult = null
        phase = Phase.AIMING
    }

    fun outcome(durationMs: Long): GameOutcome = GameOutcome(
        score = correctCount,
        maxScore = deck.size,
        durationMs = durationMs,
        headline = "$correctCount von ${deck.size} Aussagen richtig eingelocht",
        review = results.map {
            ReviewEntry(
                prompt = it.item.statement,
                answer = (if (it.item.isTrue) "Stimmt." else "Stimmt nicht.") + if (it.saidTrue == null) " (nicht eingelocht)" else "",
                explanation = it.item.explanation.ifBlank { null },
                correct = it.correct,
            )
        },
    )

    private fun handle(events: List<TableEvent>): Result? {
        var answered: Result? = null
        for (event in events) {
            if (event !is TableEvent.Potted) continue
            when (event.kind) {
                BallKind.CUE -> cuePottedThisShot = true
                BallKind.SAYS_TRUE, BallKind.SAYS_FALSE -> if (answerThisShot == null) {
                    // The first answer ball that drops counts.
                    answerThisShot = event.kind == BallKind.SAYS_TRUE
                    answered = current?.let { Result(it, answerThisShot) }
                }
            }
        }
        return answered
    }

    private fun settle() {
        val item = current ?: return
        val answer = answerThisShot
        if (answer != null) {
            record(Result(item, answer))
            return
        }
        shotsLeft--
        if (cuePottedThisShot) {
            table.respotCue(cueStart)
            balls = table.balls
            notice = "Die Weiße ist gefallen – sie liegt wieder am Start."
        }
        if (shotsLeft <= 0) record(Result(item, null)) else phase = Phase.AIMING
    }

    private fun record(result: Result) {
        results += result
        lastResult = result
        phase = Phase.FEEDBACK
    }

    companion object {
        const val SHOTS_PER_STATEMENT = 3

        /** Shorter pulls are treated as "changed my mind", not as a shot. */
        const val MIN_POWER = 0.06f

        private fun cueSpotOf(table: SnookerTable): Vec =
            table.balls.firstOrNull { it.kind == BallKind.CUE }?.pos ?: Vec(0.5f, SnookerTable.HEIGHT * 0.84f)
    }
}

// -------------------------------------------------------------------------------------------------
// UI
// -------------------------------------------------------------------------------------------------

private const val RAIL = 0.07f
private const val TOTAL_W = SnookerTable.WIDTH + 2 * RAIL
private const val TOTAL_H = SnookerTable.HEIGHT + 2 * RAIL

/** Pulling the finger back this far (in table units) gives a full-power shot. */
private const val MAX_PULL = 0.55f

private val ClothColor = Color(0xFF1E7A4C)
private val RailColor = Color(0xFF5B3A29)
private val PocketColor = Color(0xFF141414)
private val CueBallColor = Color(0xFFF6F3EA)
private val TrueBallColor = Color(0xFFF2C230)
private val FalseBallColor = Color(0xFF2F6FD6)
private val CueStickColor = Color(0xFFD9A866)

/** [previewPull] only pre-sets an aim for screenshots. */
@Composable
internal fun SnookerScreen(
    state: SnookerState,
    settings: GameSettings,
    onFinish: (GameOutcome) -> Unit,
    previewPull: Vec = Vec.Zero,
) {
    val haptics = rememberHaptics(settings)
    val start = rememberStartTime()
    val finish by rememberUpdatedState(onFinish)

    LaunchedEffect(state, state.phase) {
        when (state.phase) {
            SnookerState.Phase.ROLLING -> runFrames { delta ->
                state.tick(delta)?.let { if (it.correct) haptics.good() else haptics.bad() }
                state.phase == SnookerState.Phase.ROLLING
            }
            SnookerState.Phase.FINISHED -> finish(state.outcome(elapsedSince(start)))
            else -> Unit
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GameStatusRow(
            left = "Aussage ${(state.index + 1).coerceAtMost(state.deck.size)} von ${state.deck.size}",
            right = if (state.shotsLeft == 1) "Noch 1 Stoß" else "Noch ${state.shotsLeft} Stöße",
        )
        Card(
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Text(
                state.current?.statement.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            SnookerTableView(state, settings, haptics, previewPull, Modifier.fillMaxSize())
            val last = state.lastResult
            if (state.phase == SnookerState.Phase.FEEDBACK && last != null) {
                SnookerFeedback(last, state.isLastStatement, onNext = state::next, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun SnookerTableView(
    state: SnookerState,
    settings: GameSettings,
    haptics: GameHaptics,
    previewPull: Vec,
    modifier: Modifier,
) {
    var pull by remember { mutableStateOf(previewPull) }
    val aiming = state.phase == SnookerState.Phase.AIMING
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = Color(0xFF1C1B1A), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    val symbolStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold)
    val power = (pull.length / MAX_PULL).coerceAtMost(1f)

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val ratio = TOTAL_W / TOTAL_H
            val width = min(maxWidth, maxHeight * ratio)
            Canvas(
                Modifier
                    .size(width, width / ratio)
                    .clipToBounds()
                    .semantics {
                        contentDescription = "Snookertisch mit der weißen Kugel, der gelben Kugel „stimmt“ " +
                            "und der blauen Kugel „stimmt nicht“. Ziehen zum Zielen, loslassen zum Stoßen."
                        customActions = listOf(
                            CustomAccessibilityAction("Antwort „stimmt“ geben") { state.answerDirectly(true) != null },
                            CustomAccessibilityAction("Antwort „stimmt nicht“ geben") { state.answerDirectly(false) != null },
                        )
                    }
                    .pointerInput(state, aiming) {
                        if (!aiming) return@pointerInput
                        val scale = size.width / TOTAL_W
                        detectDragGestures(
                            onDragStart = { pull = Vec.Zero },
                            onDragCancel = { pull = Vec.Zero },
                            onDragEnd = {
                                val shot = pull
                                pull = Vec.Zero
                                val strength = (shot.length / MAX_PULL).coerceAtMost(1f)
                                if (state.shoot(shot * -1f, strength) && settings.reduceMotion) {
                                    state.finishShotInstantly()?.let { if (it.correct) haptics.good() else haptics.bad() }
                                }
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                pull += Vec(amount.x / scale, amount.y / scale)
                            },
                        )
                    },
            ) {
                val scale = size.width / TOTAL_W
                drawTable(scale)
                if (aiming && power > 0f) drawAim(state, pull * -1f, power, scale)
                drawBalls(state.balls, scale, measurer, labelStyle, symbolStyle)
            }
        }
        Text(
            text = when {
                state.notice != null -> state.notice!!
                aiming && power > 0f -> "Stoßkraft ${(power * 100).toInt()} % – loslassen zum Stoßen"
                aiming -> "Finger zurückziehen zum Zielen, loslassen zum Stoßen"
                else -> " "
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().height(22.dp),
        )
    }
}

private fun toPx(p: Vec, scale: Float) = Offset((RAIL + p.x) * scale, (RAIL + p.y) * scale)

private fun DrawScope.drawTable(scale: Float) {
    drawRoundRect(RailColor, size = size, cornerRadius = CornerRadius(RAIL * scale * 0.9f))
    drawRect(ClothColor, topLeft = Offset(RAIL * scale, RAIL * scale), size = Size(SnookerTable.WIDTH * scale, SnookerTable.HEIGHT * scale))
    // Baulk line and "D", just for the snooker look.
    val baulkY = SnookerTable.HEIGHT * 0.78f
    val line = Color.White.copy(alpha = 0.35f)
    val stroke = 1.5.dp.toPx()
    drawLine(line, toPx(Vec(0f, baulkY), scale), toPx(Vec(SnookerTable.WIDTH, baulkY), scale), strokeWidth = stroke)
    val dRadius = 0.16f
    drawArc(
        color = line,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = toPx(Vec(0.5f - dRadius, baulkY - dRadius), scale),
        size = Size(2 * dRadius * scale, 2 * dRadius * scale),
        style = Stroke(stroke),
    )
    SnookerTable.POCKETS.forEachIndexed { i, pocket ->
        drawCircle(PocketColor, radius = SnookerTable.pocketRadius(i) * 0.8f * scale, center = toPx(pocket, scale))
    }
}

private fun DrawScope.drawAim(state: SnookerState, direction: Vec, power: Float, scale: Float) {
    val cue = state.balls.firstOrNull { it.kind == BallKind.CUE && !it.potted } ?: return
    val u = direction.normalized()
    val guide = state.aimGuide(u) ?: return
    val dashes = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
    drawLine(Color.White.copy(alpha = 0.8f), toPx(cue.pos, scale), toPx(guide.contact, scale), strokeWidth = 2.dp.toPx(), pathEffect = dashes)
    val r = SnookerTable.BALL_RADIUS * scale
    drawCircle(Color.White.copy(alpha = 0.7f), radius = r, center = toPx(guide.contact, scale), style = Stroke(1.5.dp.toPx()))
    val target = guide.target
    val dir = guide.targetDirection
    if (target != null && dir != null) {
        drawLine(
            Color.White.copy(alpha = 0.55f),
            toPx(target.pos, scale),
            toPx(target.pos + dir * 0.25f, scale),
            strokeWidth = 2.dp.toPx(),
            pathEffect = dashes,
        )
    }
    // The cue stick behind the white ball, pulled back further the harder the shot.
    val tip = cue.pos - u * (SnookerTable.BALL_RADIUS + 0.015f + power * 0.22f)
    val end = tip - u * 1.2f
    drawLine(CueStickColor, toPx(tip, scale), toPx(end, scale), strokeWidth = 0.018f * scale, cap = StrokeCap.Round)
    drawLine(Color(0xFF3E5C8A), toPx(tip, scale), toPx(tip - u * 0.025f, scale), strokeWidth = 0.018f * scale, cap = StrokeCap.Round)
}

private fun DrawScope.drawBalls(balls: List<Ball>, scale: Float, measurer: TextMeasurer, labelStyle: TextStyle, symbolStyle: TextStyle) {
    val r = SnookerTable.BALL_RADIUS * scale
    for (ball in balls) {
        if (ball.potted) continue
        val c = toPx(ball.pos, scale)
        val color = when (ball.kind) {
            BallKind.CUE -> CueBallColor
            BallKind.SAYS_TRUE -> TrueBallColor
            BallKind.SAYS_FALSE -> FalseBallColor
        }
        drawCircle(Color.Black.copy(alpha = 0.28f), radius = r, center = c + Offset(r * 0.15f, r * 0.22f))
        drawCircle(color, radius = r, center = c)
        drawCircle(Color.White.copy(alpha = 0.4f), radius = r * 0.32f, center = c - Offset(r * 0.35f, r * 0.38f))
        if (ball.kind == BallKind.CUE) continue

        val symbol = if (ball.kind == BallKind.SAYS_TRUE) "✓" else "✗"
        val symbolColor = if (ball.kind == BallKind.SAYS_TRUE) Color(0xFF3A2A00) else Color.White
        val symbolLayout = measurer.measure(symbol, symbolStyle.copy(color = symbolColor))
        drawText(symbolLayout, topLeft = c - Offset(symbolLayout.size.width / 2f, symbolLayout.size.height / 2f))

        val label = if (ball.kind == BallKind.SAYS_TRUE) "stimmt" else "stimmt nicht"
        val layout = measurer.measure(label, labelStyle)
        val padX = 6.dp.toPx()
        val padY = 2.dp.toPx()
        val w = layout.size.width.toFloat()
        val h = layout.size.height.toFloat()
        val above = c.y - r - 4.dp.toPx() - h - padY > RAIL * scale
        val top = if (above) c.y - r - 4.dp.toPx() - h else c.y + r + 4.dp.toPx()
        val left = (c.x - w / 2).coerceIn(padX, size.width - w - padX)
        drawRoundRect(
            Color.White.copy(alpha = 0.92f),
            topLeft = Offset(left - padX, top - padY),
            size = Size(w + 2 * padX, h + 2 * padY),
            cornerRadius = CornerRadius(h),
        )
        drawText(layout, topLeft = Offset(left, top))
    }
}

@Composable
private fun SnookerFeedback(result: SnookerState.Result, isLast: Boolean, onNext: () -> Unit, modifier: Modifier) {
    val feedback = LocalFeedbackColors.current
    val truth = if (result.item.isTrue) "stimmt." else "stimmt nicht."
    val headline = when {
        result.correct -> "✓ Richtig – die Aussage $truth"
        result.saidTrue == null -> "Nicht eingelocht – die Aussage $truth"
        else -> "↻ Knapp daneben – die Aussage $truth"
    }
    Card(
        modifier = modifier.fillMaxWidth().padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(
            containerColor = if (result.correct) feedback.goodContainer else feedback.almostContainer,
            contentColor = if (result.correct) feedback.onGoodContainer else feedback.onAlmostContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(headline, style = MaterialTheme.typography.titleMedium)
            result.item.explanation.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (isLast) "Zum Ergebnis" else "Weiter")
            }
        }
    }
}
