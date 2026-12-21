package io.github.michaelstetefeldt.pfotenwissen.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.BuildConfig
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppSettings
import io.github.michaelstetefeldt.pfotenwissen.data.repo.InterludeMode
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ConfirmDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = c.settings.settings

    private val _resetDone = MutableStateFlow(false)
    val resetDone: StateFlow<Boolean> = _resetDone.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) = c.settings.update(transform)

    fun resetProgress() {
        viewModelScope.launch {
            c.quiz.resetProgress()
            c.settings.update { it.copy(roundsSinceInterlude = 0, lastGameId = null) }
            _resetDone.value = true
        }
    }
}

@Composable
fun SettingsRoute(onBack: () -> Unit) {
    val vm = appViewModel { SettingsViewModel(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val resetDone by vm.resetDone.collectAsStateWithLifecycle()
    SettingsScreen(settings, resetDone, vm::update, vm::resetProgress, onBack)
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    resetDone: Boolean,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    Scaffold(topBar = { AppTopBar("Einstellungen", onBack = onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle("Lernen")
            Text("Fragen pro Runde", style = MaterialTheme.typography.bodyLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AppSettings.ROUND_SIZES.forEachIndexed { i, size ->
                    SegmentedButton(
                        selected = settings.roundSize == size,
                        onClick = { onChange { it.copy(roundSize = size) } },
                        shape = SegmentedButtonDefaults.itemShape(i, AppSettings.ROUND_SIZES.size),
                    ) { Text("$size") }
                }
            }
            Text(
                "Kurze Runden halten die Konzentration – lieber öfter 5 Fragen als selten 20.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Wochenziel", style = MaterialTheme.typography.bodyLarge)
                    Text("${settings.weeklyGoalDays} von 7 Tagen", style = MaterialTheme.typography.bodySmall)
                }
                IconButton(
                    onClick = { onChange { it.copy(weeklyGoalDays = (it.weeklyGoalDays - 1).coerceAtLeast(MIN_GOAL)) } },
                    enabled = settings.weeklyGoalDays > MIN_GOAL,
                ) { Icon(Icons.Rounded.Remove, contentDescription = "Wochenziel verringern") }
                Text("${settings.weeklyGoalDays}", style = MaterialTheme.typography.titleLarge)
                IconButton(
                    onClick = { onChange { it.copy(weeklyGoalDays = (it.weeklyGoalDays + 1).coerceAtMost(MAX_GOAL)) } },
                    enabled = settings.weeklyGoalDays < MAX_GOAL,
                ) { Icon(Icons.Rounded.Add, contentDescription = "Wochenziel erhöhen") }
            }
            Text(
                "Ein Tag zählt ab 5 beantworteten Fragen oder einem Spiel.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("Pausen-Spiele")
            Column(Modifier.selectableGroup()) {
                listOf(
                    InterludeMode.EVERY_ROUND to "Nach jeder Runde anbieten",
                    InterludeMode.EVERY_SECOND_ROUND to "Nach jeder zweiten Runde anbieten",
                    InterludeMode.NEVER to "Nie anbieten",
                ).forEach { (mode, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = settings.interlude == mode,
                                onClick = { onChange { it.copy(interlude = mode) } },
                                role = Role.RadioButton,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.interlude == mode, onClick = null)
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
            Text(
                "Das Angebot ist immer freiwillig – ein Tipp auf „Nein danke“ genügt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("Bedienung")
            SwitchRow(
                title = "Vibration in Spielen",
                subtitle = "Kurzes Feedback bei richtig und falsch. Manche finden das motivierend, andere ablenkend.",
                checked = settings.haptics,
                onChange = { v -> onChange { it.copy(haptics = v) } },
            )
            SwitchRow(
                title = "Bewegungen reduzieren",
                subtitle = "Weniger Animationen. Bewegte Spiele zeigen stattdessen einen Zeitbalken.",
                checked = settings.reduceMotion,
                onChange = { v -> onChange { it.copy(reduceMotion = v) } },
            )

            SectionTitle("Inhalte")
            SwitchRow(
                title = "Täglich nach neuen Inhalten suchen",
                subtitle = "Lädt nur die kleine Paketliste. Was installiert wird, entscheidest du in der Bibliothek.",
                checked = settings.autoUpdateCheck,
                onChange = { v -> onChange { it.copy(autoUpdateCheck = v) } },
            )

            SectionTitle("Daten")
            OutlinedButton(onClick = { confirmReset = true }) { Text("Lernfortschritt zurücksetzen") }
            if (resetDone) Text("Fortschritt wurde zurückgesetzt.", style = MaterialTheme.typography.bodySmall)
            Text(
                "Deine Daten bleiben auf deinem Gerät – und in deiner Android-Sicherung, falls du sie eingeschaltet hast " +
                    "(so zieht dein Fortschritt mit aufs nächste Handy). Die App selbst sendet nichts und braucht kein Konto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionTitle("Über")
            Text("Pfotenwissen ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Die Fragen folgen dem aktuellen Stand belohnungsbasierten, gewaltfreien Trainings. " +
                    "Sie ersetzen keinen tierärztlichen Rat und keine Verhaltensberatung – bei Schmerzen, Angst oder Aggression bitte Fachleute fragen.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Wie die Inhalte entstanden sind: KI-gestützt nach einer festen fachlichen Vorgabe geschrieben und in " +
                    "mehreren unabhängigen Durchgängen geprüft – von einer Fachperson aber noch nicht. Fehler entdeckt? " +
                    "Melde ihn gern auf GitHub, mit der Frage-ID, die unter jeder Erklärung steht.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Lizenzen: Programmcode MIT, Fragen und Erklärungen CC BY-SA 4.0. " +
                    "Verwendete Bibliotheken (AndroidX, Kotlin) stehen unter der Apache-Lizenz 2.0.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            var linkFailed by remember { mutableStateOf(false) }
            TextButton(onClick = {
                // No browser (e.g. a restricted profile) must not crash the app.
                linkFailed = runCatching { uriHandler.openUri(BuildConfig.PROJECT_URL) }.isFailure
            }) { Text("Projekt auf GitHub öffnen") }
            if (linkFailed) {
                SelectionContainer {
                    Text("Kein Browser gefunden. Adresse: ${BuildConfig.PROJECT_URL}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Fortschritt zurücksetzen?",
            text = "Gelöscht werden: Antworten, Fehlertraining, Wochenziel-Verlauf und Spiel-Bestwerte. Die Fragen bleiben installiert.",
            confirmLabel = "Zurücksetzen",
            onConfirm = {
                onReset()
                confirmReset = false
            },
            onDismiss = { confirmReset = false },
        )
    }
}

private const val MIN_GOAL = 1
private const val MAX_GOAL = 7

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, onValueChange = onChange, role = Role.Switch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
