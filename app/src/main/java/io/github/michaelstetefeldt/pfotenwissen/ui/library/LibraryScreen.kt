package io.github.michaelstetefeldt.pfotenwissen.ui.library

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackOffer
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.SourceEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import io.github.michaelstetefeldt.pfotenwissen.ui.appViewModel
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppTopBar
import io.github.michaelstetefeldt.pfotenwissen.ui.components.AppUpdateNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.ConfirmDialog
import io.github.michaelstetefeldt.pfotenwissen.ui.components.InfoNote
import io.github.michaelstetefeldt.pfotenwissen.ui.components.LoadingBox
import io.github.michaelstetefeldt.pfotenwissen.ui.components.SectionTitle
import io.github.michaelstetefeldt.pfotenwissen.ui.theme.LocalFeedbackColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LibraryRoute(onSettings: () -> Unit) {
    val vm = appViewModel { LibraryViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.importFile(uri)
    }
    LibraryScreen(
        state = state,
        message = message,
        onMessageShown = vm::consumeMessage,
        onCheck = vm::checkForUpdates,
        onInstall = vm::install,
        onUninstall = vm::uninstall,
        onImportFile = {
            try {
                picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            } catch (_: ActivityNotFoundException) {
                vm.showMessage("Auf diesem Gerät gibt es keine Dateiauswahl.")
            }
        },
        onSelectTopic = vm::selectTopic,
        onAddSource = vm::addSource,
        onRemoveSource = vm::removeSource,
        onToggleSource = vm::setSourceEnabled,
        onSettings = onSettings,
        onDismissAppUpdate = vm::dismissAppUpdate,
    )
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    message: String?,
    onMessageShown: () -> Unit,
    onCheck: () -> Unit,
    onInstall: (PackOffer) -> Unit,
    onUninstall: (PackEntity) -> Unit,
    onImportFile: () -> Unit,
    onSelectTopic: (String) -> Unit,
    onAddSource: (String) -> Unit,
    onRemoveSource: (SourceEntity) -> Unit,
    onToggleSource: (SourceEntity, Boolean) -> Unit,
    onSettings: () -> Unit,
    /** "Später" on the note about a new app version: the version that is put off. */
    onDismissAppUpdate: (String) -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            onMessageShown()
        }
    }
    var confirmRemove by remember { mutableStateOf<PackEntity?>(null) }
    var addSourceOpen by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AppTopBar("Bibliothek", actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Einstellungen") }
            })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state.loading) {
            LoadingBox(Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(
            // Full padding: in landscape a side navigation bar arrives as start/end padding.
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("Installiert – offline verfügbar") }
            if (state.groups.isEmpty()) {
                item { Text("Noch nichts installiert.", style = MaterialTheme.typography.bodyMedium) }
            }
            items(state.groups, key = { it.topic.id }) { group ->
                TopicCard(group, selected = group.topic.id == state.selectedTopic, busy = state.busy, onSelect = { onSelectTopic(group.topic.id) }, onRemove = { confirmRemove = it })
            }

            item { SectionTitle("Neue Inhalte und Updates") }
            item { UpdateSection(state, onCheck, onInstall, onDismissAppUpdate) }

            item { SectionTitle("Paket aus Datei") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Du hast eine Paketdatei (.json) bekommen? Sie wird vor dem Import vollständig geprüft.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = onImportFile, enabled = "import" !in state.busy) {
                        Text(if ("import" in state.busy) "Wird importiert …" else "Datei auswählen …")
                    }
                }
            }

            item { SectionTitle("Quellen") }
            items(state.sources, key = { it.url }) { source ->
                SourceRow(source, enabled = "source" !in state.busy, onToggle = { onToggleSource(source, it) }, onRemove = { onRemoveSource(source) })
            }
            item {
                OutlinedButton(onClick = { addSourceOpen = true }) { Text("Quelle hinzufügen") }
            }
            item {
                InfoNote(
                    "Eine Quelle ist eine Liste von Fragenpaketen (index.json) im Internet, nur über https. " +
                        "Jedes Paket wird vor der Installation geprüft: Prüfsumme, Format und Inhalt. " +
                        "Danach funktioniert alles ohne Internet.",
                    emoji = "🔒",
                )
            }
        }
    }

    confirmRemove?.let { pack ->
        ConfirmDialog(
            title = "Paket entfernen?",
            text = "„${pack.title}“ wird gelöscht. Dein Lernfortschritt zu diesen Fragen bleibt gespeichert, falls du es später wieder lädst.",
            confirmLabel = "Entfernen",
            onConfirm = {
                onUninstall(pack)
                confirmRemove = null
            },
            onDismiss = { confirmRemove = null },
        )
    }
    if (addSourceOpen) {
        AddSourceDialog(onAdd = { onAddSource(it); addSourceOpen = false }, onDismiss = { addSourceOpen = false })
    }
}

