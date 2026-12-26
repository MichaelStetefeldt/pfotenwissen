package io.github.michaelstetefeldt.pfotenwissen.core.content

import java.net.URI

/** Longest link the app opens, in characters. */
const val MAX_LINK_LENGTH = 300

/**
 * True if [url] may be opened in the browser: `https://` (in lower case, as packs write it) with a host name, at most
 * [MAX_LINK_LENGTH] characters, without user info ("https://doi.org@example.com/"), white space, control or invisible
 * characters. `http:`, `intent:`, `market:`, `javascript:` and every other scheme are refused.
 *
 * Packs can come from foreign sources: the validator checks every link with this, and the app checks again right before
 * it opens one. The host has to be plain ASCII (international domains in their `xn--` form), so no host can pass for a
 * look-alike, and a name, not an IP address ([isHostName]). Characters that are not allowed in an address as they are
 * (such as `<` or `|`) have to be percent-encoded. Characters count by code point: invisible ones outside the first
 * plane (tag characters such as U+E0041) and a lone half of a surrogate pair are refused as well.
 */
fun isSafeHttpsLink(url: String): Boolean {
    if (url.length > MAX_LINK_LENGTH || !url.startsWith("https://")) return false
    if (url.codePoints().anyMatch { isHiddenInLink(it) }) return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val host = uri.host
    return uri.scheme == "https" && !host.isNullOrEmpty() && uri.rawUserInfo == null && isHostName(host)
}

/** White space (no-break spaces and line separators included), control and format characters, and lone surrogates. */
private fun isHiddenInLink(codePoint: Int): Boolean =
    Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint) || Character.isISOControl(codePoint) ||
        when (Character.getType(codePoint).toByte()) {
            Character.FORMAT, Character.SURROGATE -> true
            else -> false
        }

/**
 * False for an IP address and for the phone itself (localhost). Browsers read a host whose last label is a number as
 * an IPv4 address, in octal or hex as well ("0177.0.0.1", "2130706433" and "0x7f000001" are all 127.0.0.1): the host
 * the app shows would not be the one the browser goes to. Top-level domains in their `xn--` form stay allowed.
 */
private fun isHostName(host: String): Boolean {
    if (host.startsWith("[")) return false // IPv6
    val name = host.lowercase().removeSuffix(".")
    val last = name.substringAfterLast('.')
    if (last.all { it in '0'..'9' } || last.startsWith("0x")) return false
    return name != "localhost" && !name.endsWith(".localhost")
}

/** The host of a safe link in lower case, to show next to it ("doi.org"); null if [isSafeHttpsLink] refuses [url]. */
fun linkHost(url: String): String? = if (isSafeHttpsLink(url)) URI(url).host.lowercase() else null
