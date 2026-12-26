package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppSettings
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SettingsRepository
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The setting "Quellen als Links": off at first, kept across a restart, and a foreign value never crashes the app. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SourceLinksSettingTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs: SharedPreferences get() = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        prefs.edit().clear().commit()
    }

    /** What the next start of the app reads. */
    private fun reloaded() = SettingsRepository(context).current

    @Test
    fun itIsOffAtFirst() {
        assertFalse(AppSettings().sourceLinks)
        assertFalse(reloaded().sourceLinks)
    }

    @Test
    fun itSurvivesARestart() {
        SettingsRepository(context).update { it.copy(sourceLinks = true) }
        assertTrue(reloaded().sourceLinks)
        // The key is part of every backup: it must not change.
        assertTrue(prefs.getBoolean("source_links", false))

        SettingsRepository(context).update { it.copy(sourceLinks = false) }
        assertFalse(reloaded().sourceLinks)
    }

    @Test
    fun otherSettingsLeaveItAsItIs() {
        val settings = SettingsRepository(context)
        settings.update { it.copy(sourceLinks = true) }
        settings.update { it.copy(roundSize = 10, haptics = true) }
        val s = reloaded()
        assertTrue(s.sourceLinks)
        assertEquals(10, s.roundSize)
    }

    @Test
    fun aForeignValueFromABackupMeansTheDefault() {
        val foreign = listOf<Pair<String, SharedPreferences.Editor.() -> Unit>>(
            "text" to { putString("source_links", "true") },
            "number" to { putInt("source_links", 1) },
            "long" to { putLong("source_links", 1L) },
            "float" to { putFloat("source_links", 1f) },
            "set" to { putStringSet("source_links", setOf("true")) },
        )
        for ((kind, write) in foreign) {
            // As if a backup of another app version had put something else under the key.
            val editor = prefs.edit().clear().putInt("round_size", 15)
            editor.write()
            editor.commit()

            val s = reloaded()
            assertFalse(s.sourceLinks, kind)
            assertEquals(15, s.roundSize, "$kind: the other settings are still read")

            // Switching it on writes a proper value again.
            SettingsRepository(context).update { it.copy(sourceLinks = true) }
            assertTrue(reloaded().sourceLinks, kind)
        }
    }
}
