package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackLevel
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackProfile
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SettingsRepository
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Name and experience for feedback in the settings: saved, loaded, cleaned. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FeedbackProfileTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs: SharedPreferences get() = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        prefs.edit().clear().commit()
    }

    /** What the next start of the app reads. */
    private fun reloaded() = SettingsRepository(context).current

    @Test
    fun nothingIsGivenOrAskedAtFirst() {
        val s = reloaded()
        assertEquals(FeedbackProfile.None, s.feedbackProfile)
        assertFalse(s.feedbackProfileAsked)
        assertEquals("Keine Angaben", s.feedbackProfile.summary)
    }

    @Test
    fun theProfileIsSavedAndLoaded() {
        SettingsRepository(context).setFeedbackProfile(FeedbackProfile("Alex", FeedbackLevel.PRO))
        val s = reloaded()
        assertEquals(FeedbackProfile("Alex", FeedbackLevel.PRO), s.feedbackProfile)
        assertTrue(s.feedbackProfileAsked)
        assertEquals("Alex · Profi", s.feedbackProfile.summary)
        assertEquals("Profi", FeedbackProfile(level = FeedbackLevel.PRO).summary)
        assertEquals("Alex", FeedbackProfile("Alex").summary)

        FeedbackLevel.entries.forEach { level ->
            SettingsRepository(context).setFeedbackProfile(FeedbackProfile("", level))
            assertEquals(level, reloaded().feedbackLevel)
        }
    }

    @Test
    fun anAnswerWithoutDetailsCountsAsAsked() {
        val settings = SettingsRepository(context)
        settings.setFeedbackProfile(FeedbackProfile("Alex", FeedbackLevel.PRO))
        settings.setFeedbackProfile(FeedbackProfile.None)
        val s = reloaded()
        assertEquals(FeedbackProfile.None, s.feedbackProfile, "removed again")
        assertTrue(s.feedbackProfileAsked, "but never asked again")
    }

    @Test
    fun theNameIsOneTrimmedLineOfAtMost40Characters() {
        val settings = SettingsRepository(context)
        settings.setFeedbackProfile(FeedbackProfile("  Anna\r\nMaria\u0000\u202E \t ", FeedbackLevel.NONE))
        assertEquals("Anna Maria", settings.current.feedbackName, "line break and control characters gone")

        settings.setFeedbackProfile(FeedbackProfile("Ein sehr langer Name, ".repeat(5)))
        assertEquals("Ein sehr langer Name, Ein sehr langer Na", settings.current.feedbackName)
        assertEquals(FeedbackProfile.MAX_NAME, settings.current.feedbackName.length)
        assertEquals(settings.current.feedbackName, reloaded().feedbackName, "stored as cleaned")

        settings.setFeedbackProfile(FeedbackProfile("x".repeat(39) + "🐕 und mehr"))
        assertEquals("x".repeat(39), settings.current.feedbackName, "cut - but not through the middle of the emoji")
        settings.setFeedbackProfile(FeedbackProfile("Kim 🐕"))
        assertEquals("Kim 🐕", reloaded().feedbackName)
    }

    @Test
    fun invisibleCharactersGoAndANameWithNothingVisibleIsNoName() {
        val settings = SettingsRepository(context)
        for (invisible in listOf("\u200B", "\u2060", "\uFEFF", "\u061C", " \u200B \u200D ")) {
            settings.setFeedbackProfile(FeedbackProfile(invisible, FeedbackLevel.NONE))
            assertEquals("", settings.current.feedbackName, "„${invisible.map { "U+%04X".format(it.code) }}“ looks empty and is empty")
            assertEquals("Keine Angaben", settings.current.feedbackProfile.summary)
        }
        settings.setFeedbackProfile(FeedbackProfile("\uFEFFAn\u200Bna\u061C\u2060"))
        assertEquals("Anna", settings.current.feedbackName, "the Arabic letter mark turns the reading direction around like the others")
        settings.setFeedbackProfile(FeedbackProfile("Familie \uD83D\uDC68\u200D\uD83D\uDC69"))
        assertEquals("Familie \uD83D\uDC68\u200D\uD83D\uDC69", settings.current.feedbackName, "zero-width joiners hold emoji together")
    }

    @Test
    fun aNameNeverEndsInHalfAnEmoji() {
        // 39 letters and a dog: 41 UTF-16 units. Cut while typing, it must not keep the first half of the dog.
        val typed = "x".repeat(39) + "🐕"
        assertEquals("x".repeat(39), FeedbackProfile.fitName(typed))
        assertEquals("x".repeat(38) + "🐕", FeedbackProfile.fitName("x".repeat(38) + "🐕"), "a whole emoji fits")
        // Half an emoji from somewhere else (a backup, an old version) goes as well, also when the name is short.
        assertEquals("x".repeat(39), FeedbackProfile.cleanName("x".repeat(39) + "\uD83D"))
        assertEquals("Kim", FeedbackProfile.cleanName("Kim\uDC15"))
    }

    @Test
    fun storedValuesAreCheckedWhenRead() {
        // As a restored backup from another app version might have them.
        prefs.edit()
            .putString("feedback_name", "Zeile eins\nZeile zwei " + "y".repeat(50))
            .putString("feedback_level", "guru")
            .putBoolean("feedback_profile_asked", true)
            .commit()
        val s = reloaded()
        assertEquals(FeedbackLevel.NONE, s.feedbackLevel, "an unknown level counts as no answer")
        assertEquals(("Zeile eins Zeile zwei " + "y".repeat(50)).take(FeedbackProfile.MAX_NAME), s.feedbackName)
        assertTrue(s.feedbackProfileAsked)
    }
}
