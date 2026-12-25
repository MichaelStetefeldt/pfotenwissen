package io.github.michaelstetefeldt.pfotenwissen.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetchException
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppClock
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdateRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The look for a new app version: when GitHub is asked, what is kept, what the start page announces. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppUpdateTest {

    private class FakeClock(var ms: Long = 1_800_000_000_000) : AppClock {
        override fun now() = ms
        override fun today() = ms / DAY
    }

    /** Stands in for GitHub: counts the requests and answers with whatever [answer] gives. */
    private class FakeGitHub : ContentFetcher {
        val requests = mutableListOf<String>()
        var answer: () -> String = { throw ContentFetchException("Nicht gefunden (404).") }

        override suspend fun fetch(url: String, maxBytes: Int): ByteArray {
            requests += url
            return answer().encodeToByteArray().also { if (it.size > maxBytes) throw ContentFetchException("Datei zu groß.") }
        }
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var settings: SettingsRepository
    private val clock = FakeClock()
    private val github = FakeGitHub()

    @Before
    fun setUp() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit()
        settings = SettingsRepository(context)
    }

    private fun repo(installed: String = "0.11.0", project: String = PROJECT) =
        AppUpdateRepository(settings, github, project, installed, clock)

    private fun publish(tag: String, draft: Boolean = false, prerelease: Boolean = false, link: String = "$PROJECT/releases/tag/$tag") {
        github.answer = {
            """{"url":"https://api.github.com/repos/x/1","html_url":"$link","tag_name":"$tag","name":"$tag","draft":$draft,""" +
                """"prerelease":$prerelease,"assets":[{"name":"pfotenwissen.apk","size":9000000}],"body":"Neu: …"}"""
        }
    }

    private suspend fun AppUpdateRepository.shown(): AppUpdate? = update.first()

    @Test
    fun switchedOffNothingIsAskedAtAll() = runTest {
        settings.update { it.copy(autoUpdateCheck = false) }
        publish("v0.12.0")
        val updates = repo()
        updates.checkIfDue()
        updates.check() // "Nach Updates suchen" in the library
        assertTrue(github.requests.isEmpty(), github.requests.toString())
        assertNull(updates.shown())
    }

    @Test
    fun atTheStartGitHubIsAskedAtMostOnceADay() = runTest {
        publish("v0.12.0")
        val updates = repo()
        updates.checkIfDue()
        assertEquals(listOf("https://api.github.com/repos/MichaelStetefeldt/pfotenwissen/releases/latest"), github.requests)
        assertEquals(AppUpdate("0.12.0", "$PROJECT/releases/tag/v0.12.0"), updates.shown())

        updates.checkIfDue()
        clock.ms += 23 * HOUR
        repo().checkIfDue() // also after a restart of the app
        assertEquals(1, github.requests.size, "the same day")

        clock.ms += 2 * HOUR
        github.answer = { throw ContentFetchException("Keine Internetverbindung.") }
        updates.checkIfDue()
        assertEquals(2, github.requests.size, "the next day")
        updates.checkIfDue()
        assertEquals(2, github.requests.size, "offline also counts as asked for today")

        clock.ms -= 10 * DAY // the clock was set back: the last check lies "in the future"
        updates.checkIfDue()
        assertEquals(3, github.requests.size)
    }

    @Test
    fun byHandGitHubIsAskedEveryTime() = runTest {
        publish("v0.11.0")
        val updates = repo()
        repeat(3) { updates.check() }
        assertEquals(3, github.requests.size)
        assertNull(updates.shown(), "the installed version is no news")
        updates.checkIfDue()
        assertEquals(3, github.requests.size, "the daily check counts a check by hand")
    }

    @Test
    fun laterHidesExactlyThisVersion() = runTest {
        val updates = repo()
        publish("v0.12.0")
        updates.check()
        assertEquals("0.12.0", updates.shown()?.version)

        updates.dismiss("0.12.0")
        assertNull(updates.shown())
        updates.check()
        assertNull(updates.shown(), "asked again, the same version stays hidden")
        assertNull(repo().shown(), "also after a restart")

        // The newest release was withdrawn: the one before it was never put off, so it is announced again.
        publish("v0.11.5")
        updates.check()
        assertEquals(AppUpdate("0.11.5", "$PROJECT/releases/tag/v0.11.5"), updates.shown())
        publish("v0.12.0")
        updates.check()
        assertNull(updates.shown(), "exactly the version put off stays hidden")

        publish("v0.12.1")
        updates.check()
        assertEquals(AppUpdate("0.12.1", "$PROJECT/releases/tag/v0.12.1"), updates.shown())
    }

    @Test
    fun onlyANewerVersionThanTheInstalledOneIsAnnounced() = runTest {
        publish("v0.11.0-beta.2")
        repo(installed = "0.11.0-beta.1").check()
        assertEquals("0.11.0-beta.2", repo(installed = "0.11.0-beta.1").shown()?.version, "a newer beta")
        assertNull(repo(installed = "0.11.0-beta.2").shown(), "the same")
        assertNull(repo(installed = "0.11.0").shown(), "the release is newer than its beta")
        assertNull(repo(installed = "1.0.0").shown())
    }

    @Test
    fun unusableAnswersAndErrorsChangeNothing() = runTest {
        val updates = repo()
        publish("v0.12.0")
        updates.check()
        val known = AppUpdate("0.12.0", "$PROJECT/releases/tag/v0.12.0")

        listOf<() -> String>(
            { throw ContentFetchException("Zu viele Anfragen – bitte später erneut versuchen.") },
            { throw IllegalStateException("kaputt") },
            { "<html>Kein JSON</html>" },
            { """{"message":"Not Found"}""" },
            { "x".repeat(AppUpdateRepository.MAX_RELEASE_BYTES + 1) },
        ).forEach { answer ->
            github.answer = answer
            updates.check() // silent: no exception
            assertEquals(known, updates.shown())
        }
        publish("v0.13.0", draft = true)
        updates.check()
        publish("v0.13.0", prerelease = true)
        updates.check()
        publish("dev-14")
        updates.check()
        assertEquals(known, updates.shown())
        assertEquals(1 + 5 + 3, github.requests.size)
    }

    @Test
    fun withoutAReadableOwnVersionOrProjectAddressNothingIsAsked() = runTest {
        publish("v0.12.0")
        val dev = repo(installed = "dev-12") // a build of the main branch
        dev.checkIfDue()
        dev.check()
        repo(project = "https://example.org/pfotenwissen").check()
        assertTrue(github.requests.isEmpty(), github.requests.toString())

        settings.update { it.copy(latestAppVersion = "0.12.0", latestAppLink = "$PROJECT/releases/tag/v0.12.0") }
        assertNull(dev.shown(), "nothing to compare with")
    }

    @Test
    fun aForeignLinkIsNeverOffered() = runTest {
        publish("v0.12.0", link = "https://example.org/pfotenwissen.apk")
        val updates = repo()
        updates.check()
        assertEquals(AppUpdate("0.12.0", "$PROJECT/releases/latest"), updates.shown())

        // As if it came from a restored backup: the link is checked again before it is offered.
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putString("latest_app_version", "0.13.0")
            .putString("latest_app_link", "$PROJECT/releases/../../../someone-else/evil/releases")
            .commit()
        settings = SettingsRepository(context)
        assertEquals(AppUpdate("0.13.0", "$PROJECT/releases/latest"), repo().shown())
    }

    private companion object {
        const val PROJECT = "https://github.com/MichaelStetefeldt/pfotenwissen"
        const val HOUR = 60L * 60 * 1000
        const val DAY = 24 * HOUR
    }
}
