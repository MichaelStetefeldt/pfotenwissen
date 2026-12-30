package io.github.michaelstetefeldt.pfotenwissen.games.relax.piles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.michaelstetefeldt.pfotenwissen.games.plural
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxSession
import kotlin.math.hypot

/** What a tap on a closed field does; holding it does the [other]. [holdHint] and [bagHint] tell what that is good for. */
internal enum class TapMode(val label: String, val holdHint: String, val bagHint: String) {
    LOOK("Nachsehen", "Gedrückt halten: Beutel hinlegen", "Hier liegt ein Beutel. Halten nimmt ihn weg."),
    BAG("Beutel", "Gedrückt halten: nachsehen", "Hier liegt ein Beutel. Antippen nimmt ihn weg.");

    val other: TapMode get() = if (this == LOOK) BAG else LOOK
}

internal object PilesTexts {
    /** Two lines, whatever the font size: a large one would break somewhere inside the second sentence. */
    const val FIRST_LOOK = "Tipp ein Feld an.\nDas erste ist immer sauber."
    const val STEPPED_IN = "Ups, reingetreten. Schuhe abwischen, weiter geht’s."
    const val DONE = "Alles abgesucht!"
    const val LOOK_AROUND = "Rundherum nachsehen"

    fun opened(fields: Int): String = "${plural(fields, "Feld", "Felder")} geöffnet."

    fun left(meadow: Meadow): String = if (meadow.left < 0) "${-meadow.left} Beutel zu viel" else "Noch ${meadow.left} Häufchen"

    /** What to do next, also for somebody who has not read how the game goes. */
    fun hint(meadow: Meadow, mode: TapMode): String {
        val covers = List(meadow.size.fields, meadow::cover)
        return when {
            meadow.done -> DONE
            mode == TapMode.LOOK && Cover.OPEN !in covers -> FIRST_LOOK
            // Now there are as many closed fields without a bag as clean ones that are not open yet, even if a bag lies in the
            // wrong place. So the number is always right and gives nothing away.
            meadow.left == 0 -> covers.count { it == Cover.CLOSED }.let { closed ->
                "Öffne noch ${plural(closed, "sauberes Feld", "saubere Felder")}, dann ist alles abgesucht."
            }
            else -> mode.holdHint
        }
    }

    fun place(index: Int): String = "Reihe ${index / MEADOW_COLUMNS + 1}, Spalte ${index % MEADOW_COLUMNS + 1}"

    /** What [action] does to a closed field. For TalkBack and switches: the switch above the meadow only says "Beutel". */
    fun action(action: TapMode, cover: Cover): String = when {
        action == TapMode.LOOK -> action.label
        cover == Cover.BAG -> "Beutel wegnehmen"
        else -> "Beutel hinlegen"
    }

    /** [number] counts for an open field. */
    fun state(cover: Cover, number: Int): String = when (cover) {
        Cover.CLOSED -> "zu"
        Cover.BAG -> "Beutel"
        Cover.OPEN -> if (number == 0) "offen, nichts rundherum" else "offen, $number Häufchen rundherum"
        Cover.STEPPED_IN -> "Häufchen, hineingetreten"
    }
}

/** One game: the meadow, what a tap does and what there is to say about the last move. */
@Stable
internal class PilesState(private val session: RelaxSession) {
    var meadow: Meadow by mutableStateOf(start(session))
        private set

    /** Not stored: every start begins with looking. */
    var mode by mutableStateOf(TapMode.LOOK)
        private set

    /** Only for what the fields do not show by themselves. */
    var message by mutableStateOf<String?>(null)
        private set

    /** For each field that was opened, how its grass fades away. Kept afterwards, so that no later move touches the field. */
    var openings by mutableStateOf(emptyMap<Int, Opening>())
        private set

    fun choose(mode: TapMode) {
        if (meadow.done) return
        this.mode = mode
        message = null
    }

    /**
     * A move on a field. An open one has only its number to act on, whatever the [action]. After the end nothing happens.
     * If fields open and their grass is to [fade], the [Opening] is returned: it has to be played, or they stay covered.
     */
    fun act(index: Int, action: TapMode, fade: Boolean): Opening? {
        val before = meadow
        if (before.done) return null
        val cover = before.cover(index)
        val after = when {
            cover == Cover.OPEN -> before.lookAround(index)
            action == TapMode.LOOK -> before.look(index, session.seed)
            else -> before.toggleBag(index)
        }
        val opened = (0 until after.size.fields).filter { before.cover(it) == Cover.CLOSED && after.cover(it) in SeenThrough }
        say(
            when {
                after.done -> PilesTexts.DONE
                after.steps > before.steps -> PilesTexts.STEPPED_IN
                cover == Cover.OPEN && opened.isNotEmpty() -> PilesTexts.opened(opened.size)
                cover == Cover.BAG && after === before -> mode.bagHint
                // Said once, because "Noch 0 Häufchen" alone sounds like the end.
                after.left == 0 && before.left != 0 -> PilesTexts.hint(after, mode)
                else -> null
            },
        )
        if (after === before) return null
        meadow = after
        session.save(after.encode())
        if (opened.isEmpty() || !fade) return null
        return Opening(index, opened).also { opening -> openings += opened.associateWith { opening } }
    }

    /** TalkBack reads a text again only if it changes. So the same one twice in a row gets a space nobody sees or hears. */
    private fun say(text: String?) {
        message = if (text != null && text == message) text + "\u00A0" else text
    }

    /** Only for a meadow that is [done][Meadow.done]. */
    fun outcome(): RelaxOutcome = when (val steps = meadow.steps) {
        0 -> RelaxOutcome("Geschafft – und die Schuhe sind sauber!", solved = true)
        else -> RelaxOutcome("Geschafft!", solved = true, detail = "$steps-mal reingetreten")
    }

    private companion object {
        val SeenThrough = setOf(Cover.OPEN, Cover.STEPPED_IN)

        fun start(session: RelaxSession): Meadow {
            val size = MeadowSize.entries.firstOrNull { it.id == session.variant?.id } ?: MeadowSize.entries.first()
            return session.saved?.let { Meadow.decode(it, size) } ?: Meadow.untouched(size)
        }
    }
}

/** The [fields] a move opened: their grass fades away, first where the move was made ([origin]) and then further out. */
@Stable
internal class Opening(private val origin: Int, fields: List<Int>) {
    private val time = Animatable(0f)
    private val end = fields.maxOf(::start) + FADE_MS

    suspend fun play() {
        time.animateTo(end, tween(end.toInt(), easing = LinearEasing))
    }

    /** How much of the grass on a field is still there. Changes with every frame: only to be read while drawing. */
    fun grass(index: Int): Float = 1f - ((time.value - start(index)) / FADE_MS).coerceIn(0f, 1f)

    private fun start(index: Int): Float {
        val columns = index % MEADOW_COLUMNS - origin % MEADOW_COLUMNS
        val rows = index / MEADOW_COLUMNS - origin / MEADOW_COLUMNS
        return hypot(columns.toFloat(), rows.toFloat()) * DELAY_PER_FIELD_MS
    }

    private companion object {
        const val FADE_MS = 140f
        const val DELAY_PER_FIELD_MS = 25f
    }
}
