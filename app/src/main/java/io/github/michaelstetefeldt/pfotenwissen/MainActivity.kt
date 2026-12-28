package io.github.michaelstetefeldt.pfotenwissen

import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.michaelstetefeldt.pfotenwissen.ui.LocalAppContainer
import io.github.michaelstetefeldt.pfotenwissen.ui.components.BrowsableUriHandler
import io.github.michaelstetefeldt.pfotenwissen.ui.navigation.AppNavigation
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.PfotenwissenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as PfotenwissenApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            val systemReducedMotion = remember { systemAnimationsOff() }
            // Links from packs (and the other links of the app) open as links from content should: see BrowsableUriHandler.
            val links = remember { BrowsableUriHandler(this@MainActivity) }
            PfotenwissenTheme(reduceMotion = settings.reduceMotion || systemReducedMotion) {
                CompositionLocalProvider(LocalAppContainer provides container, LocalUriHandler provides links) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        ReadyGate(container) { AppNavigation() }
                    }
                }
            }
        }
    }

    /**
     * The manifest keeps the activity alive on configuration changes (see the comment there).
     * The system bar icons were styled for the old light/dark mode, so they are styled again.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge()
    }

    /** "Animationen entfernen" in the Android accessibility settings counts like our own switch. */
    private fun systemAnimationsOff(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}

/** Imports the bundled packs on the very first start (a second or two) before the app is shown. */
@Composable
private fun ReadyGate(container: AppContainer, content: @Composable () -> Unit) {
    var ready by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        container.content.ensureReady()
        ready = true
        container.launchStartupUpdateCheck()
    }
    if (ready) content() else PreparingScreen()
}

/** Shown by [ReadyGate] while the bundled packs are imported. */
@Composable
internal fun PreparingScreen() {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Decoration, as in InfoNote: TalkBack starts with "Pfotenwissen wird vorbereitet", not with "Pfotenabdrücke".
        Text("🐾", style = MaterialTheme.typography.displaySmall, modifier = Modifier.clearAndSetSemantics {})
        Text("Pfotenwissen wird vorbereitet …", style = MaterialTheme.typography.titleMedium)
        CircularProgressIndicator()
    }
}
