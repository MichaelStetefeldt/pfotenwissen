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
 * (such as `<` or `|`) have to be percent-encoded. Which characters count as invisible says [isHiddenInLink]; they are
 * checked by code point, so outside the first plane too. Without a browser the app shows the address and offers to
 * copy it ("Link kopieren"): no hidden text may come along.
 */
fun isSafeHttpsLink(url: String): Boolean {
    if (url.length > MAX_LINK_LENGTH || !url.startsWith("https://")) return false
    if (url.codePoints().anyMatch { isHiddenInLink(it) }) return false
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val host = uri.host
    return uri.scheme == "https" && !host.isNullOrEmpty() && uri.rawUserInfo == null && isHostName(host)
}

/**
 * White space (no-break spaces and line separators included), control and format characters, lone surrogates, and
 * every code point Unicode marks as default ignorable ([DEFAULT_IGNORABLE]). Not every one of those is a format
 * character: variation selectors (256 of them, enough to hide any bytes), fillers and the combining grapheme joiner
 * are marks or letters that show as nothing. Visible characters outside ASCII stay allowed ("Begriffsklärung").
 */
private fun isHiddenInLink(codePoint: Int): Boolean =
    Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint) || Character.isISOControl(codePoint) ||
        DEFAULT_IGNORABLE.any { codePoint in it } ||
        when (Character.getType(codePoint).toByte()) {
            Character.FORMAT, Character.SURROGATE -> true
            else -> false
        }

/**
 * Default_Ignorable_Code_Point as of Unicode 18.0 (DerivedCoreProperties.txt), written out: neither the JVM nor Android
 * offers this property, and the categories they know depend on their Unicode version.
 */
private val DEFAULT_IGNORABLE = listOf(
    0x00AD..0x00AD, // SOFT HYPHEN
    0x034F..0x034F, // COMBINING GRAPHEME JOINER
    0x061C..0x061C, // ARABIC LETTER MARK
    0x115F..0x1160, // HANGUL CHOSEONG FILLER, HANGUL JUNGSEONG FILLER
    0x17B4..0x17B5, // KHMER VOWEL INHERENT AQ, AA
    0x180B..0x180F, // MONGOLIAN FREE VARIATION SELECTORS, MONGOLIAN VOWEL SEPARATOR
    0x200B..0x200F, // ZERO WIDTH SPACE … RIGHT-TO-LEFT MARK
    0x202A..0x202E, // bidi embeddings and overrides
    0x2060..0x206F, // WORD JOINER … NOMINAL DIGIT SHAPES, with the bidi isolates
    0x3164..0x3164, // HANGUL FILLER
    0xFE00..0xFE0F, // VARIATION SELECTOR-1 … 16
    0xFEFF..0xFEFF, // ZERO WIDTH NO-BREAK SPACE (byte order mark)
    0xFFA0..0xFFA0, // HALFWIDTH HANGUL FILLER
    0xFFF0..0xFFF8, // reserved
    0x1BCA0..0x1BCA3, // SHORTHAND FORMAT CONTROLS
    0x1D173..0x1D17A, // MUSICAL SYMBOL BEGIN BEAM … END PHRASE
    0xE0000..0xE0FFF, // tag characters, VARIATION SELECTOR-17 … 256, reserved
)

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
