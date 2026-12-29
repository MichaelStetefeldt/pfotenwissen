package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.content.MAX_LINK_LENGTH
import io.github.michaelstetefeldt.pfotenwissen.core.content.isSafeHttpsLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.isWorkName
import io.github.michaelstetefeldt.pfotenwissen.core.content.linkHost
import io.github.michaelstetefeldt.pfotenwissen.core.content.plainLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Links in packs can come from foreign sources: only plain https addresses may reach the browser. */
class LinksTest {

    private fun assertRefused(vararg urls: String) = urls.forEach { assertFalse(isSafeHttpsLink(it), "angenommen: $it") }

    @Test
    fun `https links with a host are safe`() {
        listOf(
            "https://doi.org/10.1000/182",
            "https://www.hundetraining-maria-wahrstaetter.at/",
            "https://www.gesetze-im-internet.de/tierschg/__2.html",
            "https://eur-lex.europa.eu/legal-content/DE/TXT/?uri=CELEX:32026R1818",
            "https://example.org",
            "https://example.org:8443/pfad#abschnitt",
            "https://WWW.Example.org/Pfad",
            "https://xn--bcher-kva.example/",
            "https://de.wikipedia.org/wiki/Hund_(Begriffsklärung)",
        ).forEach { assertTrue(isSafeHttpsLink(it), it) }
    }

    @Test
    fun `other schemes are refused`() {
        assertRefused(
            "http://doi.org/10.1000/182",
            "intent://scan/#Intent;scheme=zxing;package=com.google.zxing.client.android;end",
            "intent:#Intent;action=android.settings.SETTINGS;end",
            "javascript:alert(1)",
            "javascript://doi.org/%0Aalert(1)",
            "market://details?id=com.example.app",
            "file:///sdcard/Download/seite.html",
            "content://com.example.provider/datei",
            "data:text/html,<b>x</b>",
            "tel:+431234567",
            "mailto:info@example.org",
            "ftp://example.org/datei",
            "HTTPS://DOI.ORG/10.1000/182",
            "doi.org/10.1000/182",
            "//doi.org/10.1000/182",
            "",
        )
    }

    @Test
    fun `user info is refused`() {
        assertRefused(
            "https://user:pass@example.org/",
            "https://doi.org@example.com/10.1000/182",
            "https://@example.org/",
            "https://example.com\\@doi.org/",
        )
    }

    @Test
    fun `white space, control and invisible characters are refused`() {
        assertRefused(
            "https://exa mple.org/",
            "https://doi.org/10.1000/ 182",
            " https://doi.org/10.1000/182",
            "https://doi.org/10.1000/182 ",
            "https://doi.org/10.1000/182\n",
            "https://doi.org/\t10.1000/182",
            "https://doi.org/10.1000/182\u00A0",
            "https://doi.org/10.1000\u200B/182",
            "https://doi.org/\u202Egpj.exe",
            "https://doi.org/10.1000/182\u0000",
        )
    }

    /** Outside the first plane a character is two UTF-16 units, both of the category "surrogate", not "format". */
    @Test
    fun `invisible characters count by code point`() {
        assertRefused(
            "https://doi.org/10.1000/182\uDB40\uDC01", // LANGUAGE TAG in the path
            "https://doi.org/10.1000/182?q=\uDB40\uDC20", // TAG SPACE in the query
            "https://doi.org/10.1000/182#\uDB40\uDC65\uDB40\uDC76\uDB40\uDC69\uDB40\uDC6C", // "evil" hidden in tag characters
            "https://doi.org/10.1000/\uD834\uDD73182", // MUSICAL SYMBOL BEGIN BEAM
            "https://doi.org/10.1000/182\uD82F\uDCA0", // SHORTHAND FORMAT LETTER OVERLAP
            "https://doi.org/10.1000/182\uD800", // a lone high surrogate
            "https://doi.org/10.1000/\uDC00182", // a lone low surrogate
        )
        // What can be seen stays allowed outside the first plane too.
        assertTrue(isSafeHttpsLink("https://example.org/pfote-\uD83D\uDC3E"))
    }

    /**
     * Not everything that shows as nothing is a format character: variation selectors (256 of them, enough to hide any
     * bytes behind a DOI), fillers and the combining grapheme joiner are marks or letters. Unicode marks them as default
     * ignorable, together with code points it keeps free for more of their kind (such as U+E0080 … U+E00FF).
     */
    @Test
    fun `default ignorable code points are refused`() {
        val hidden = mapOf(
            "VARIATION SELECTOR-1" to 0xFE00,
            "VARIATION SELECTOR-16" to 0xFE0F,
            "VARIATION SELECTOR-17" to 0xE0100,
            "VARIATION SELECTOR-256" to 0xE01EF,
            "COMBINING GRAPHEME JOINER" to 0x034F,
            "HANGUL CHOSEONG FILLER" to 0x115F,
            "HANGUL JUNGSEONG FILLER" to 0x1160,
            "KHMER VOWEL INHERENT AQ" to 0x17B4,
            "KHMER VOWEL INHERENT AA" to 0x17B5,
            "MONGOLIAN FREE VARIATION SELECTOR ONE" to 0x180B,
            "MONGOLIAN FREE VARIATION SELECTOR FOUR" to 0x180F,
            "HANGUL FILLER" to 0x3164,
            "HALFWIDTH HANGUL FILLER" to 0xFFA0,
            "reserved U+2065" to 0x2065,
            "reserved U+FFF0" to 0xFFF0,
            "reserved U+FFF8" to 0xFFF8,
            "reserved U+E0000" to 0xE0000,
            "reserved U+E0080" to 0xE0080,
            "reserved U+E0FFF" to 0xE0FFF,
        )
        for ((name, codePoint) in hidden) {
            val c = String(Character.toChars(codePoint))
            for (url in listOf("https://doi.org/10.1000/182$c", "https://doi.org/10.1000/182?q=a${c}b", "https://doi.org/10.1000/182#$c")) {
                assertFalse(isSafeHttpsLink(url), "$name in ${url.substringBefore(c)}…")
            }
        }
        val bytes = (0x48..0x4B).joinToString("") { String(Character.toChars(0xE0100 + it - 0x10)) }
        assertFalse(isSafeHttpsLink("https://doi.org/10.1000/182$bytes"), "four bytes hidden in variation selectors")
        // Visible letters, marks and symbols stay allowed.
        listOf("https://de.wikipedia.org/wiki/Hund_(Begriffsklärung)", "https://example.org/caf\u0065\u0301", "https://example.org/\u2764").forEach {
            assertTrue(isSafeHttpsLink(it), it)
        }
    }

