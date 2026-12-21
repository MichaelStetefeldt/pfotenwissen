package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackOffer
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.UpdatePlanner
import io.github.michaelstetefeldt.pfotenwissen.core.content.sha256Hex
import io.github.michaelstetefeldt.pfotenwissen.data.content.BundledAssets
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentFetcher
import io.github.michaelstetefeldt.pfotenwissen.data.content.ContentImporter
import io.github.michaelstetefeldt.pfotenwissen.data.db.AppDatabase
import io.github.michaelstetefeldt.pfotenwissen.data.db.CategoryEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.PackOrigin
import io.github.michaelstetefeldt.pfotenwissen.data.db.SourceEntity
import io.github.michaelstetefeldt.pfotenwissen.data.db.TopicEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Done(val offers: List<PackOffer>, val errors: List<String>, val checkedAt: Long) : UpdateState {
        val actionable: List<PackOffer> get() = offers.filter { it.status == PackStatus.NEW || it.status == PackStatus.UPDATE_AVAILABLE }
    }
}

/**
 * Everything about content: bundled packs, online sources, downloads, file imports.
 * Downloaded packs are checked (checksum, format, validation) before they reach the database.
 */
class ContentRepository(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val fetcher: ContentFetcher,
    private val bundled: BundledAssets,
    private val defaultIndexUrl: String,
    private val appVersionCode: Int,
    private val clock: AppClock,
) {
    private val importer = ContentImporter(db)
    private val mutex = Mutex()
    private val content = db.contentDao()

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    val packs: Flow<List<PackEntity>> = content.observePacks()
    val topics: Flow<List<TopicEntity>> = content.observeTopics()
    val sources: Flow<List<SourceEntity>> = content.observeSources()

    fun categoriesOf(topicId: String): Flow<List<CategoryEntity>> = content.observeCategories(topicId)

    /** Pack ids shipped in the APK. Those cannot be removed (they are the offline basis). */
    val bundledPackIds: Set<String> by lazy { bundled.packFiles().map { it.removeSuffix(".json") }.toSet() }

    /** Called at every start: default source and bundled packs. Cheap when nothing changed. */
    suspend fun ensureReady() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (content.source(defaultIndexUrl) == null) {
                content.upsertSource(SourceEntity(defaultIndexUrl, "Pfotenwissen (offiziell)", enabled = true, builtIn = true, lastChecked = null, lastError = null))
            }
            val alreadyChecked = settings.current.bundledCheckedVersion == appVersionCode && db.questionDao().count() > 0
            if (!alreadyChecked) {
                importBundled()
                settings.update { it.copy(bundledCheckedVersion = appVersionCode) }
            }
        }
    }

    private suspend fun importBundled() {
        for (file in bundled.packFiles()) {
            val pack = runCatching { ContentJson.parsePack(bundled.read(file).decodeToString()) }.getOrNull() ?: continue
            if (!PackValidator.validate(pack).isValid) continue
            val installed = content.pack(pack.id)
            if (installed == null || installed.version < pack.version) {
                importer.import(pack, PackOrigin.BUNDLED, sourceUrl = null, now = clock.now())
            }
        }
    }

    /** Fetches the index of every enabled source and compares it with the installed packs. */
    suspend fun checkForUpdates(): UpdateState.Done = withContext(Dispatchers.IO) {
        _updateState.value = UpdateState.Checking
        val now = clock.now()
        val installed = content.packs().associate { it.id to it.version }
        val offers = mutableListOf<PackOffer>()
        val errors = mutableListOf<String>()
        for (source in content.sources().filter { it.enabled }) {
            try {
                val bytes = fetcher.fetch(source.url, MAX_INDEX_BYTES)
                val index = ContentJson.parseIndex(bytes.decodeToString())
                offers += UpdatePlanner.plan(source.url, index, installed)
                content.upsertSource(source.copy(name = index.name.ifBlank { source.name }, lastChecked = now, lastError = null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                errors += "${source.name}: $message"
                content.upsertSource(source.copy(lastChecked = now, lastError = message))
            }
        }
        settings.update { it.copy(lastUpdateCheck = now) }
        UpdateState.Done(UpdatePlanner.merge(offers), errors, now).also { _updateState.value = it }
    }

    /** Silent daily check at start (only if the user allows it). */
    suspend fun autoCheckIfDue() {
        val s = settings.current
        if (!s.autoUpdateCheck) return
        if (clock.now() - s.lastUpdateCheck < DAY_MS) return
        try {
            checkForUpdates()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Silent: the library screen shows source errors on the next manual check.
        }
    }

    suspend fun install(offer: PackOffer): Result<String> = withContext(Dispatchers.IO) {
        resultOf {
            val bytes = fetcher.fetch(offer.packUrl, MAX_PACK_BYTES)
            offer.entry.sha256?.let { expected ->
                if (!sha256Hex(bytes).equals(expected, ignoreCase = true)) {
                    throw IllegalStateException("Prüfsumme stimmt nicht – der Download ist beschädigt oder wurde verändert.")
                }
            }
            val pack = parseAndValidate(bytes)
            if (pack.id != offer.entry.id) throw IllegalStateException("Das Paket passt nicht zum Index (${pack.id}).")
            mutex.withLock { importer.import(pack, PackOrigin.DOWNLOAD, offer.sourceUrl, clock.now()) }
            refreshOffers()
            pack.title
        }
    }

    suspend fun importFile(bytes: ByteArray): Result<String> = withContext(Dispatchers.IO) {
        resultOf {
            val pack = parseAndValidate(bytes)
            mutex.withLock { importer.import(pack, PackOrigin.FILE, sourceUrl = null, now = clock.now()) }
            refreshOffers()
            "${pack.title} (${pack.questions.size} Fragen)"
        }
    }

    suspend fun uninstall(packId: String) = withContext(Dispatchers.IO) {
        require(packId !in bundledPackIds) { "Mitgelieferte Pakete können nicht entfernt werden." }
        mutex.withLock { importer.uninstall(packId) }
        refreshOffers()
    }

    suspend fun addSource(url: String): Result<String> = withContext(Dispatchers.IO) {
        resultOf {
            val clean = url.trim()
            require(UpdatePlanner.isValidSourceUrl(clean)) { "Bitte eine https-Adresse einer index.json angeben." }
            val index = ContentJson.parseIndex(fetcher.fetch(clean, MAX_INDEX_BYTES).decodeToString())
            val name = index.name.ifBlank { clean.substringAfter("://").substringBefore('/') }
            content.upsertSource(SourceEntity(clean, name, enabled = true, builtIn = false, lastChecked = clock.now(), lastError = null))
            name
        }
    }

    suspend fun removeSource(url: String) = withContext(Dispatchers.IO) { content.deleteSource(url) }

    suspend fun setSourceEnabled(source: SourceEntity, enabled: Boolean) = withContext(Dispatchers.IO) {
        content.upsertSource(source.copy(enabled = enabled))
    }

    private fun parseAndValidate(bytes: ByteArray): ContentPack {
        val pack = try {
            ContentJson.parsePack(bytes.decodeToString())
        } catch (e: SerializationException) {
            throw IllegalArgumentException("Die Datei ist kein gültiges Pfotenwissen-Paket.", e)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Die Datei ist kein gültiges Pfotenwissen-Paket.", e)
        }
        val result = PackValidator.validate(pack)
        if (!result.isValid) {
            throw IllegalArgumentException("Paket fehlerhaft: " + result.errors.take(3).joinToString("; "))
        }
        return pack
    }

    /** After an install the cached offer list must reflect the new versions. */
    private suspend fun refreshOffers() {
        val state = _updateState.value as? UpdateState.Done ?: return
        val installed = content.packs().associate { it.id to it.version }
        val refreshed = state.offers.map { offer ->
            val version = installed[offer.entry.id]
            val status = when {
                offer.status == PackStatus.INCOMPATIBLE -> PackStatus.INCOMPATIBLE
                version == null -> PackStatus.NEW
                offer.entry.version > version -> PackStatus.UPDATE_AVAILABLE
                else -> PackStatus.INSTALLED
            }
            offer.copy(status = status, installedVersion = version)
        }
        _updateState.value = state.copy(offers = refreshed)
    }

    companion object {
        const val MAX_INDEX_BYTES = 512 * 1024
        const val MAX_PACK_BYTES = 10 * 1024 * 1024
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}

/** Like runCatching, but never swallows coroutine cancellation; failures carry a user-facing message. */
internal suspend fun <T> resultOf(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(IllegalStateException(e.toUserMessage(), e))
}

internal fun Throwable.toUserMessage(): String = when (this) {
    is SerializationException -> "Die Daten sind nicht im erwarteten Format."
    else -> message?.takeIf { it.isNotBlank() } ?: "Unbekannter Fehler (${javaClass.simpleName})."
}
