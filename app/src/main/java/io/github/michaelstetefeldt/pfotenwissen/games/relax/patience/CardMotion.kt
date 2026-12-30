package io.github.michaelstetefeldt.pfotenwissen.games.relax.patience

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp
import io.github.michaelstetefeldt.pfotenwissen.games.runFrames

/**
 * Where the cards show right now. A card whose place changes glides there and turns over on the way, each one for
 * itself: a quick player, or putting away the rest, does not have to wait for the card before. [still] leaves all that
 * out: every card shows where it belongs. Besides, it knows the cards a finger has lifted.
 */
@Stable
internal class CardMotion(private val table: TableLayout, places: List<Place>, private val still: Boolean) {

    /** [level] is above 0 on the way from one pile to another: above all others, and the card that set off last on top. */
    private class Flight(val from: Offset, val fromTurn: Float, val level: Int, val start: Long)

    /** A card to draw. [turn] goes from 0 (face down) to 1 (face up). */
    class Shown(
        val card: Card,
        val at: Offset,
        val turn: Float,
        /** So much further to the right or further down lies the next card, which covers all but that; null if all of the card shows. */
        val free: Offset?,
    )

    /** Where the cards belong. */
    var places: List<Place> by mutableStateOf(places)
        private set

    private val flights = HashMap<Card, Flight>()
    private var levels = 0

    /** Goes on while cards are moving. */
    private var clock by mutableLongStateOf(0L)

    val moving: Boolean get() = flights.isNotEmpty()

    /**
     * Grows whenever cards set off while all others lay still: then [run] has to start again. Not just whether cards are
     * [moving], as the next ones may set off in the very moment in which the last ones arrive, and nobody would notice.
     */
    var starts: Int by mutableIntStateOf(0)
        private set

    /** The cards on a finger, the lowest first. */
    var lifted: List<Card> by mutableStateOf(emptyList())
        private set

    /** Where they were when the finger lifted them. From then on they follow only the finger, whatever changes below. */
    private var liftedFrom = emptyMap<Card, Offset>()
    private var liftedBy by mutableStateOf(Offset.Zero)

    fun show(next: List<Place>) {
        if (next === places) return
        if (!still) {
            levels++
            val before = places.associateBy { it.card }
            for (place in next) {
                val old = before.getValue(place.card)
                if (old.topLeft == place.topLeft && old.faceUp == place.faceUp) continue
                setOff(old, if (old.pile != place.pile) levels else level(place))
            }
        }
        places = next
    }

    private fun setOff(place: Place, level: Int) {
        if (!moving) starts++
        flights[place.card] = Flight(position(place), turn(place), level, clock)
    }

    /** Lets the cards glide until all have arrived. */
    suspend fun run() {
        while (moving) {
            runFrames { delta ->
                clock += delta
                flights.values.removeAll { clock - it.start >= GLIDE_MS }
                moving
            }
        }
    }

    fun lift(cards: List<Card>) {
        liftedFrom = places.filter { it.card in cards }.associate { it.card to position(it) }
        liftedBy = Offset.Zero
        lifted = cards
    }

    fun drag(by: Offset) {
        liftedBy = by
    }

    /** Where [card] is right now. */
    fun position(card: Card): Offset = position(places.first { it.card == card })

    /** The lifted cards glide from there to where they belong, which may be another place from the next [show] on. */
    fun letGo() {
        if (!still) {
            levels++
            places.filter { it.card in lifted }.forEach { setOff(it, levels) }
        }
        lifted = emptyList()
    }

    private fun Flight.progress(): Float = FastOutSlowInEasing.transform(((clock - start).toFloat() / GLIDE_MS).coerceIn(0f, 1f))

    private fun position(place: Place): Offset {
        if (place.card in lifted) return liftedFrom.getValue(place.card) + liftedBy
        val flight = flights[place.card] ?: return place.topLeft
        return lerp(flight.from, place.topLeft, flight.progress())
    }

    private fun turn(place: Place): Float {
        val target = if (place.faceUp) 1f else 0f
        val flight = flights[place.card] ?: return target
        return lerp(flight.fromTurn, target, flight.progress())
    }

    private fun level(place: Place): Int = if (place.card in lifted) Int.MAX_VALUE else flights[place.card]?.level ?: 0

    /** When a stack turns over, the card that was on top stays there until it is half round. */
    private fun upsideDown(place: Place): Boolean = level(place) > 0 && (turn(place) >= 0.5f) != place.faceUp

    private fun shown(index: Int): Shown {
        val place = places[index]
        val at = position(place)
        val next = places.getOrNull(index + 1)?.takeIf { it.pile == place.pile && !upsideDown(place) }
        return Shown(place.card, at, turn(place), free = next?.let { position(it) - at }?.takeIf(table::covers))
    }

    /** The cards that lie on the table, the lowest first. Those that nobody can see are missing. */
    fun lying(): List<Shown> = places.indices.filter { level(places[it]) == 0 }.map(::shown).filter { it.free != Offset.Zero }

    /** The cards above them, the lowest first: on the way to another pile, or lifted by a finger. */
    fun above(): List<Shown> = places.indices.filter { level(places[it]) > 0 }
        .sortedWith(compareBy({ level(places[it]) }, { if (upsideDown(places[it])) -it else it }))
        .map(::shown)

    companion object {
        const val GLIDE_MS = 200L
    }
}
