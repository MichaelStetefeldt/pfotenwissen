package io.github.michaelstetefeldt.pfotenwissen.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The link opener behind sources and the links under "Über": only safe https addresses reach the browser, and without
 * a browser the address can be copied. The browser is a fake: nothing leaves the test.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ExternalLinkTest {

    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()
    private var hasBrowser = true

    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            // Like Android's own handler when no app can open the address.
            if (!hasBrowser) throw IllegalArgumentException("Can't open $uri.")
            opened += uri
        }
    }

    private lateinit var links: LinkOpener

    private val clipboard: ClipboardManager
        get() = ApplicationProvider.getApplicationContext<Context>().getSystemService(ClipboardManager::class.java)

    private fun show() = compose.setContent {
        PfotenwissenTheme {
            CompositionLocalProvider(LocalUriHandler provides browser) { links = rememberLinkOpener() }
        }
    }

    private fun open(url: String): Boolean {
        var result = false
        compose.runOnIdle { result = links.open(url) }
        return result
    }

    private fun assertNoDialog() {
        compose.waitForIdle()
        assertEquals(0, compose.onAllNodes(hasText(NO_BROWSER)).fetchSemanticsNodes().size, "the dialog is shown")
    }

    @Test
    fun aSafeLinkOpensInTheBrowser() {
        show()
        assertTrue(open(URL))
        assertEquals(listOf(URL), opened)
        assertNoDialog()
    }

    @Test
    fun withoutABrowserTheAddressCanBeCopied() {
        hasBrowser = false
        show()
        assertFalse(open(URL))
        compose.onNodeWithText(NO_BROWSER).assertIsDisplayed()
        compose.onNodeWithText(URL).assertIsDisplayed()

        compose.onNodeWithText("Link kopieren").performClick()
        assertEquals(URL, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        assertNoDialog()
        assertTrue(opened.isEmpty())
    }

    @Test
    fun closingCopiesNothing() {
        hasBrowser = false
        clipboard.setPrimaryClip(ClipData.newPlainText("Notiz", "vorher kopiert"))
        show()
        open(URL)
        compose.onNodeWithText("Schließen").performClick()
        assertNoDialog()
        assertEquals("vorher kopiert", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun unsafeAddressesAreNeverOpenedNorOffered() {
        show()
        val unsafe = listOf(
            "http://doi.org/10.1000/1",
            "HTTPS://doi.org/10.1000/1",
            "intent://scan/#Intent;scheme=zxing;package=com.example;end",
            "javascript:alert(1)",
            "market://details?id=com.example",
            "file:///sdcard/Download/x.html",
            "https://doi.org@example.com/",
            "https://@example.com/",
            "https://doi.org/10.1000/ein leerzeichen",
            "https://doi.org/\u202Egro.elpmaxe",
            "https://doi.org/" + "a".repeat(300),
            "https://",
            "",
        )
        for (url in unsafe) assertFalse(open(url), url)
        assertEquals(emptyList<String>(), opened)

        // Without a browser they do not even appear in the dialog to copy.
        hasBrowser = false
        for (url in unsafe) open(url)
        assertNoDialog()
    }

    private companion object {
        const val URL = "https://doi.org/10.1000/182"
        const val NO_BROWSER = "Kein Browser gefunden."
    }
}
