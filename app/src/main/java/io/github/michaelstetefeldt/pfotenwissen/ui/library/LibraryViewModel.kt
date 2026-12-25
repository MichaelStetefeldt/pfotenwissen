package io.github.michaelstetefeldt.pfotenwissen.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.michaelstetefeldt.pfotenwissen.AppContainer
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackOffer
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.SourceEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity
import io.github.michaelstetefeldt.pfotenwissen.data.repo.AppUpdate
import io.github.michaelstetefeldt.pfotenwissen.data.repo.ContentRepository
import io.github.michaelstetefeldt.pfotenwissen.data.repo.UpdateState
import io.github.michaelstetefeldt.pfotenwissen.data.repo.resultOf
import io.github.michaelstetefeldt.pfotenwissen.ui.currentTopic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class InstalledPack(val pack: PackEntity, val removable: Boolean)

data class TopicGroup(val topic: TopicEntity, val packs: List<InstalledPack>)

data class LibraryUiState(
    val loading: Boolean = true,
    val groups: List<TopicGroup> = emptyList(),
    val selectedTopic: String? = null,
    val update: UpdateState = UpdateState.Idle,
    val busy: Set<String> = emptySet(),
    val sources: List<SourceEntity> = emptyList(),
    val lastCheck: Long = 0,
    /** A newer app version, as the start page announces it; "Nach Updates suchen" also asks for it. */
    val appUpdate: AppUpdate? = null,
    /** "Täglich nach neuen Inhalten suchen" is on: only then does the app ask for a new app version at all. */
    val checksAppVersion: Boolean = true,
)

class LibraryViewModel(private val c: AppContainer) : ViewModel() {
    private val busy = MutableStateFlow<Set<String>>(emptySet())
    private val _message = MutableStateFlow<String?>(null)

    /** One-shot message for the snackbar. */
    val message: StateFlow<String?> = _message.asStateFlow()

    private val groups = combine(c.content.topics, c.content.packs, c.currentTopic()) { topics, packs, current ->
        val bundled = c.content.bundledPackIds
        val grouped = topics.map { t ->
            TopicGroup(t, packs.filter { it.topicId == t.id }.map { InstalledPack(it, it.id !in bundled) })
        }
        grouped to current?.id
    }

    private val settingsAndApp = combine(c.settings.settings, c.appUpdates.update) { settings, app -> settings to app }

    val state: StateFlow<LibraryUiState> = combine(
        groups,
        c.content.updateState,
        busy,
        c.content.sources,
        settingsAndApp,
    ) { (g, selected), update, b, sources, (settings, app) ->
        LibraryUiState(false, g, selected, update, b, sources, settings.lastUpdateCheck, app, settings.autoUpdateCheck)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun consumeMessage() {
        _message.value = null
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    fun selectTopic(id: String) = c.settings.update { it.copy(selectedTopic = id) }

    fun checkForUpdates() = launchAction("check") {
        // Alongside, without holding up the answer about the content: a new app version shows here (see
        // [LibraryUiState.appUpdate]) and on the start page. The message below is about the content only.
        c.launchAppUpdateCheck()
        val result = c.content.checkForUpdates()
        when {
            result.noSourceEnabled -> "Keine Quelle eingeschaltet – unter „Quellen“ eine aktivieren."
            result.errors.isNotEmpty() && result.offers.isEmpty() -> "Keine Quelle erreichbar. Bist du online?"
            result.errors.isNotEmpty() && result.actionable.isEmpty() -> "Nicht alle Quellen erreichbar – bei den anderen gibt es nichts Neues."
            result.actionable.isEmpty() -> UP_TO_DATE
            else -> null
        }
    }

    /** "Später" on the note about a new app version, as on the start page. */
    fun dismissAppUpdate(version: String) = c.appUpdates.dismiss(version)

    fun install(offer: PackOffer) = launchAction(offer.entry.id) {
        c.content.install(offer).fold(
            onSuccess = { "„$it“ ist jetzt offline verfügbar." },
            onFailure = { "Installation fehlgeschlagen: ${it.message}" },
        )
    }

    fun uninstall(pack: PackEntity) = launchAction(pack.id) {
        resultOf { c.content.uninstall(pack.id) }.fold(
            onSuccess = { "„${pack.title}“ wurde entfernt. Dein Lernfortschritt bleibt gespeichert." },
            onFailure = { it.message },
        )
    }

    fun importFile(uri: Uri) = launchAction("import") {
        resultOf { withContext(Dispatchers.IO) { readLimited(uri) } }
            .fold(
                onSuccess = { bytes ->
                    c.content.importFile(bytes).fold(
                        onSuccess = { "Importiert: $it" },
                        onFailure = { "Import fehlgeschlagen: ${it.message}" },
                    )
                },
                onFailure = { "Datei konnte nicht gelesen werden: ${it.message}" },
            )
    }

    fun addSource(url: String) = launchAction("source") {
        c.content.addSource(url).fold(
            onSuccess = { "Quelle „$it“ hinzugefügt. Tippe auf „Nach Updates suchen“." },
            onFailure = { "Quelle nicht hinzugefügt: ${it.message}" },
        )
    }

    fun removeSource(source: SourceEntity) = launchAction("source") {
        c.content.removeSource(source.url)
        "Quelle entfernt."
    }

    fun setSourceEnabled(source: SourceEntity, enabled: Boolean) = launchAction("source") {
        c.content.setSourceEnabled(source, enabled)
        null
    }

    private fun launchAction(key: String, block: suspend () -> String?) {
        if (key in busy.value) return
        busy.update { it + key }
        viewModelScope.launch {
            try {
                block()?.let { _message.value = it }
            } finally {
                busy.update { it - key }
            }
        }
    }

    private fun readLimited(uri: Uri): ByteArray {
        val input = c.appContext.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Die Datei lässt sich nicht öffnen.")
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                total += n
                if (total > ContentRepository.MAX_PACK_BYTES) throw IllegalStateException("Die Datei ist größer als 10 MB.")
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        }
    }

    companion object {
        /** About the content only: "Nach Updates suchen" also asks for a new app version, which shows on its own. */
        const val UP_TO_DATE = "Alle Inhalte aktuell ✓"
    }
}
