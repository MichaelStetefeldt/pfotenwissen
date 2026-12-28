package io.github.michaelstetefeldt.pfotenwissen.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * A link leaves the app as a link from content: a VIEW intent with CATEGORY_BROWSABLE, for no app in particular.
 * Without any app for it, the link opener still shows "Kein Browser gefunden.". Robolectric only notes the intents.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BrowsableUriHandlerTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun anAddressGoesOutAsABrowsableLink() {
        BrowsableUriHandler(compose.activity).openUri(URL)
        val intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(Uri.parse(URL), intent.data)
        assertEquals(setOf(Intent.CATEGORY_BROWSABLE), intent.categories)
        assertNull(intent.component, "for any app that takes links")
        assertNull(intent.`package`)
    }

    @Test
    fun withoutABrowserTheAddressIsShownInstead() {
        shadowOf(compose.activity.application).checkActivities(true)
        assertFailsWith<IllegalArgumentException> { BrowsableUriHandler(compose.activity).openUri(URL) }

        lateinit var links: LinkOpener
        compose.setContent {
            PfotenwissenTheme {
                CompositionLocalProvider(LocalUriHandler provides BrowsableUriHandler(compose.activity)) { links = rememberLinkOpener() }
            }
        }
        var opened = true
        compose.runOnIdle { opened = links.open(URL) }
        assertFalse(opened)
        compose.onNodeWithText("Kein Browser gefunden.").assertIsDisplayed()
        compose.onNodeWithText(URL).assertIsDisplayed()
    }

    private companion object {
        const val URL = "https://doi.org/10.1000/182"
    }
}
