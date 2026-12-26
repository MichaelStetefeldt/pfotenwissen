package io.github.michaelstetefeldt.pfotenwissen.core.legacy.v0_9

import java.net.URI

enum class PackStatus { NEW, UPDATE_AVAILABLE, INSTALLED, INCOMPATIBLE }

data class PackOffer(
    val entry: IndexEntry,
    val sourceUrl: String,
    val packUrl: String,
    val status: PackStatus,
    val installedVersion: Int?,
)

/** Compares an online index with the installed packs and works out what can be installed or updated. */
object UpdatePlanner {

    fun plan(
        indexUrl: String,
        index: ContentIndex,
        installed: Map<String, Int>,
        supportedFormat: Int = CONTENT_FORMAT,
    ): List<PackOffer> = index.packs.map { entry ->
        val installedVersion = installed[entry.id]
        val status = when {
            entry.format > supportedFormat -> PackStatus.INCOMPATIBLE
            installedVersion == null -> PackStatus.NEW
            entry.version > installedVersion -> PackStatus.UPDATE_AVAILABLE
            else -> PackStatus.INSTALLED
        }
        PackOffer(entry, indexUrl, resolve(indexUrl, entry.file), status, installedVersion)
    }

    /** Keeps one offer per pack id: the highest version, preferring offers that can be installed. */
    fun merge(offers: List<PackOffer>): List<PackOffer> = offers
        .groupBy { it.entry.id }
        .map { (_, group) ->
            group.sortedWith(
                compareBy<PackOffer> { it.status == PackStatus.INCOMPATIBLE }
                    .thenByDescending { it.entry.version },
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
