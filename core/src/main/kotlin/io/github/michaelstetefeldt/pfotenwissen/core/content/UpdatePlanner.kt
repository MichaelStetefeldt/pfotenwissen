package io.github.michaelstetefeldt.pfotenwissen.core.content

import java.net.URI

enum class PackStatus { NEW, UPDATE_AVAILABLE, INSTALLED, INCOMPATIBLE }

data class PackOffer(
    val entry: IndexEntry,
    val sourceUrl: String,
    val packUrl: String,
    val status: PackStatus,
    val installedVersion: Int?,
) {
    /**
     * An update to the version that is installed already: it brings what an older app left out of that copy (see
     * [UpdatePlanner.statusFor]). There is no step from one version to another to show.
     */
    val completesInstalled: Boolean get() = status == PackStatus.UPDATE_AVAILABLE && installedVersion == entry.version
}

/**
 * The optional content of a pack, counted as the lengths of its lists: in the index entry ([IndexEntry.contentCounts])
 * and for an installed pack, by the importer, the lengths of the pack it imported - never what it kept of them.
 *
 * An app that cannot store a kind imports a pack without it and without a word: the first beta dropped [articles], apps
 * before 0.12 drop [exercises], [synonyms] and [sourceLinks]. Its copy then counts less than the same version offers.
 */
data class ContentCounts(
    val articles: Int = 0,
    val exercises: Int = 0,
    val synonyms: Int = 0,
    val sourceLinks: Int = 0,
) {
    /** True if [offered] has more of any kind than this installed copy. */
    fun lacksAnyOf(offered: ContentCounts): Boolean =
        offered.articles > articles || offered.exercises > exercises || offered.synonyms > synonyms || offered.sourceLinks > sourceLinks
}

/** What the pack behind this entry has, as `tools/build_index.py` counts it. */
val IndexEntry.contentCounts: ContentCounts get() = ContentCounts(articles, exercises, synonyms, sourceLinks)

/** What this pack has; the importer stores the same lengths. */
val ContentPack.contentCounts: ContentCounts get() = ContentCounts(articles.size, exercises.size, synonyms.size, sourceLinks.size)

/** Compares an online index with the installed packs and works out what can be installed or updated. */
object UpdatePlanner {

    /** [installedCounts]: the [ContentCounts] of each installed pack, see [statusFor]. */
    fun plan(
        indexUrl: String,
        index: ContentIndex,
        installed: Map<String, Int>,
        supportedFormat: Int = CONTENT_FORMAT,
        installedCounts: Map<String, ContentCounts> = emptyMap(),
    ): List<PackOffer> = index.packs.map { entry ->
        val installedVersion = installed[entry.id]
        val status = statusFor(entry, installedVersion, installedCounts[entry.id], supportedFormat)
        PackOffer(entry, indexUrl, resolve(indexUrl, entry.file), status, installedVersion)
    }

    /**
     * An installed pack of the same version counts as outdated if its [installedCounts] lack content the entry offers:
     * an older app imported it and dropped what it could not store. So that content is fetched once the app can show
     * it; afterwards the counts are the same and nothing is offered again. Without counts (null) only the version
     * counts. (An index that counts more than its pack holds keeps offering it; `ContentRepository.install` then
     * refuses to import the same pack again.)
     */
    fun statusFor(entry: IndexEntry, installedVersion: Int?, installedCounts: ContentCounts?, supportedFormat: Int = CONTENT_FORMAT): PackStatus = when {
        entry.format > supportedFormat -> PackStatus.INCOMPATIBLE
        installedVersion == null -> PackStatus.NEW
        entry.version > installedVersion -> PackStatus.UPDATE_AVAILABLE
        entry.version == installedVersion && installedCounts != null && installedCounts.lacksAnyOf(entry.contentCounts) -> PackStatus.UPDATE_AVAILABLE
        else -> PackStatus.INSTALLED
    }

    /**
     * Keeps one offer per pack id: the highest version, preferring offers that can be installed. At the same version an
     * update (one that completes the installed copy) goes before "installed", whatever the order of the sources: a
     * source with an index of before 0.12 has no counts and must not hide the content another one offers. A source
     * that counts more than its pack has cannot make the app import it again and again: `ContentRepository.install`
     * refuses a completion that brings nothing.
     */
    fun merge(offers: List<PackOffer>): List<PackOffer> = offers
        .groupBy { it.entry.id }
        .map { (_, group) ->
            group.sortedWith(
                compareBy<PackOffer> { it.status == PackStatus.INCOMPATIBLE }
                    .thenByDescending { it.entry.version }
                    .thenBy { it.status != PackStatus.UPDATE_AVAILABLE },
            ).first()
        }
        .sortedWith(compareBy<PackOffer> { it.status.ordinal }.thenBy { it.entry.title })

    /** Resolves [file] against [indexUrl]; only https results are accepted. */
    fun resolve(indexUrl: String, file: String): String {
        val resolved = URI(indexUrl).resolve(file.trim()).toString()
        require(resolved.startsWith("https://")) { "Nur https-Adressen sind erlaubt: $resolved" }
        return resolved
    }

    fun isValidSourceUrl(url: String): Boolean = runCatching {
        val uri = URI(url.trim())
        uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.path.orEmpty().endsWith(".json")
    }.getOrDefault(false)
}
