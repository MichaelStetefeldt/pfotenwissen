package io.github.michaelstetefeldt.pfotenwissen.ui.components

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.github.michaelstetefeldt.pfotenwissen.core.content.ArticleSection

/*
 * Text blocks of the reading pages (articles, later exercises), so that they look the same everywhere.
 */

/** A section of an article: heading, text, points. */
@Composable
fun Section(section: ArticleSection, modifier: Modifier = Modifier) = Section(section.heading, section.text, modifier, section.points)

/** A section with [title] (a heading for TalkBack), [text] and [points]. */
@Composable
fun Section(title: String, text: String, modifier: Modifier = Modifier, points: List<String> = emptyList()) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text(text, style = MaterialTheme.typography.bodyLarge)
        points.forEach { Bullet(it, style = MaterialTheme.typography.bodyLarge) }
    }
}

/** One point of a list. */
@Composable
fun Bullet(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge) {
    // One TalkBack stop per point; the dot itself is decoration.
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text("•", style = style, modifier = Modifier.padding(end = 8.dp).clearAndSetSemantics {})
        Text(text, style = style, modifier = Modifier.weight(1f))
    }
}

/**
 * Reading aloud does not work right now: [message] says why (no German voice, no speech engine). "Zu den Einstellungen"
 * leads there, see [openSpeechSettings].
 */
@Composable
fun ReaderUnavailableDialog(message: String, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Vorlesen geht gerade nicht") },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onOpenSettings()
            }) { Text("Zu den Einstellungen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

/** The text-to-speech settings of the device. */
fun openSpeechSettings(context: Context) {
    // Not every device has this screen; then the general settings are the best we can do.
    val tts = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(tts) }
        .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
