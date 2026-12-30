package io.github.michaelstetefeldt.pfotenwissen.data.repo

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A game that was left before its end: [state] in the game's own format, with what its session was started with. */
data class SavedRelaxGame(val state: String, val seed: Long, val variant: String?)

data class RelaxEntry(
    val record: RelaxRecord = RelaxRecord(),
    /** Id of the variant chosen last. */
    val variant: String? = null,
    val saved: SavedRelaxGame? = null,
)

/**
 * What the app remembers about the games "Zum Abschalten": achievements, the last choice and a game to go on with. A
 * file of its own next to the settings (both are part of the Android backup), apart from the learning progress in the
 * database: these games do not count for it.
 */
class RelaxRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("relax", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(readAll())

    /** By game id; a game that was never opened is missing. */
    val entries: StateFlow<Map<String, RelaxEntry>> = state.asStateFlow()

    fun entry(gameId: String): RelaxEntry = state.value[gameId] ?: RelaxEntry()

    fun chooseVariant(gameId: String, variant: String) {
        change(gameId) { it.copy(variant = variant) }
    }

    fun save(gameId: String, game: SavedRelaxGame) {
        change(gameId) { it.copy(saved = game) }
    }

    /** Books the end of a game and drops its stored state. Returns true for a new best value (not for the first one). */
    fun record(gameId: String, outcome: RelaxOutcome): Boolean {
        val value = outcome.value ?: 0
        val before = change(gameId) {
            it.copy(
                record = RelaxRecord(
                    solved = it.record.solved + if (outcome.solved) 1 else 0,
                    best = maxOf(it.record.best, value),
                ),
                saved = null,
            )
        }
        return before.record.best in 1 until value
    }

    /** "Fortschritt zurücksetzen": achievements and games begun; the last choices go with them. */
    @Synchronized
    fun clear() {
        prefs.edit { clear() }
        state.value = emptyMap()
    }

    /** Returns what was there before. */
    @Synchronized
    private fun change(gameId: String, transform: (RelaxEntry) -> RelaxEntry): RelaxEntry {
        val before = entry(gameId)
        val next = transform(before)
        prefs.edit {
            putInt(gameId + SOLVED, next.record.solved)
            putInt(gameId + BEST, next.record.best)
            putString(gameId + VARIANT, next.variant)
            putString(gameId + SAVED, next.saved?.state)
            putString(gameId + SAVED_VARIANT, next.saved?.variant)
            if (next.saved == null) remove(gameId + SAVED_SEED) else putLong(gameId + SAVED_SEED, next.saved.seed)
        }
        state.value += gameId to next
        return before
    }

    private fun readAll(): Map<String, RelaxEntry> {
        val all = prefs.all
        // A value of another type (e.g. from a backup of another app version) counts as missing.
        fun text(key: String) = all[key] as? String
        return all.keys.map { it.substringBeforeLast('.') }.distinct().associateWith { id ->
            val saved = text(id + SAVED)
            RelaxEntry(
                record = RelaxRecord(
                    solved = (all[id + SOLVED] as? Int ?: 0).coerceAtLeast(0),
                    best = (all[id + BEST] as? Int ?: 0).coerceAtLeast(0),
                ),
                variant = text(id + VARIANT),
                saved = saved?.let { SavedRelaxGame(it, all[id + SAVED_SEED] as? Long ?: 0L, text(id + SAVED_VARIANT)) },
            )
        }
    }

    private companion object {
        const val SOLVED = ".solved"
        const val BEST = ".best"
        const val VARIANT = ".variant"
        const val SAVED = ".saved"
        const val SAVED_SEED = ".savedSeed"
        const val SAVED_VARIANT = ".savedVariant"
    }
}
