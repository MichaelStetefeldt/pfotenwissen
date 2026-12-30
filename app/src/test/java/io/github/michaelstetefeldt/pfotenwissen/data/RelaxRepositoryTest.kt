package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.data.repo.RelaxEntry
import io.github.michaelstetefeldt.pfotenwissen.data.repo.RelaxRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SavedRelaxGame
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxOutcome
import io.github.michaelstetefeldt.pfotenwissen.games.relax.RelaxRecord
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is kept of the games "Zum Abschalten": across a restart, one game apart from the other, and robust to foreign values. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RelaxRepositoryTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs: SharedPreferences get() = context.getSharedPreferences("relax", Context.MODE_PRIVATE)
    private val repo by lazy { RelaxRepository(context) }

    /** What the next start of the app reads. */
    private fun reloaded() = RelaxRepository(context)

    private val left = SavedRelaxGame(state = "1|abc", seed = 42, variant = "10")

    private fun outcome(solved: Boolean, value: Int? = null) = RelaxOutcome("Fertig", solved = solved, value = value)

    @Before
    fun setUp() {
        prefs.edit().clear().commit()
    }

    @Test
    fun aGameLeftBeforeItsEndSurvivesARestart() {
        assertEquals(RelaxEntry(), repo.entry("a"))
        assertTrue(repo.entries.value.isEmpty(), "never started")
        repo.chooseVariant("a", "10")
        repo.save("a", left)
        repo.save("b", SavedRelaxGame("x", 7, null))
        for (r in listOf(repo, reloaded())) {
            assertEquals(RelaxEntry(variant = "10", saved = left), r.entry("a"))
            assertEquals(RelaxEntry(saved = SavedRelaxGame("x", 7, null)), r.entry("b"))
            assertEquals(setOf("a", "b"), r.entries.value.keys)
        }
        // The keys are part of every backup: they must not change.
        assertEquals("1|abc", prefs.getString("a.saved", null))
        assertEquals(42, prefs.getLong("a.savedSeed", 0))
    }

    @Test
    fun theEndCountsAndDropsTheStoredState() {
        repo.save("a", left)
        assertFalse(repo.record("a", outcome(solved = true, value = 30)), "the first value is no new best")
        assertNull(repo.entry("a").saved)
        assertFalse(repo.record("a", outcome(solved = false, value = 30)))
        assertTrue(repo.record("a", outcome(solved = false, value = 31)))
        assertFalse(repo.record("a", outcome(solved = true)), "no value")
        assertFalse(repo.record("a", outcome(solved = false, value = 12)))
        assertEquals(RelaxRecord(solved = 2, best = 31), repo.entry("a").record)
        assertEquals(RelaxEntry(RelaxRecord(solved = 2, best = 31)), reloaded().entry("a"))
        assertEquals(RelaxEntry(), repo.entry("b"), "the other game")
    }

    @Test
    fun resettingForgetsEverything() {
        repo.save("a", left)
        repo.record("b", outcome(solved = true, value = 3))
        repo.clear()
        assertTrue(repo.entries.value.isEmpty())
        assertTrue(reloaded().entries.value.isEmpty())
    }

    /** A backup may come from another app version. */
    @Test
    fun valuesOfAnotherTypeCountAsMissing() {
        prefs.edit()
            .putString("a.solved", "viele").putString("a.best", "hoch").putInt("a.variant", 3).putInt("a.saved", 4)
            .putInt("b.solved", -4).putInt("b.best", 12).putString("b.saved", "1|abc").putString("b.savedSeed", "42")
            .putBoolean("ohne Punkt", true)
            .commit()
        assertEquals(RelaxEntry(), repo.entry("a"))
        assertEquals(RelaxEntry(RelaxRecord(solved = 0, best = 12), saved = SavedRelaxGame("1|abc", 0, null)), repo.entry("b"))
        repo.chooseVariant("a", "10")
        assertEquals("10", reloaded().entry("a").variant)
    }
}
