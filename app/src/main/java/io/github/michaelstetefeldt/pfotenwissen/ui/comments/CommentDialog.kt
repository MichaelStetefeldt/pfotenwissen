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
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.michaelstetefeldt.pfotenwissen.data.repo.CommentRepository

/**
 * Write or edit a comment. [answers] (in the order shown) lets the user say which answer the comment is
 * about - e.g. "I think this one is right as well". Saving keeps it on the device only.
 */
@Composable
fun CommentDialog(
    title: String,
    context: String?,
    onSave: (text: String, answer: Int?) -> Unit,
    onDismiss: () -> Unit,
    answers: List<String> = emptyList(),
    fixedAnswer: String? = null,
    initialText: String = "",
    saveLabel: String = "Speichern",
) {
    var text by rememberSaveable { mutableStateOf(initialText) }
    var answer by rememberSaveable { mutableStateOf<Int?>(null) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    // A tap next to the dialog must not throw away what someone just wrote; "Zurück" asks first.
    val leave = { if (text.isNotBlank() && text != initialText) confirmDiscard = true else onDismiss() }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Entwurf verwerfen?") },
            text = { Text("Was du geschrieben hast, wird nicht gespeichert.") },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Verwerfen") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Weiterschreiben") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = leave,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                context?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4)
                }
                if (answers.isNotEmpty()) {
                    Text("Worauf bezieht er sich?", style = MaterialTheme.typography.labelLarge)
                    Column(Modifier.selectableGroup()) {
                        ChoiceRow("Die Frage allgemein", selected = answer == null) { answer = null }
                        answers.forEachIndexed { i, a -> ChoiceRow("„$a“", selected = answer == i) { answer = i } }
                    }
                }
                fixedAnswer?.let { Text("Zur Antwort: „$it“", style = MaterialTheme.typography.bodySmall) }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(CommentRepository.MAX_TEXT) },
                    label = { Text("Dein Kommentar oder deine Meinung") },
                    // The dialog passes its running text on (see Theme.kt): no hyphens in what someone types, and the
                    // lines above the cursor keep their breaks while typing.
                    textStyle = LocalTextStyle.current.copy(hyphens = Hyphens.None, lineBreak = LineBreak.Simple),
                    minLines = 4,
                    maxLines = 10,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    supportingText = { Text("${text.length} / ${CommentRepository.MAX_TEXT}") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Bleibt auf deinem Handy (und in deiner Android-Sicherung, falls eingeschaltet). Übertragen kannst du ihn später unter „Meine Kommentare“.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim(), answer) }, enabled = text.isNotBlank()) { Text(saveLabel) }
        },
        dismissButton = { TextButton(onClick = leave) { Text("Abbrechen") } },
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
    }
}
