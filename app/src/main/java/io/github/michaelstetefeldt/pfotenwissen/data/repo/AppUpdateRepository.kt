package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.core.update.AppVersion
import io.github.michaelstetefeldt.pfotenwissen.core.update.GitHubReleases
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A newer app version than the installed one, as the start page announces it. */
data class AppUpdate(val version: String, val link: String)

/**
 * Asks GitHub for the newest app release. It never installs anything: Android does not update apps from outside a
 * store by itself, so the start page only links to the download.
 *
 * Only while "Täglich nach neuen Inhalten suchen" is on: then at most once a day at start, alongside the daily
 * content check, and with every "Nach Updates suchen" in the library. Switched off, it makes no request at all.
 */
class AppUpdateRepository(
    private val settings: SettingsRepository,
    private val fetcher: ContentFetcher,
    private val projectUrl: String,
    installedVersion: String,
    private val clock: AppClock,
) {
    /** Null for the builds of the main branch ("dev-12"): nothing to compare with, so nothing is asked either. */
    private val installed: AppVersion? = AppVersion.parse(installedVersion)
    private val apiUrl: String? = GitHubReleases.latestReleaseApiUrl(projectUrl)

    /** What the start page shows: a newer version that was not put off with "Später" - or null. */
    val update: Flow<AppUpdate?> = settings.settings.map { updateFor(it) }.distinctUntilChanged()

    fun updateFor(s: AppSettings): AppUpdate? {
        val current = installed ?: return null
        val latest = AppVersion.parse(s.latestAppVersion) ?: return null
        if (latest <= current) return null
        // Exactly the version put off: if that release is withdrawn, an older one (still newer than the installed
        // one) is announced again.
        if (latest == AppVersion.parse(s.dismissedAppVersion)) return null
        // Checked again: settings can come back from a backup of another app version.
        return AppUpdate(latest.toString(), GitHubReleases.releaseLink(s.latestAppLink, projectUrl))
    }

    /** At start: at most once a day. */
    suspend fun checkIfDue() {
        val s = settings.current
        if (!s.autoUpdateCheck) return
        // A check "in the future" (the clock was set back) does not block the next one.
        if (clock.now() - s.lastAppVersionCheck in 0L until DAY_MS) return
        check()
    }

    /** "Nach Updates suchen": every time, as long as the switch is on. Errors stay silent, like those of the daily content check. */
    suspend fun check() {
        if (!settings.current.autoUpdateCheck) return
        val url = apiUrl ?: return
        if (installed == null) return
        try {
            val release = GitHubReleases.parseLatest(fetcher.fetch(url, MAX_RELEASE_BYTES).decodeToString(), projectUrl)
            settings.update { s ->
                val checked = s.copy(lastAppVersionCheck = clock.now())
                // An unusable answer (a draft, a pre-release, a tag that is no version) changes nothing.
                if (release == null) checked else checked.copy(latestAppVersion = release.version.toString(), latestAppLink = release.link)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline, rate limit, no published release yet (404): tried for today, nothing else changes.
            settings.update { it.copy(lastAppVersionCheck = clock.now()) }
        }
    }

    /** "Später": exactly this version is not announced again, any other one is. */
    fun dismiss(version: String) = settings.update { it.copy(dismissedAppVersion = version) }

    companion object {
        /** The answer includes the release notes and the list of files: a few KB, far below this. */
        const val MAX_RELEASE_BYTES = 512 * 1024
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