    /**
     * A browser reads a host whose last label is a number as an IPv4 address, in octal and hex too: the host shown next
     * to the link would not be the one it opens. Sources are never on the phone itself either.
     */
    @Test
    fun `IP addresses and the phone itself are refused`() {
        assertRefused(
            "https://192.168.178.1/",
            "https://127.0.0.1:8080/pfad",
            "https://0177.0.0.1/", // 127.0.0.1 in a browser
            "https://0127.0.0.1/", // 87.0.0.1
            "https://2130706433/", // 127.0.0.1
            "https://017700000001/",
            "https://0x7f000001/",
            "https://0X7F000001/",
            "https://0/",
            "https://[::1]/",
            "https://[::ffff:127.0.0.1]/",
            "https://localhost/",
            "https://LOCALHOST:8443/",
            "https://localhost./",
            "https://dienst.localhost/",
        )
        // Names stay allowed: with digits, with the final dot, with a top-level domain in its xn-- form.
        listOf(
            "https://1.example.org/",
            "https://10.0.0.1.example.org/",
            "https://fritz.box/",
            "https://doi.org./10.1000/182",
            "https://example.xn--p1ai/",
            "https://xn--80aswg.xn--p1ai/",
            "https://localhost.example.org/",
        ).forEach { assertTrue(isSafeHttpsLink(it), it) }
        assertEquals("10.0.0.1.example.org", linkHost("https://10.0.0.1.example.org/"))
        assertNull(linkHost("https://192.168.178.1/"))
    }

    @Test
    fun `a link without a host is refused`() {
        assertRefused(
            "https://",
            "https:///pfad",
            "https:doi.org/10.1000/182",
            "https:/doi.org/10.1000/182",
            "https://%64oi.org/",
            "https://bücher.example/",
            "https://example.org:port/",
        )
    }

    @Test
    fun `a link of more than 300 characters is refused`() {
        val start = "https://doi.org/"
        val longest = start + "a".repeat(MAX_LINK_LENGTH - start.length)
        assertEquals(300, longest.length)
        assertTrue(isSafeHttpsLink(longest))
        assertRefused(longest + "a")
    }

    @Test
    fun `the host shown next to a link`() {
        assertEquals("doi.org", linkHost("https://doi.org/10.1000/182"))
        assertEquals("www.example.org", linkHost("https://WWW.Example.org/Pfad"))
        assertNull(linkHost("http://doi.org/10.1000/182"))
        assertNull(linkHost("https://doi.org@example.com/"))
    }

    /**
     * The rule for labels, shared by the app (which shows only such labels before a host) and the validator (which warns
     * about any other one): the plain name of a work, after cleaning. The cases of the app are in ArticleSourcesTest.
     */
    @Test
    fun `a label is the plain name of a work`() {
        listOf(
            "Wells 2001", "Feuerbacher & Wynne 2014", "Faragó 2010", "Ziv (2017)", "Volltext", "O’Hara 2019", "O'Hara 2019",
            "Smith-Jones, Ładoń 2020", "Straße 2000", "Hiby et al. 2004", "Hiby et al., 2004", "Riemer et al.", "Feuerbacher & Wynne 2014–2015",
        ).forEach { assertTrue(isWorkName(it), it) }
        listOf(
            "", "doi.org", "Muster 2020 · doi.org", "Probe 2021: Teil 2", "Merkblatt Nr. 199", "Muster et al.org", "Hiby et al.2004",
            "https://doi.org/10.1000/182", "Muster 2020 | doi", "doi\u2024org", "doi\uA4F8org", "doi\u0660org", "doi\uA78Forg", "doi\u2092org",
            "Ζ Ш 東京", "\u05D0 doi \u05D1", "Wells\u00A02001", "Farago\u0301 2010",
        ).forEach { assertFalse(isWorkName(it), it) }
        // Latin by script, not by name: GLAGOLITIC CAPITAL and SMALL LETTER LATINATE MYSLITE are no Latin letters.
        assertFalse(isWorkName("\u2C2E 2001"))
        assertFalse(isWorkName("Wells 2001\u2C5E"))
        // Cleaned first: one line, without control and format characters, composed.
        assertEquals("Ziv 2017", plainLabel(" Ziv\u2029 \u202E2017\n"))
        assertEquals("", plainLabel("\u202E\u2066 \u200B"))
        assertEquals("Wells 2001", plainLabel("Wells\u00A0 2001"))
        assertEquals("Faragó 2010", plainLabel("Farago\u0301 2010"))
        assertTrue(isWorkName(plainLabel("Farago\u0301\u00A02010")))
    }
}
