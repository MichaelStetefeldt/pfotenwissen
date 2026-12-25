package io.github.michaelstetefeldt.pfotenwissen.core.update

/**
 * An app version as in Semantic Versioning 2.0 (semver.org): MAJOR.MINOR.PATCH, optionally followed by a
 * pre-release such as "-beta.1" and build metadata such as "+42". Order: 0.11.0-beta.1 < 0.11.0-beta.2 < 0.11.0 < 0.11.1.
 *
 * Build metadata does not count when comparing, so it is not kept: two versions are equal exactly when they
 * compare as equal.
 */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    /** The dot-separated identifiers after "-", e.g. ["beta", "1"]; empty for a final release. */
    val preRelease: List<String> = emptyList(),
) : Comparable<AppVersion> {

    override fun compareTo(other: AppVersion): Int {
        compareValues(major, other.major).let { if (it != 0) return it }
        compareValues(minor, other.minor).let { if (it != 0) return it }
        compareValues(patch, other.patch).let { if (it != 0) return it }
        // A pre-release comes before the release it leads up to.
        if (preRelease.isEmpty() || other.preRelease.isEmpty()) return compareValues(preRelease.isEmpty(), other.preRelease.isEmpty())
        for ((mine, theirs) in preRelease.zip(other.preRelease)) {
            compareIdentifiers(mine, theirs).let { if (it != 0) return it }
        }
        // All shared identifiers equal: the longer pre-release is the later one (beta < beta.1).
        return compareValues(preRelease.size, other.preRelease.size)
    }

    /** "0.11.0" or "0.11.0-beta.1": without a leading "v" and without build metadata. */
    override fun toString(): String =
        "$major.$minor.$patch" + if (preRelease.isEmpty()) "" else preRelease.joinToString(".", prefix = "-")

    companion object {
        private const val MAX_LENGTH = 128

        // The pattern from semver.org: no leading zeros in numbers, no empty identifiers.
        private val SEMVER = Regex(
            "(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)" +
                "(?:-((?:0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*)(?:\\.(?:0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*))*))?" +
                "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?",
        )
        private val NUMERIC = Regex("[0-9]+")

        /**
         * Reads "0.11.0", "v0.11.0-beta.1" or "1.0.0+42". Null for anything else - also for "dev-12" (the builds of
         * the main branch) or "0.11": then there is nothing to compare.
         */
        fun parse(text: String?): AppVersion? {
            val clean = text?.trim()?.let { if (it.startsWith('v') || it.startsWith('V')) it.substring(1) else it }
            if (clean.isNullOrEmpty() || clean.length > MAX_LENGTH) return null
            val match = SEMVER.matchEntire(clean) ?: return null
            val (major, minor, patch) = match.destructured
            return AppVersion(
                major = major.toIntOrNull() ?: return null,
                minor = minor.toIntOrNull() ?: return null,
                patch = patch.toIntOrNull() ?: return null,
                preRelease = match.groupValues[4].takeIf { it.isNotEmpty() }?.split('.').orEmpty(),
            )
        }

        /**
         * Numbers compare as numbers (beta.2 < beta.10) and come before words (beta.1 < beta.rc); words compare
         * character by character in ASCII order.
         */
        private fun compareIdentifiers(a: String, b: String): Int {
            val aNumeric = NUMERIC.matches(a)
            val bNumeric = NUMERIC.matches(b)
            return when {
                // Without leading zeros the longer number is the larger one; no overflow for long numbers.
                aNumeric && bNumeric -> compareValues(a.length, b.length).takeIf { it != 0 } ?: a.compareTo(b)
                aNumeric -> -1
                bNumeric -> 1
                else -> a.compareTo(b)
            }
        }
    }
}
