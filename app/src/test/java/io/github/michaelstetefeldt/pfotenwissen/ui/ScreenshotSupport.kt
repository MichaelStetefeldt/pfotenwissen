package io.github.michaelstetefeldt.pfotenwissen.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.speech.RecognizerIntent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme
import org.robolectric.Shadows.shadowOf

/*
 * What screenshot tests share. A screenshot class of its own (with file names of its own) is set up like ScreenshotTest:
 *
 *     @RunWith(AndroidJUnit4::class)
 *     @GraphicsMode(GraphicsMode.Mode.NATIVE)
 *     @Config(sdk = [35], qualifiers = RobolectricDeviceQualifiers.Pixel7)
 *     class PracticeScreenshotTest {
 *         @get:Rule
 *         val compose = createComposeRule()   // androidx.compose.ui.test.junit4.v2
 *
 *         @Test
 *         fun practice() = compose.shot("28_ueben") { PracticeScreen(…, onSettings = noop) }
 *     }
 *
 * Record only its pictures: ./gradlew :app:recordRoborazziDebug --tests '*.PracticeScreenshotTest'
 */

/** For callbacks a screenshot never calls. */
val noop: () -> Unit = {}

/**
 * Renders [content] in the app theme on the background colour, lets the clock run for a second (animations settle) and
 * saves the picture as `app/screenshots/<name>.png`. A dialog has a window of its own: [withDialog] captures the whole
 * screen.
 */
@OptIn(ExperimentalRoborazziApi::class)
fun ComposeContentTestRule.shot(name: String, dark: Boolean = false, withDialog: Boolean = false, content: @Composable () -> Unit) {
    mainClock.autoAdvance = false
    setContent {
        PfotenwissenTheme(darkTheme = dark) {
            Surface(color = MaterialTheme.colorScheme.background) { content() }
        }
    }
    mainClock.advanceTimeBy(1_000)
    if (withDialog) captureScreenRoboImage("screenshots/$name.png") else onRoot().captureRoboImage("screenshots/$name.png")
}

/** Most phones have speech recognition, so the search field shows its microphone. */
fun withSpeechRecognition() {
    val recognizer = ComponentName("com.example.speech", "com.example.speech.RecognizeActivity")
    shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager).apply {
        addActivityIfNotPresent(recognizer)
        addIntentFilterForActivity(recognizer, IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply { addCategory(Intent.CATEGORY_DEFAULT) })
    }
}
