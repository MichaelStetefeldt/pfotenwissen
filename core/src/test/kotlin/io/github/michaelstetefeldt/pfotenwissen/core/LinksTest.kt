package io.github.michaelstetefeldt.pfotenwissen.core

import io.github.michaelstetefeldt.pfotenwissen.core.content.MAX_LINK_LENGTH
import io.github.michaelstetefeldt.pfotenwissen.core.content.isSafeHttpsLink
import io.github.michaelstetefeldt.pfotenwissen.core.content.linkHost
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
}
