package io.github.michaelstetefeldt.pfotenwissen.core.content

import java.net.URI
import java.text.Normalizer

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

/**
 * [label] as it may stand before a host: on one line, without control and format characters and composed (NFC, "ó"
 * as one letter). Packs can come from foreign sources: a bidi override (U+202E) in a label would turn the host after it
 * around on screen, and "gro.elpmaxe.www" would show as "www.example.org". [isSafeHttpsLink] keeps these characters out
 * of the address.
 */
fun plainLabel(label: String): String = buildString {
    label.codePoints().forEach { c ->
        val type = Character.getType(c)
        when {
            Character.isWhitespace(c) || Character.isSpaceChar(c) -> if (isNotEmpty() && last() != ' ') append(' ')
            type == Character.CONTROL.toInt() || type == Character.FORMAT.toInt() -> Unit
            else -> appendCodePoint(c)
        }
    }
}.trimEnd().let { Normalizer.normalize(it, Normalizer.Form.NFC) }

/**
 * True if [label] (cleaned by [plainLabel]) is the plain name of a work, as the labels of the official packs are
 * ("Feuerbacher & Wynne 2014", "Faragó 2010", "Ziv (2017)", "Volltext"): Latin letters, the digits 0 to 9, spaces and
 * & , ' ’ ( ) - – only, and the full stop of "et al." before a space, a comma or the end ("Hiby et al. 2004"). Anything
 * else could make a label look like a host or like the separator before one: any other full stop, a middle dot or a
 * bullet, ONE DOT LEADER (U+2024), but also letters and digits of other scripts that look like a dot (Lisu U+A4F8,
 * Canadian syllabics U+1427, the Arabic-Indic zero U+0660). Only upper and lower case letters count, which leaves out
 * the Latin modifier letters and LATIN LETTER SINOLOGICAL DOT (U+A78F), a middle dot.
 *
 * One rule for app and checks: the app shows a label before its host only if it is such a name (and leaves any other
 * label out, as if there were none), [PackValidator] warns about any other label, and the tools of the content check
 * the link register by the same rule. A label left out takes the work away from its row ("doi.org" alone; TalkBack
 * names every work of the text or, with as many links as works, the work at the same place).
 */
fun isWorkName(label: String): Boolean = label.isNotEmpty() && label.replace(ET_AL, " et al").codePoints().allMatch { c ->
    c in '0'.code..'9'.code || c in WORK_NAME_MARKS ||
        Character.UnicodeScript.of(c) == Character.UnicodeScript.LATIN && Character.getType(c) in CASED_LETTERS
}

/** "et al." of a work by several authors, before a space, a comma or nothing: no host can be made of that full stop. */
private val ET_AL = Regex(""" et al\.(?=[ ,]|$)""")

private val WORK_NAME_MARKS = " &,'’()-–".map { it.code }.toSet()

private val CASED_LETTERS = setOf(Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER).map { it.toInt() }.toSet()
