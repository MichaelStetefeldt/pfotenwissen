package io.github.michaelstetefeldt.pfotenwissen.core.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

/** The newest published release of the app: its version and the page to download it from. */
data class LatestRelease(val version: AppVersion, val link: String)

/**
 * GitHub's "latest release" of the app's own repository (REST API, readable without an account). GitHub leaves out
 * drafts and pre-releases there; the app checks that again rather than relying on it.
 */
object GitHubReleases {
    private val OWNER = Regex("[A-Za-z0-9][A-Za-z0-9-]{0,38}")
    private val REPOSITORY = Regex("[A-Za-z0-9._-]{1,100}")

    /** What may follow ".../releases/" in a link: plain path segments such as "tag/v0.11.0-beta.1". */
    private val RELEASE_PATH = Regex("[A-Za-z0-9._+-]+(?:/[A-Za-z0-9._+-]+)*")
    private const val MAX_LINK = 300

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true // null where the field has a default: the default
        isLenient = false
    }

    /** The four fields the app needs; the API sends many more (assets, author, notes), they are skipped. */
    @Serializable
    private data class ReleaseJson(
        @SerialName("tag_name") val tagName: String? = null,
        @SerialName("html_url") val htmlUrl: String? = null,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
    )

    /**
     * "https://github.com/OWNER/REPO" becomes "https://api.github.com/repos/OWNER/REPO/releases/latest".
     * Null if [projectUrl] is no plain GitHub repository address - then the app does not ask at all.
     */
    fun latestReleaseApiUrl(projectUrl: String): String? {
        val uri = runCatching { URI(projectUrl.trim()) }.getOrNull() ?: return null
        if (uri.scheme != "https" || !uri.host.equals("github.com", ignoreCase = true) || uri.port != -1) return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        val parts = uri.rawPath.orEmpty().removeSuffix("/").removePrefix("/").split('/')
        if (parts.size != 2) return null
        val (owner, repository) = parts
        if (!OWNER.matches(owner) || !REPOSITORY.matches(repository) || repository == "." || repository == "..") return null
        return "https://api.github.com/repos/$owner/$repository/releases/latest"
    }

    /**
     * Reads the API's answer. Null if it holds no usable release: not readable, a draft, marked as pre-release, or a
     * tag that is no version (see [AppVersion.parse]). A tag such as "v0.11.0-beta.1" counts as long as GitHub does
     * not mark the release itself as pre-release.
     */
    fun parseLatest(text: String, projectUrl: String): LatestRelease? {
        val release = runCatching { json.decodeFromString(ReleaseJson.serializer(), text) }.getOrNull() ?: return null
        if (release.draft || release.prerelease) return null
        val version = AppVersion.parse(release.tagName) ?: return null
        return LatestRelease(version, releaseLink(release.htmlUrl, projectUrl))
    }

    /**
     * [link] if it leads to a release page of the project itself ([projectUrl] + "/releases/…"), otherwise the
     * project's page of the latest release. So "Herunterladen" never opens a page anywhere else - not even through
     * "/../" in the path.
     */
    fun releaseLink(link: String?, projectUrl: String): String {
        val prefix = projectUrl.trim().removeSuffix("/") + "/releases/"
        if (link != null && link.length <= MAX_LINK && link.startsWith(prefix)) {
            val rest = link.substring(prefix.length)
            if (RELEASE_PATH.matches(rest) && rest.split('/').none { it == "." || it == ".." }) return link
        }
        return prefix + "latest"
    }
}
