package io.github.michaelstetefeldt.pfotenwissen.games.relax.leashes

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.michaelstetefeldt.pfotenwissen.games.relax.Direction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A dog on its way: in the game it has arrived, on the screen it still comes from [from]. */
internal class Glide(val dog: Int, val from: Spot) {
    val progress = Animatable(0f)
}

/** A word of help: [spoken] for TalkBack, [text] for everyone who sees; null if the meadow shows it anyway. */
internal data class Note(val spoken: String, val text: String? = spoken)

/**
 * What goes on around the rules while a game is played: which dog is held, chosen or on its way, and what the last hint
 * was. Lives above the layout, so that it outlasts turning the phone.
 */
@Stable
internal class LeashesPlay(first: LeashesState, private val onMove: (LeashesState) -> Unit) {
    var state by mutableStateOf(first)
        private set

    /** The dog under the finger. In the game it still sits where it was. */
    var held: Int? by mutableStateOf(null)
        private set

    // On its own: it changes with every movement of the finger, and most of the screen only cares which dog it is.
    private var heldAt by mutableStateOf(first.spots[0])
    var chosen: Int? by mutableStateOf(null)
        private set
    var glide: Glide? by mutableStateOf(null)
        private set
    var hint: Hint? by mutableStateOf(null)
        private set
    var note: Note? by mutableStateOf(null)
        private set
    private var lastSaid = ""

    /** The meadow sets it as soon as it knows its size. */
    var gap = Gap(700, 400)

    /** Nothing glides, a dog is there at once. */
    var calm = false

    val dogs: IntRange = first.spots.indices

    /** False from the last move on: then there is nothing more to do. */
    val open: Boolean get() = !state.solved

    /** The leashes as they lie on the screen at this moment, even under a finger. */
    val lying: Tangle by derivedStateOf { Tangle(state.puzzle.leashes, dogs.map(::shown)) }

    /** Where [dog] is on the screen. */
    fun shown(dog: Int): Spot {
        if (held == dog) return heldAt
        val goal = state.spots[dog]
        val glide = glide?.takeIf { it.dog == dog } ?: return goal
        val progress = glide.progress.value
        return Spot(
            (glide.from.x + (goal.x - glide.from.x) * progress).roundToInt(),
            (glide.from.y + (goal.y - glide.from.y) * progress).roundToInt(),
        )
    }

    // Dragging

    fun lift(dog: Int) {
        if (!open) return
        heldAt = shown(dog)
        held = dog
        glide = null
        chosen = null
        note = null
        if (hint?.dog != dog) hint = null
    }

    fun lead(spot: Spot) {
        heldAt = spot
    }

    /**
     * Near the ring of a hint it is that very place: only there it helps as promised. Unless the place under the finger is
     * even better: letting go must not undo what the status has just shown.
     */
    fun drop() {
        val dog = held ?: return
        val inRing = hint?.let {
            it.dog == dog && gap.between(it.spot, heldAt) < 1 && it.crossings <= state.move(dog, heldAt, gap).crossings
        }
        if (inRing == true) follow() else go(dog, heldAt)
    }

    /** If the gesture was broken off instead, nothing has happened. */
    fun release() {
        val dog = held ?: return
        settle(dog, from = heldAt)
    }

    // Tapping

    /** Chooses a dog or lets go of the chosen one. */
    fun tap(dog: Int) {
        if (!open) return
        chosen = dog.takeIf { it != chosen }
        hint = null
        note = null
    }

    fun send(spot: Spot) {
        chosen?.let { go(it, spot) }
    }

    /**
     * The move the hint shows, to exactly that place. Nobody can sit there: every move ends the hint. But [gap] may have
     * become another one since, if the phone has been turned, and would push the dog aside.
     */
    fun follow() {
        hint?.let { go(it.dog, it.spot, Gap(1, 1)) }
    }

    fun closeNote() {
        note = null
    }

    // Without looking

    /** An eighth of the meadow. */
    fun shift(dog: Int, direction: Direction) {
        if (!open) return
        val from = state.spots[dog]
        val wish = Spot(from.x + direction.dx * SHIFT, from.y + direction.dy * SHIFT)
        val next = state.move(dog, wish, gap)
        // Whoever hears the same row and column again would think that nothing works. Then the dog rather stays, and it is
        // said why.
        if (place(next.spots[dog]) == place(from) && next.crossings >= state.crossings) {
            say(if (wish.inside) "Dort sitzt schon ein Hund." else "Hier ist die Wiese zu Ende.")
        } else {
            arrive(next, dog, from = shown(dog))
        }
    }

    suspend fun improve(dog: Int) = search(listOf(dog)) { best ->
        if (best == null) say("Für diesen Hund gibt es gerade keine bessere Stelle.") else go(dog, best.spot)
    }

    // Buttons

    fun undo() {
        val step = state.past.lastOrNull() ?: return
        if (!open || held != null) return
        arrive(state.undo(), step.dog, from = shown(step.dog))
        say("${name(step.dog)} sitzt wieder in ${place(step.from)}.", text = null)
    }

    suspend fun advise() = search(dogs) { best ->
        hint = best
        chosen = best?.dog
        if (best == null) say(STUCK.spoken, STUCK.text) else say("Tipp: ${name(best.dog)} sitzt besser in ${place(best.spot)}.", text = null)
    }

    private suspend fun search(dogs: Iterable<Int>, found: (Hint?) -> Unit) {
        if (!open || held != null) return
        val asked = state
        val chosenThen = chosen
        val gap = gap
        val best = withContext(Dispatchers.Default) { asked.helpfulMove(gap, dogs) }
        // Whoever has moved on in the meantime does not need the answer any more.
        if (state === asked && held == null && chosen == chosenThen) found(best)
    }

    /** TalkBack only reads out what has changed. With a blank at the end even the same words are new. */
    private fun say(spoken: String, text: String? = spoken) {
        lastSaid = if (spoken == lastSaid) "$spoken " else spoken
        note = Note(lastSaid, text)
    }

    private fun go(dog: Int, wish: Spot, gap: Gap = this.gap) {
        if (open) arrive(state.move(dog, wish, gap), dog, from = shown(dog))
    }

    private fun arrive(next: LeashesState, dog: Int, from: Spot) {
        val moved = next !== state
        state = next
        chosen = null
        hint = null
        note = null
        settle(dog, from)
        if (moved) onMove(next)
    }

    private fun settle(dog: Int, from: Spot) {
        held = null
        glide = if (calm || state.spots[dog] == from) null else Glide(dog, from)
    }

    fun arrived(from: Glide) {
        if (glide === from) glide = null
    }

    companion object {
        private const val SHIFT = Spot.MAX / 8

        // Tried out: when no single move helps, moving a dog with crossed leashes to quite another place most often opens
        // the way again. More crossings for a while do no harm.
        val STUCK = Note(
            text = "Gerade hilft kein einzelner Zug. Setz Hunde mit gestrichelten Leinen ganz woandershin.",
            spoken = "Gerade hilft kein einzelner Zug. Setz Hunde mit gekreuzten Leinen ganz woandershin.",
        )

        /** Dogs are counted from 1. */
        fun name(dog: Int) = "Hund ${dog + 1}"

        /** Nine rows and nine columns, so that every [shift] leads to the next one. */
        fun place(spot: Spot) = "Reihe ${number(spot.y)}, Spalte ${number(spot.x)}"

        private fun number(way: Int) = (way.toFloat() / SHIFT).roundToInt() + 1
    }
}
