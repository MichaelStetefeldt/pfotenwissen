package io.github.michaelstetefeldt.pfotenwissen

import android.content.Intent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import io.github.michaelstetefeldt.pfotenwissen.ui.practice.PracticeFixtures
import kotlinx.coroutines.cancel
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * MainActivity gives every screen the BrowsableUriHandler: a link in the app, here the project under "Über", leaves it
 * as a link from content, with CATEGORY_BROWSABLE. The app runs offline with a test pack; Robolectric only notes the
 * intent.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class MainActivityLinksTest {

    private lateinit var app: AppContainer

    /** Before the activity starts: the app with a test pack and without network. */
    @get:Rule(order = 0)
    val offline = object : ExternalResource() {
        override fun before() {
            val application = ApplicationProvider.getApplicationContext<PfotenwissenApp>()
            app = PracticeFixtures.app(application)
            application.replaceContainer(app)
        }

        override fun after() {
            app.appScope.cancel()
            app.database.close()
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun aLinkInTheAppGoesOutAsABrowsableLink() {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasContentDescription("Einstellungen")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        compose.onNodeWithText("Projekt auf GitHub öffnen").performScrollTo().performClick()

        val intent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(BuildConfig.PROJECT_URL, intent.dataString)
        assertEquals(setOf(Intent.CATEGORY_BROWSABLE), intent.categories)
    }
}
