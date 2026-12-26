package io.github.michaelstetefeldt.pfotenwissen.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.core.content.isSafeHttpsLink

/**
 * Opens web addresses in the browser: the sources (with "Quellen als Links") and the links under "Über". Packs can come
 * from foreign sources, so every address is checked once more right before it is opened ([isSafeHttpsLink]); any other
 * address is never opened. Without a browser (for example in a restricted profile) a dialog shows the address to select
 * or copy instead.
 */
@Stable
class LinkOpener internal constructor(
    private val uriHandler: State<UriHandler>,
    private val noBrowser: MutableState<String?>,
) {
    /** Opens [url]; false if it is no safe https link or no browser took it (then the dialog shows the address). */
    fun open(url: String): Boolean {
        if (!isSafeHttpsLink(url)) return false
        // Android's handler throws when no app can open the address: that must not crash the app.
        val opened = runCatching { uriHandler.value.openUri(url) }.isSuccess
        if (!opened) noBrowser.value = url
        return opened
    }
}

/** A [LinkOpener] for this screen; it also shows its dialog "Kein Browser gefunden." when needed. */
@Composable
fun rememberLinkOpener(): LinkOpener {
    val uriHandler = rememberUpdatedState(LocalUriHandler.current)
    val noBrowser = rememberSaveable { mutableStateOf<String?>(null) }
    noBrowser.value?.let { url -> NoBrowserDialog(url, onDismiss = { noBrowser.value = null }) }
    return remember(uriHandler, noBrowser) { LinkOpener(uriHandler, noBrowser) }
}

@Composable
private fun NoBrowserDialog(url: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kein Browser gefunden.")
                // Selectable as well: a part of it can be copied, too.
                SelectionContainer { Text(url, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // If even the clipboard fails, the address stays on screen to select.
                if (copyLink(context, url)) onDismiss()
            }) { Text("Link kopieren") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
    )
}

/** Puts [url] on the clipboard. From Android 13 the system confirms that itself; before, a short note does. */
private fun copyLink(context: Context, url: String): Boolean {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
    val copied = runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("Link", url)) }.isSuccess
    if (copied && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "Link kopiert", Toast.LENGTH_SHORT).show()
    }
    return copied
}
