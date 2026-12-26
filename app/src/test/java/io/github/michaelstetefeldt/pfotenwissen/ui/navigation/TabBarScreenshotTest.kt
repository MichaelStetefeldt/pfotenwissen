package io.github.michaelstetefeldt.pfotenwissen.ui.navigation

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The tab bar with its six tabs on a narrow phone (320 dp), at the normal font size and with a large system font. Only
 * the bar is in the picture. TabBarTest checks that every label fits.
 * Record only these: ./gradlew :app:recordRoborazziDebug --tests '*.TabBarScreenshotTest'
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w320dp-h711dp-420dpi")
class TabBarScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    /** Like `shot()` in ScreenshotSupport.kt, but the picture holds the bar alone. */
    private fun barShot(name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PfotenwissenTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AppTabBar(currentRoute = Routes.PRACTICE, onSelect = {}, modifier = Modifier.testTag(BAR))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithTag(BAR).captureRoboImage("screenshots/$name.png")
    }

    @Test
    fun narrow() = barShot("33_reiterleiste")

    /** "Schriftgröße" at its largest in the Android settings (200 %). */
    @Test
    @Config(fontScale = 2.0f)
    fun narrowWithLargeFont() = barShot("33_reiterleiste_grosse_schrift")

    private companion object {
        const val BAR = "tab-bar"
    }
}
