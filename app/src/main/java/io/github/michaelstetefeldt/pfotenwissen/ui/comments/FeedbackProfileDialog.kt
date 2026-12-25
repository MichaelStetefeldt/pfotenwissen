package io.github.michaelstetefeldt.pfotenwissen.ui.comments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackLevel
import io.github.michaelstetefeldt.pfotenwissen.data.repo.FeedbackProfile

/**
 * Name and experience for feedback, both voluntary. Before the first comment ([onSkip] set) the buttons are
 * "Ohne Angaben weiter" and "Weiter"; in the settings "Abbrechen" and "Speichern". [onSave] gets a clean name.
 */
@Composable
fun FeedbackProfileDialog(
    initial: FeedbackProfile,
    onSave: (FeedbackProfile) -> Unit,
    onDismiss: () -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    val beforeComment = onSkip != null
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var level by rememberSaveable { mutableStateOf(initial.level) }
    AlertDialog(
        onDismissRequest = onDismiss,
        // A tap next to the dialog must not throw away what was typed; "Zurück" still closes it.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(if (beforeComment) "Kurz zu dir" else "Name und Erfahrung") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (beforeComment) {
                        "Magst du deinen Namen und deine Erfahrung mit Hunden angeben? Das hilft, Rückmeldungen einzuordnen. Beides ist freiwillig."
                    } else {
                        "Beides ist freiwillig."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Gilt nur für Rückmeldungen: Name und Erfahrung stehen nur in Kommentaren, die du überträgst.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = FeedbackProfile.fitName(it) },
                    label = { Text("Name (freiwillig)") },
                    supportingText = { Text("Ein Vorname oder Spitzname genügt.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Erfahrung mit Hunden", style = MaterialTheme.typography.labelLarge)
                Column(Modifier.selectableGroup()) {
                    FeedbackLevel.entries.forEach { option ->
                        LevelRow(option, selected = level == option) { level = option }
                    }
                }
                Text(
                    "In einem GitHub-Issue steht dein Name nur, wenn du beim Übertragen das Häkchen dafür setzt. " +
                        "Das Issue selbst erscheint unter deinem GitHub-Konto." +
                        if (beforeComment) " Ändern kannst du alles jederzeit in den Einstellungen." else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(FeedbackProfile(FeedbackProfile.cleanName(name), level)) }) {
                Text(if (beforeComment) "Weiter" else "Speichern")
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip ?: onDismiss) { Text(if (beforeComment) "Ohne Angaben weiter" else "Abbrechen") }
        },
    )
}

@Composable
private fun LevelRow(level: FeedbackLevel, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 8.dp)) {
            Text(level.label, style = MaterialTheme.typography.bodyMedium)
            if (level.explanation.isNotEmpty()) {
                Text(level.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
