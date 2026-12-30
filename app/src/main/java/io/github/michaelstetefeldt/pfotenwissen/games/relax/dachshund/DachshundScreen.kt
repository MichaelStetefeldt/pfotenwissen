package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.michaelstetefeldt.pfotenwissen.games.GameSettings
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxLayout
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import io.github.michaelstetefeldt.pfotenwissen.games.relax.onSwipe
import io.github.michaelstetefeldt.pfotenwissen.games.rememberHaptics
import io.github.michaelstetefeldt.pfotenwissen.games.runFrames
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** How long the last picture stays before the result. */
private const val END_MS = 900L

@Composable
internal fun DachshundScreen(session: RelaxSession, byHimself: Boolean, settings: GameSettings) {
    val haptics = rememberHaptics(settings)
    val state = remember(session) { DachshundState(session, byHimself) }
    val garden = state.walk.garden
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // A finger may still hold an arrow when the app goes away: the arrow fires on for a moment, but the break begins at once.
    val go: (Direction) -> Unit = { if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && state.go(it)) haptics.good() }
    val finish = { session.finish(state.walk.garden.outcome()) }

    LaunchedEffect(state, haptics) {
        while (state.moving || state.walk.garden.end == null) {
            // Frames only while something moves.
            snapshotFlow { state.moving }.first { it }
            runFrames { delta ->
                if (state.advance(delta)) haptics.good()
                state.moving
            }
        }
        if (!state.endedBefore) delay(END_MS)
        finish()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { state.pause() }
    DisposableEffect(state) { onDispose { state.pause() } }

    RelaxLayout(
        status = {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                // Tight lines: below each other (narrow screen, large font) both have to fit into a fifth of the height.
                val style = MaterialTheme.typography.titleMedium.copy(lineHeight = 1.2.em)
                Text("Länge: ${garden.length} Felder", style = style)
                Text("Leckerlis: ${garden.treats}", style = style)
            }
        },
        controls = { Controls(state, byHimself, go, onDone = finish) },
    ) {
        Box(Modifier.fillMaxSize().onSwipe(repeating = true, onSwipe = go), contentAlignment = Alignment.Center) {
            GardenView(state, settings.reduceMotion, go)
            // Who sees the garden sees all this. In the corner, because there it takes no room and never scrolls out of sight,
            // where TalkBack would no longer notice it.
            Box(
                Modifier.align(Alignment.TopStart).size(16.dp).semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = state.news
                },
            )
        }
    }
}

internal fun Garden.outcome() = RelaxOutcome(
    headline = "Dein Dackel ist $length Felder lang!",
    solved = end == Garden.End.FULL,
    detail = when (end) {
        Garden.End.CURLED_UP -> "Er hat sich eingerollt und macht ein Nickerchen."
        Garden.End.FULL -> "Der ganze Garten ist voll Dackel."
        null -> "Zeit für ein Nickerchen."
    },
    value = length,
)

@Composable
private fun GardenView(state: DachshundState, reduceMotion: Boolean, onGo: (Direction) -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val painter = remember(dark) { GardenPainter(if (dark) GardenColors.dark else GardenColors.light) }
    val walk = state.walk
    Spacer(
        Modifier
            .widthIn(max = 600.dp)
            .aspectRatio(1f)
            // A fifth of a field: more would cut into him where he crosses the edge in a corner.
            .clip(RoundedCornerShape(percent = 20 / Garden.SIZE))
            .semantics {
                contentDescription = walk.description()
                customActions = Direction.entries.map { way ->
                    CustomAccessibilityAction(way.label) {
                        onGo(way)
                        true
                    }
                }
            }
            .drawWithCache {
                val pose = state.pose
                val track = Track(pose, size.width / Garden.SIZE)
                onDrawBehind {
                    val lag = if (reduceMotion) 0f else state.lag
                    with(painter) {
                        drawLawn()
                        // The next treat turns up when his nose has reached the last one.
                        val treat = if (pose.grew && lag > 0.4f) pose.garden.head else pose.garden.treat
                        treat?.let { drawTreat(it) }
                        drawDachshund(track, pose, lag)
                    }
                }
            },
    )
}