@Composable
private fun TopicCard(
    group: TopicGroup,
    selected: Boolean,
    busy: Set<String>,
    onSelect: () -> Unit,
    onRemove: (PackEntity) -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The whole row is the radio button, so the topic name is part of it (and TalkBack reads it).
            Row(
                Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${group.topic.icon} ${group.topic.title}", style = MaterialTheme.typography.titleMedium)
                    Text(if (selected) "Aktives Thema" else "Antippen, um es zu lernen", style = MaterialTheme.typography.labelMedium)
                }
            }
            group.packs.forEach { installed ->
                val pack = installed.pack
                Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(pack.title, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Version ${pack.version} · ${pack.questionCount} Fragen · ${pack.gameItemCount} Spielinhalte" +
                                (if (pack.articleCount > 0) " · ${pack.articleCount} Artikel" else "") + exerciseCountLabel(pack.exerciseCount) +
                                " · ${originLabel(pack.origin)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (installed.removable) {
                        IconButton(onClick = { onRemove(pack) }, enabled = pack.id !in busy) {
                            Icon(Icons.Rounded.Delete, contentDescription = "„${pack.title}“ entfernen")
                        }
                    }
                }
            }
        }
    }
}

/** " · 12 Übungen" for a pack with exercises, nothing for one without. */
internal fun exerciseCountLabel(count: Int): String = when {
    count <= 0 -> ""
    count == 1 -> " · 1 Übung"
    else -> " · $count Übungen"
}

private fun originLabel(origin: PackOrigin) = when (origin) {
    PackOrigin.BUNDLED -> "mitgeliefert"
    PackOrigin.DOWNLOAD -> "heruntergeladen"
    PackOrigin.FILE -> "aus Datei"
}

