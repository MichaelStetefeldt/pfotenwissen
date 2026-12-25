package io.github.michaelstetefeldt.pfotenwissen.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate

/**
 * A newer app version, on the start page and in the library. Android does not update apps from outside a store by
 * itself: the note links to the download, nothing more. "Später" puts off exactly this version.
 */
@Composable
fun AppUpdateNote(update: AppUpdate, onLater: () -> Unit, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    var noBrowser by rememberSaveable(update.link) { mutableStateOf(false) }
    InfoNote(
        title = "Neue App-Version ${update.version} verfügbar",
        text = "Lade sie herunter und installiere sie über die alte. Dein Fortschritt bleibt erhalten.",
        emoji = "📲",
        modifier = modifier,
        action = {
            NoteButtons {
                OutlinedButton(onClick = {
                    // Opens the release page in the browser. No browser (e.g. a restricted profile) must not crash the app.
                    noBrowser = runCatching { uriHandler.openUri(update.link) }.isFailure
                }) { Text("Herunterladen") }
                TextButton(onClick = onLater) { Text("Später") }
            }
            if (noBrowser) {
                SelectionContainer {
                    Text("Kein Browser gefunden. Adresse: ${update.link}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
    )
}

/** Buttons of a note side by side; with a large font they move to a second line instead of squeezing. */
@Composable
fun NoteButtons(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}
