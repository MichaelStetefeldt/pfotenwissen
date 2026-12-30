package io.github.michaelstetefeldt.pfotenwissen.ui.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.BuildConfig
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppSettings
import io.github.michaelstetefeldt.pfotenwissen.data.repo.InterludeMode
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.comments.FeedbackProfileDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ConfirmDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import io.github.michaelstetefeldt.pfotenwissen.ui.components.rememberLinkOpener
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = c.settings.settings

    /** Comments not yet handed over (shown next to "Meine Kommentare"). */
    val unsentComments: StateFlow<Int> = c.comments.observeUnsentCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _resetDone = MutableStateFlow(false)
    val resetDone: StateFlow<Boolean> = _resetDone.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) = c.settings.update(transform)

    fun resetProgress() {
        viewModelScope.launch {
            // To the end, even if the settings are left right away.
            withContext(NonCancellable) {
                c.quiz.resetProgress()
                c.relax.clear()
                c.settings.update { it.copy(roundsSinceInterlude = 0, lastGameId = null) }
            }
            _resetDone.value = true
        }
    }
}

/** [onLibrary]: only if set, "Inhalte" has a row leading to the library. */
@Composable
fun SettingsRoute(onBack: () -> Unit, onComments: () -> Unit, onLicenses: () -> Unit, onLibrary: (() -> Unit)? = null) {
    val vm = appViewModel { SettingsViewModel(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val resetDone by vm.resetDone.collectAsStateWithLifecycle()
    val unsent by vm.unsentComments.collectAsStateWithLifecycle()
    SettingsScreen(settings, resetDone, vm::update, vm::resetProgress, onBack, onComments, unsent, onLibrary, onLicenses)
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    resetDone: Boolean,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    onComments: () -> Unit = {},
    unsentComments: Int = 0,
    onLibrary: (() -> Unit)? = null,
    onLicenses: () -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
) {
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var editingProfile by rememberSaveable { mutableStateOf(false) }
    Scaffold(topBar = { AppTopBar("Einstellungen", onBack = onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(scrollState).padding(16.dp),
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
                "Ein Tag zählt ab 5 beantworteten Fragen oder einem Lernspiel.",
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
                subtitle = "Kurzes Feedback, etwa bei richtig und falsch. Manche finden das motivierend, andere ablenkend.",
                checked = settings.haptics,
                onChange = { v -> onChange { it.copy(haptics = v) } },
            )
            SwitchRow(
                title = "Bewegungen reduzieren",
                subtitle = "Weniger Animationen. Bewegte Lernspiele zeigen stattdessen einen Zeitbalken.",
                checked = settings.reduceMotion,
                onChange = { v -> onChange { it.copy(reduceMotion = v) } },
            )

            SectionTitle("Inhalte")
            if (onLibrary != null) {
                ClickRow(
                    title = "Bibliothek: Inhalte und Quellen",
                    subtitle = null,
                    onClick = onLibrary,
                    icon = Icons.AutoMirrored.Rounded.NavigateNext,
                    clickLabel = "Öffnen",
                )
            }
            SwitchRow(
                title = "Täglich nach neuen Inhalten suchen",
                subtitle = "Lädt nur die kleine Paketliste und fragt bei GitHub nach einer neuen App-Version. Installiert wird nur, was du antippst.",
                checked = settings.autoUpdateCheck,
                onChange = { v -> onChange { it.copy(autoUpdateCheck = v) } },
            )
            SwitchRow(
                title = "Quellen als Links",
                subtitle = "Quellen unter Artikeln, Fragen und Übungen öffnen sich beim Antippen im Browser, meist bei doi.org oder auf " +
                    "amtlichen Seiten. Ausgeschaltet geht die App dafür nie ins Internet.",
                checked = settings.sourceLinks,
                onChange = { v -> onChange { it.copy(sourceLinks = v) } },
            )

            SectionTitle("Kommentare und Rückmeldung")
            OutlinedButton(onClick = onComments) {
                Text(if (unsentComments > 0) "Meine Kommentare ($unsentComments noch nicht übertragen)" else "Meine Kommentare")
            }
            Text(
                "Kommentare zu Fragen, Artikeln, Übungen und zur App bleiben auf deinem Handy (und in deiner Android-Sicherung, falls eingeschaltet), " +
                    "bis du sie selbst überträgst – als GitHub-Issue oder über „Teilen“, zum Beispiel per E-Mail.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ClickRow(
                title = "Name und Erfahrung für Rückmeldungen",
                subtitle = settings.feedbackProfile.summary,
                onClick = { editingProfile = true },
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

            AboutSection(onLicenses)
        }
    }
    if (editingProfile) {
        FeedbackProfileDialog(
            initial = settings.feedbackProfile,
            onSave = { profile ->
                onChange { it.withFeedbackProfile(profile) }
                editingProfile = false
            },
            onDismiss = { editingProfile = false },
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Fortschritt zurücksetzen?",
            text = "Gelöscht werden: Antworten, Fehlertraining, Wochenziel-Verlauf, Spielergebnisse, angefangene Spiele, die " +
                "Gelesen-Häkchen der Artikel und die abgehakten Übungsschritte. Die Inhalte bleiben installiert, deine Kommentare bleiben erhalten.",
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

/**
 * "Über", the last section: version, how the content treats training approaches and how it came about, the trainer's
 * credit (see [SHOW_TRAINER_CREDIT]), licences (the full texts behind [onLicenses]) and the project. [showTrainerCredit]
 * is there for tests.
 */
@Composable
internal fun AboutSection(onLicenses: () -> Unit, showTrainerCredit: Boolean = SHOW_TRAINER_CREDIT) {
    val links = rememberLinkOpener()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Über")
        Text("Pfotenwissen ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
        Text(ABOUT_APPROACHES, style = MaterialTheme.typography.bodySmall)
        Text(ABOUT_ORIGIN, style = MaterialTheme.typography.bodySmall)
        if (showTrainerCredit) {
            Text(TRAINER_CREDIT, style = MaterialTheme.typography.bodyMedium)
            Text(TRAINER_NOTE, style = MaterialTheme.typography.bodySmall)
            TextButton(
                onClick = { links.open(TRAINER_URL) },
                modifier = Modifier.semantics { contentDescription = TRAINER_WEBSITE_DESCRIPTION },
            ) { Text(TRAINER_WEBSITE) }
        }
        Text(ABOUT_LICENSES, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onLicenses) { Text(ABOUT_LICENSE_TEXTS) }
        TextButton(onClick = { links.open(BuildConfig.PROJECT_URL) }) { Text("Projekt auf GitHub öffnen") }
    }
}

@Composable
private fun ClickRow(
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    icon: ImageVector = Icons.Rounded.Edit,
    clickLabel: String = "Ändern",
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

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
