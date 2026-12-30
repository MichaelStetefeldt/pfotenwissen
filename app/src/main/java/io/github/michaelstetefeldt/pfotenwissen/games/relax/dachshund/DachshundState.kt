package io.github.michaelstetefeldt.pfotenwissen.games.relax.dachshund

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession

/**
 * One game on the screen: makes steps out of directions and passing time, and knows what to draw on the way from one field to
 * the next, what to tell TalkBack and when to store.
 */
internal class DachshundState(private val session: RelaxSession, private val byHimself: Boolean) {
    private val loaded = session.saved?.let { Garden.decode(it, session.seed) }
    private var stored = loaded ?: Garden.start(session.seed)
    private val stepMs = if (byHimself) WALK_MS else GLIDE_MS

    val endedBefore: Boolean = loaded?.end != null

    /** A game that goes on begins with a break: nobody is ready the moment the screen opens. */
    var walk by mutableStateOf(
        Walk(stored, byHimself, if (byHimself && loaded != null && !endedBefore) Walk.Pace.PAUSED else Walk.Pace.STANDING),
    )
        private set
    var pose by mutableStateOf(Pose(stored))
        private set

    /** How far the picture is behind [walk]: 1 at the start of a step, 0 once he has arrived. */
    var lag by mutableFloatStateOf(0f)
        private set

    /** What has just happened, for TalkBack. Never empty: that would be a place without a word. */
    var news by mutableStateOf(if (walk.pace == Walk.Pace.PAUSED) PAUSE else "Wähl eine Richtung.")
        private set

    /** False until the first step: up to then an older game is still stored, and there is nothing to end. */
    var begun by mutableStateOf(loaded != null)
        private set

    val moving: Boolean get() = walk.pace == Walk.Pace.WALKING || lag > 0f

    /** The player points [way]. True if he got a treat. */
    fun go(way: Direction): Boolean {
        if (walk.garden.end != null) return false
        // While he walks by himself, his next step will show whether he gets there.
        val occupied = walk.pace != Walk.Pace.WALKING && !walk.garden.isFree(way)
        return change(walk.go(way), way.takeIf { occupied })
    }

    fun resume() {
        change(walk.resume())
    }

    /** A break, also whenever the game is left: everything is stored afterwards. */
    fun pause() {
        if (walk.pace == Walk.Pace.WALKING) change(walk.pause())
    }

    /** Time goes by. True if he got a treat. */
    fun advance(deltaMs: Long): Boolean {
        lag -= deltaMs / stepMs
        if (lag > 0f) return false
        val next = walk.step()
        val ate = next != walk && change(next, next.heading.takeIf { next.garden === walk.garden })
        // He has arrived and stays.
        if (lag < 0f) lag = 0f
        return ate
    }

    private fun change(next: Walk, occupied: Direction? = null): Boolean {
        val before = walk
        val garden = next.garden
        val ate = garden.length > before.garden.length
        walk = next
        if (garden !== before.garden) {
            pose = pose.after(garden)
            // What is left over of the last step counts, so that he keeps his pace. A tap during a glide ends it: he jumps the rest.
            lag = minOf(lag + 1f, 1f)
            begun = true
        }
        news = when {
            occupied != null -> occupiedNews(occupied, last = news)
            !byHimself || garden.end != null -> garden.news(ate)
            ate -> garden.eatenNews()
            next.pace == before.pace -> news
            next.pace == Walk.Pace.PAUSED -> PAUSE
            else -> "Er läuft."
        }
        if ((ate || next.pace != Walk.Pace.WALKING) && garden != stored) {
            stored = garden
            session.save(garden.encode())
        }
        return ate
    }

    companion object {
        /** One field when he walks by himself: calm enough to look ahead. */
        const val WALK_MS = 380f

        /** One field step by step. With a held arrow the next step comes a moment later, so he hardly stops in between. */
        const val GLIDE_MS = 200f
    }
}
