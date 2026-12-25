package io.github.michaelstetefeldt.pfotenwissen.core.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GitHubReleasesTest {

    /** Shortened, but shaped like a real answer of GET /repos/{owner}/{repo}/releases/latest. */
    private fun release(
        tag: String = "v0.11.0-beta.1",
        htmlUrl: String? = "$PROJECT/releases/tag/v0.11.0-beta.1",
        draft: String = "false",
        prerelease: String = "false",
    ) = """
        {
          "url": "https://api.github.com/repos/MichaelStetefeldt/pfotenwissen/releases/1",
          "assets_url": "https://api.github.com/repos/MichaelStetefeldt/pfotenwissen/releases/1/assets",
          ${if (htmlUrl != null) "\"html_url\": \"$htmlUrl\"," else ""}
          "id": 1,
          "author": { "login": "someone", "id": 2, "site_admin": false, "user_view_type": "public" },
          "node_id": "RE_kwDOAbCdEf",
          "tag_name": "$tag",
          "target_commitish": "main",
          "name": "$tag",
          "draft": $draft,
          "immutable": false,
          "prerelease": $prerelease,
          "created_at": "2026-12-24T10:00:00Z",
          "published_at": "2026-12-24T10:05:00Z",
          "assets": [
            { "name": "pfotenwissen-0.11.0-beta.1.apk", "size": 9876543, "download_count": 3, "uploader": { "login": "github-actions[bot]" } }
          ],
          "tarball_url": "https://api.github.com/repos/MichaelStetefeldt/pfotenwissen/tarball/$tag",
          "body": "## Neu in dieser Version\n\n- Suche im Wissen „mit Anführungszeichen“ und \"escaped\" quotes",
          "reactions": { "total_count": 0, "+1": 0 }
        }
    """.trimIndent()

    @Test
    fun `the API address comes from the project address`() {
        assertEquals("https://api.github.com/repos/MichaelStetefeldt/pfotenwissen/releases/latest", GitHubReleases.latestReleaseApiUrl(PROJECT))
        assertEquals("https://api.github.com/repos/MichaelStetefeldt/pfotenwissen/releases/latest", GitHubReleases.latestReleaseApiUrl("$PROJECT/"))
        assertEquals("https://api.github.com/repos/a-b/c.d_e/releases/latest", GitHubReleases.latestReleaseApiUrl("https://github.com/a-b/c.d_e"))
    }

    @Test
    fun `without a plain GitHub repository address there is nothing to ask`() {
        listOf(
            "", "github.com/MichaelStetefeldt/pfotenwissen", "http://github.com/MichaelStetefeldt/pfotenwissen",
            "https://gitlab.com/MichaelStetefeldt/pfotenwissen", "https://github.com.evil.example/MichaelStetefeldt/pfotenwissen",
            "https://github.com/MichaelStetefeldt", "https://github.com/MichaelStetefeldt/pfotenwissen/tree/main",
            "https://github.com//pfotenwissen", "https://github.com/MichaelStetefeldt/..", "https://github.com/-x/repo",
            "https://user@github.com/MichaelStetefeldt/pfotenwissen", "https://github.com:8443/MichaelStetefeldt/pfotenwissen",
            "https://github.com/MichaelStetefeldt/pfotenwissen?tab=readme", "https://github.com/Michael Stetefeldt/pfotenwissen",
        ).forEach { assertNull(GitHubReleases.latestReleaseApiUrl(it), "„$it“") }
    }

    @Test
    fun `a published release is read - unknown fields are skipped`() {
        val latest = GitHubReleases.parseLatest(release(), PROJECT)
        assertEquals(LatestRelease(AppVersion(0, 11, 0, listOf("beta", "1")), "$PROJECT/releases/tag/v0.11.0-beta.1"), latest)

        val final = GitHubReleases.parseLatest(release(tag = "v1.0.0", htmlUrl = "$PROJECT/releases/tag/v1.0.0"), PROJECT)
        assertEquals("1.0.0", final?.version.toString())
        assertEquals("$PROJECT/releases/tag/v1.0.0", final?.link)
    }

    @Test
    fun `drafts and releases marked as pre-release are ignored`() {
        assertNull(GitHubReleases.parseLatest(release(draft = "true"), PROJECT))
        assertNull(GitHubReleases.parseLatest(release(prerelease = "true"), PROJECT))
        // Missing or null flags: what the API means by "latest" (published, no pre-release).
        assertEquals("0.11.0-beta.1", GitHubReleases.parseLatest(release(draft = "null", prerelease = "null"), PROJECT)?.version.toString())
        assertEquals("1.2.3", GitHubReleases.parseLatest("""{"tag_name":"v1.2.3"}""", PROJECT)?.version.toString())
    }

    @Test
    fun `broken answers and tags that are no version give nothing`() {
        listOf(
            "", "nicht json", "{", "[]", "null", "42", """{"message":"Not Found","status":"404"}""",
            """[{"tag_name":"v1.0.0"}]""", """{"tag_name":1.0}""", """{"tag_name":null}""", """{"tag_name":"v1.0.0","draft":"vielleicht"}""",
            release().dropLast(1),
        ).forEach { assertNull(GitHubReleases.parseLatest(it, PROJECT), it) }
        listOf("dev-12", "latest", "v1.0", "nightly").forEach { tag ->
            assertNull(GitHubReleases.parseLatest(release(tag = tag), PROJECT), tag)
        }
    }

    @Test
    fun `a link outside the own releases is replaced by the latest release page`() {
        val fallback = "$PROJECT/releases/latest"
        // In the whole answer: a foreign link, and none at all.
        assertEquals(fallback, GitHubReleases.parseLatest(release(htmlUrl = "https://example.org/pfotenwissen.apk"), PROJECT)?.link)
        assertEquals(fallback, GitHubReleases.parseLatest(release(htmlUrl = null), PROJECT)?.link)
        listOf(
            null,
            "",
            "https://github.com/someone-else/pfotenwissen/releases/tag/v0.11.0",
            "http://github.com/MichaelStetefeldt/pfotenwissen/releases/tag/v0.11.0",
            "$PROJECT/releases",
            "$PROJECT/releases/",
            "$PROJECT-fork/releases/tag/v0.11.0",
            "$PROJECT/releases/../../../someone-else/evil/releases/tag/v1",
            "$PROJECT/releases/tag/./x",
            "$PROJECT/releases/tag/%2e%2e/%2e%2e/x",
            "$PROJECT/releases/tag/v1?redirect=https://example.org",
            "$PROJECT/releases/tag/v1#x",
            "$PROJECT/releases//example.org",
            "$PROJECT/releases/tag/v1\\..\\..\\x",
            "$PROJECT/releases/tag/v1 x",
            "$PROJECT/releases/tag/" + "v".repeat(400),
        ).forEach { link -> assertEquals(fallback, GitHubReleases.releaseLink(link, PROJECT), "„$link“") }
        assertEquals(fallback, GitHubReleases.releaseLink("https://example.org", "$PROJECT/"))
        assertEquals("$PROJECT/releases/tag/v1.0.0+build.1", GitHubReleases.releaseLink("$PROJECT/releases/tag/v1.0.0+build.1", PROJECT))
    }

    private companion object {
        const val PROJECT = "https://github.com/MichaelStetefeldt/pfotenwissen"
    }
}
