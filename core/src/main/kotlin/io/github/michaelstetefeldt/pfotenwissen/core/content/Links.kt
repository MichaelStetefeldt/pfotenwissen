package io.github.michaelstetefeldt.pfotenwissen.core.content

import java.net.URI

/** Longest link the app opens, in characters. */
const val MAX_LINK_LENGTH = 300

/**
 * True if [url] may be opened in the browser: `https://` (in lower case, as packs write it) with a host, at most
 * [MAX_LINK_LENGTH] characters, without user info ("https://doi.org@example.com/"), white space, control or invisible
 * characters. `http:`, `intent:`, `market:`, `javascript:` and every other scheme are refused.
 *
 * Packs can come from foreign sources: the validator checks every link with this, and the app checks again right before
 * it opens one. The host has to be plain ASCII (international domains in their `xn--` form), so no host can pass for a
 * look-alike. Characters that are not allowed in an address as they are (such as `<` or `|`) have to be
 * percent-encoded.
 */
fun isSafeHttpsLink(url: String): Boolean {
    if (url.length > MAX_LINK_LENGTH || !url.startsWith("https://")) return false
    if (url.any { it.isWhitespace() || it.isISOControl() || it.category == CharCategory.FORMAT }) return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    return uri.scheme == "https" && !uri.host.isNullOrEmpty() && uri.rawUserInfo == null
}

/** The host of a safe link in lower case, to show next to it ("doi.org"); null if [isSafeHttpsLink] refuses [url]. */
fun linkHost(url: String): String? = if (isSafeHttpsLink(url)) URI(url).host.lowercase() else null