@Composable
private fun UpdateSection(state: LibraryUiState, onCheck: () -> Unit, onInstall: (PackOffer) -> Unit, onDismissAppUpdate: (String) -> Unit) {
    val feedback = LocalFeedbackColors.current
    val update = state.update
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onCheck, enabled = update !is UpdateState.Checking) {
                if (update is UpdateState.Checking) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                }
                Text(if (update is UpdateState.Checking) "Suche …" else "Nach Updates suchen")
            }
        }
        if (state.lastCheck > 0) {
            Text("Zuletzt gesucht: ${formatTime(state.lastCheck)}", style = MaterialTheme.typography.bodySmall)
        }
        if (update is UpdateState.Done) {
            if (update.noSourceEnabled) {
                Text("Keine Quelle eingeschaltet – unten unter „Quellen“ eine aktivieren.", style = MaterialTheme.typography.bodyMedium)
            }
            update.errors.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = feedback.almost) }
            val actionable = update.actionable
            if (actionable.isEmpty() && update.offers.isNotEmpty() && update.errors.isEmpty()) {
                Text(LibraryViewModel.UP_TO_DATE, style = MaterialTheme.typography.bodyMedium, color = feedback.good)
            }
            // Offers from added sources say where they come from; the official source needs no label.
            val sources = state.sources.associateBy { it.url }
            actionable.forEach { offer ->
                val from = sources[offer.sourceUrl]?.takeIf { !it.builtIn }?.name
                OfferCard(offer, from, busy = offer.entry.id in state.busy, onInstall = { onInstall(offer) })
            }
            update.offers.filter { it.status == PackStatus.INCOMPATIBLE }.forEach { offer ->
                Text(
                    "„${offer.entry.title}“ braucht eine neuere App-Version.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!state.checksAppVersion) {
                Text(
                    "Nach einer neuen App-Version fragt die App nur, solange „Täglich nach neuen Inhalten suchen“ eingeschaltet ist.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.appUpdate?.let { app -> AppUpdateNote(app, onLater = { onDismissAppUpdate(app.version) }) }
    }
}

/** What an offer in the library brings: a pack that is not there yet, a newer version, or the rest of the same one. */
internal enum class OfferKind { NEW, UPDATE, COMPLETION }

/**
 * [OfferKind.COMPLETION]: the installed version again, with what an older app left out of its copy (articles in the
 * first beta; exercises, synonyms and source links before 0.12), as [PackOffer.completesInstalled] says, which the start
 * page goes by as well. There is no step from one version to another to show.
 */
internal fun offerKind(offer: PackOffer): OfferKind = when {
    offer.completesInstalled -> OfferKind.COMPLETION
    offer.status == PackStatus.UPDATE_AVAILABLE -> OfferKind.UPDATE
    else -> OfferKind.NEW
}

@Composable
private fun OfferCard(offer: PackOffer, sourceName: String?, busy: Boolean, onInstall: () -> Unit) {
    val entry = offer.entry
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(entry.title, style = MaterialTheme.typography.titleMedium)
            if (entry.description.isNotBlank()) Text(entry.description, style = MaterialTheme.typography.bodyMedium)
            val size = entry.size?.let { " · ${(it + 1023) / 1024} KB" }.orEmpty()
            val kind = offerKind(offer)
            val status = when (kind) {
                OfferKind.NEW -> "Neu · Version ${entry.version}"
                OfferKind.UPDATE -> "Update: Version ${offer.installedVersion} → ${entry.version}"
                OfferKind.COMPLETION -> "Ergänzung zu Version ${entry.version}"
            }
            val articles = if (entry.articles > 0) " · ${entry.articles} Artikel" else ""
            Text("$status · ${entry.questions} Fragen · ${entry.gameItems} Spielinhalte$articles${exerciseCountLabel(entry.exercises)}$size", style = MaterialTheme.typography.bodySmall)
            if (sourceName != null) Text("Aus der Quelle „$sourceName“", style = MaterialTheme.typography.bodySmall)
            Button(onClick = onInstall, enabled = !busy) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                    Text("Lädt …")
                } else {
                    Text(
                        when (kind) {
                            OfferKind.NEW -> "Laden"
                            OfferKind.UPDATE -> "Aktualisieren"
                            OfferKind.COMPLETION -> "Ergänzen"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceRow(source: SourceEntity, enabled: Boolean, onToggle: (Boolean) -> Unit, onRemove: () -> Unit) {
    val feedback = LocalFeedbackColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Switch and text form one control, so the source name is read together with the switch.
        Row(
            Modifier.weight(1f).toggleable(value = source.enabled, enabled = enabled, role = Role.Switch, onValueChange = onToggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Switch(checked = source.enabled, onCheckedChange = null, enabled = enabled)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(source.name, style = MaterialTheme.typography.bodyLarge)
                if (source.builtIn) {
                    Text(
                        "Standardquelle – lässt sich abschalten, nicht löschen",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(source.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                source.lastError?.let { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = feedback.almost) }
            }
        }
        if (!source.builtIn) {
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(Icons.Rounded.Delete, contentDescription = "Quelle „${source.name}“ entfernen")
            }
        }
    }
}

@Composable
private fun AddSourceDialog(onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("https://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quelle hinzufügen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Adresse einer index.json, z. B. aus einem eigenen GitHub-Repository.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    singleLine = true,
                    label = { Text("https://…/index.json") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(url) }, enabled = url.startsWith("https://") && url.length > 12) { Text("Hinzufügen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")

private fun formatTime(epochMs: Long): String = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(TIME_FORMAT)
