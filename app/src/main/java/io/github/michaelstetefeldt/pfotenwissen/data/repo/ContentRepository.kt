package io.github.michaelstetefeldt.pfotenwissen.data.repo

import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentJson
import io.github.michaelstetefeldt.pfotenwissen.core.content.ContentPack
import io.github.michaelstetefeldt.pfotenwissen.core.content.INDEX_FORMAT
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackOffer
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackStatus
import io.github.michaelstetefeldt.pfotenwissen.core.content.PackValidator
import io.github.michaelstetefeldt.pfotenwissen.core.content.UpdatePlanner
import io.github.michaelstetefeldt.pfotenwissen.core.content.contentCounts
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
import io.github.michaelstetefeldt.pfotenwissen.data.db.contentCounts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Done(
        val offers: List<PackOffer>,
        val errors: List<String>,
        val checkedAt: Long,
        /** Every source is switched off: nothing was checked. */
        val noSourceEnabled: Boolean = false,
    ) : UpdateState {
        val actionable: List<PackOffer> get() = offers.filter { it.status == PackStatus.NEW || it.status == PackStatus.UPDATE_AVAILABLE }
    }
}

/**
 * A pack the start page points to: new in a source, or an update of an installed one. [completesInstalled]: the update
 * is the installed version again, with what an older app left out of it (see [PackOffer.completesInstalled]).
 */
data class ContentNews(val packId: String, val version: Int, val title: String, val isUpdate: Boolean, val completesInstalled: Boolean = false)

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
    /** Identifies the bundled content of this APK (id, version and checksum of each bundled pack). */
    private val bundledContentKey: String,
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

    /**
     * What the last check (daily or by hand) found and the start page was not asked to hide: new packs and updates.
     * In memory like [updateState], so it always matches what the library shows after "Ansehen". It therefore ends
     * with the app process: after a restart it comes back with the next check - the daily one or one by hand.
     */
    val news: Flow<List<ContentNews>> = combine(updateState, settings.settings.map { it.dismissedContent }.distinctUntilChanged()) { state, dismissed ->
        (state as? UpdateState.Done)?.actionable.orEmpty()
            .map { offer ->
                val isUpdate = offer.status == PackStatus.UPDATE_AVAILABLE
                ContentNews(offer.entry.id, offer.entry.version, offer.entry.title, isUpdate, completesInstalled = offer.completesInstalled)
            }
            .filter { news -> dismissed[dismissKey(news)]?.let { news.version > it } ?: true }
    }.distinctUntilChanged()

    /**
     * "Ausblenden": these packs are not announced again at these versions, only at a higher one. Otherwise anyone
     * who deliberately does not load a pack would be reminded of it every day.
     */
    fun dismissNews(shown: List<ContentNews>) = settings.update { s -> s.withDismissedContent(shown.associate { dismissKey(it) to it.version }) }

    /**
     * Where "Ausblenden" keeps a note: under the pack id, and for a completion under a key of its own. So a version
     * hidden in an app before 0.12 - also by removing it there, see [uninstall] - does not hide what that app then left
     * out of it. Pack ids never hold a "#" (`PackValidator.PACK_ID`).
     */
    private fun dismissKey(news: ContentNews): String = if (news.completesInstalled) news.packId + COMPLETION_KEY else news.packId

    fun categoriesOf(topicId: String): Flow<List<CategoryEntity>> = content.observeCategories(topicId)

    /** Pack ids shipped in the APK. Those cannot be removed (they are the offline basis). */
    val bundledPackIds: Set<String> by lazy { bundled.packFiles().map { it.removeSuffix(".json") }.toSet() }

    /** Called at every start: default source and bundled packs. Cheap when nothing changed. */
    suspend fun ensureReady() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (content.source(defaultIndexUrl) == null) {
                content.upsertSource(SourceEntity(defaultIndexUrl, "Pfotenwissen (offiziell)", enabled = true, builtIn = true, lastChecked = null, lastError = null))
            }
            // The key changes whenever the APK brings other bundled content - also for local builds,
            // which all have versionCode 1.
            val alreadyChecked = settings.current.bundledCheckedKey == bundledContentKey && db.questionDao().count() > 0
            if (!alreadyChecked && importBundled()) {
                settings.update { it.copy(bundledCheckedKey = bundledContentKey) }
            }
        }
    }

    /** Returns false if a pack could not be imported; then the next start tries again. */
    private suspend fun importBundled(): Boolean {
        var allImported = true
        for (file in bundled.packFiles()) {
            val pack = runCatching { ContentJson.parsePack(bundled.read(file).decodeToString()) }.getOrNull() ?: continue
            if (!PackValidator.validate(pack).isValid) continue
            val installed = content.pack(pack.id)
            // Same version again only if it came from the APK (content may have changed in a local build) or if
            // content of it is missing that an older app dropped on download: the first beta stored no articles, apps
            // before 0.12 no exercises, synonym groups and source links (the rule of UpdatePlanner.statusFor).
            // A newer version downloaded from the library is never replaced by an older bundled one.
            val wanted = installed == null || installed.version < pack.version ||
                (installed.version == pack.version && (installed.origin == PackOrigin.BUNDLED || installed.contentCounts.lacksAnyOf(pack.contentCounts)))
            if (!wanted) continue
            try {
                importer.import(pack, PackOrigin.BUNDLED, sourceUrl = null, now = clock.now())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // E.g. a pack imported from a file already uses some of these ids. Keep the app usable.
                allImported = false
            }
        }
        return allImported
    }

    /**
     * Where updates for an installed pack may come from: only from the source it was installed from
     * (bundled packs: the official source). Otherwise any added source could replace a checked pack.
     */
    private fun mayUpdate(installed: PackEntity, sourceUrl: String): Boolean = when (installed.origin) {
        PackOrigin.BUNDLED -> sourceUrl == defaultIndexUrl
        PackOrigin.DOWNLOAD -> sourceUrl == installed.sourceUrl
        PackOrigin.FILE -> true
    }

    /** For packs the official source offers, offers of the same pack from other sources are dropped. */
    private fun preferOfficial(offers: List<PackOffer>): List<PackOffer> {
        val official = offers
            .filter { it.sourceUrl == defaultIndexUrl && it.status != PackStatus.INCOMPATIBLE }
            .map { it.entry.id }
            .toSet()
        return offers.filter { it.sourceUrl == defaultIndexUrl || it.entry.id !in official }
    }

    /** Fetches the index of every enabled source and compares it with the installed packs. */
    suspend fun checkForUpdates(): UpdateState.Done = withContext(Dispatchers.IO) {
        val before = _updateState.value
        _updateState.value = UpdateState.Checking
        try {
            runCheck()
        } catch (t: Throwable) {
            // Cancelled or failed: never leave the library stuck at "Suche …".
            _updateState.compareAndSet(UpdateState.Checking, before)
            throw t
        }
    }

    private suspend fun runCheck(): UpdateState.Done {
        val now = clock.now()
        val installedPacks = content.packs().associateBy { it.id }
        val installed = installedPacks.mapValues { it.value.version }
        val installedCounts = installedPacks.mapValues { it.value.contentCounts }
        val offers = mutableListOf<PackOffer>()
        val errors = mutableListOf<String>()
        val sources = content.sources().filter { it.enabled }.sortedByDescending { it.builtIn } // official first
        for (source in sources) {
            // The user may switch a source off or delete it while an earlier one is still loading.
            if (content.source(source.url)?.enabled != true) continue
            try {
                val bytes = fetcher.fetch(source.url, MAX_INDEX_BYTES)
                val index = ContentJson.parseIndex(bytes.decodeToString())
                // A list of another structure might read as something it does not say: nothing of it is offered.
                if (index.format > INDEX_FORMAT) throw IllegalStateException(NEWER_INDEX)
                offers += UpdatePlanner.plan(source.url, index, installed, installedCounts = installedCounts).filter { offer ->
                    installedPacks[offer.entry.id]?.let { mayUpdate(it, source.url) } ?: true
                }
                content.updateSourceCheck(source.url, index.name.ifBlank { source.name }, now, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.toUserMessage()
                errors += "${source.name}: $message"
                content.updateSourceCheck(source.url, source.name, now, message)
            }
        }
        if (sources.isNotEmpty()) settings.update { it.copy(lastUpdateCheck = now) }
        return UpdateState.Done(UpdatePlanner.merge(preferOfficial(offers)), errors, now, noSourceEnabled = sources.isEmpty())
            .also { _updateState.value = it }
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
            val expected = offer.entry.sha256?.trim()?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("Die Quelle gibt keine Prüfsumme an – das Paket wird nicht installiert.")
            val declaredSize = offer.entry.size?.takeIf { it > 0 }
            if (declaredSize != null && declaredSize > MAX_PACK_BYTES) {
                throw IllegalStateException("Das Paket ist zu groß (${declaredSize / 1024} KB).")
            }
            content.pack(offer.entry.id)?.let { installed ->
                if (!mayUpdate(installed, offer.sourceUrl)) {
                    throw IllegalStateException("Dieses Paket stammt aus einer anderen Quelle und wird nur von dort aktualisiert.")
                }
            }
            val bytes = fetcher.fetch(offer.packUrl, declaredSize?.toInt() ?: MAX_PACK_BYTES)
            if (declaredSize != null && bytes.size.toLong() != declaredSize) {
                throw IllegalStateException("Die Größe stimmt nicht – der Download ist unvollständig oder wurde verändert.")
            }
            if (!sha256Hex(bytes).equals(expected, ignoreCase = true)) {
                throw IllegalStateException("Prüfsumme stimmt nicht – der Download ist beschädigt oder wurde verändert.")
            }
            val pack = parseAndValidate(bytes)
            if (pack.id != offer.entry.id) throw IllegalStateException("Das Paket passt nicht zum Index (${pack.id}).")
            mutex.withLock {
                if (offer.completesInstalled && bringsNothingNew(pack)) throw IllegalStateException(NOTHING_TO_COMPLETE)
                importer.import(pack, PackOrigin.DOWNLOAD, offer.sourceUrl, clock.now())
            }
            refreshOffers()
            pack.title
        }
    }

    suspend fun importFile(bytes: ByteArray): Result<String> = withContext(Dispatchers.IO) {
        resultOf {
            val pack = parseAndValidate(bytes)
            mutex.withLock { importer.import(pack, PackOrigin.FILE, sourceUrl = null, now = clock.now()) }
            refreshOffers()
            importedText(pack)
        }
    }

    suspend fun uninstall(packId: String) = withContext(Dispatchers.IO) {
        require(packId !in bundledPackIds) { "Mitgelieferte Pakete können nicht entfernt werden." }
        val removed = content.pack(packId)
        mutex.withLock { importer.uninstall(packId) }
        // Removed on purpose: the start page must not announce it as new right afterwards - also not at the higher
        // version a source offers as an update right now (after the removal, that offer counts as a new pack).
        removed?.let { pack ->
            val offered = (_updateState.value as? UpdateState.Done)?.offers.orEmpty().filter { it.entry.id == pack.id }.maxOfOrNull { it.entry.version }
            settings.update { it.withDismissedContent(mapOf(pack.id to maxOf(pack.version, offered ?: pack.version))) }
        }
        refreshOffers()
    }

    suspend fun addSource(url: String): Result<String> = withContext(Dispatchers.IO) {
        resultOf {
            val clean = url.trim()
            require(UpdatePlanner.isValidSourceUrl(clean)) { "Bitte eine https-Adresse einer index.json angeben." }
            val index = ContentJson.parseIndex(fetcher.fetch(clean, MAX_INDEX_BYTES).decodeToString())
            // ContentIndex tolerates unknown fields, so a single pack file would parse as an empty list.
            require(index.packs.isNotEmpty()) {
                "Unter dieser Adresse liegt keine Paketliste (index.json). Einzelne Pakete bitte über „Paket aus Datei“ importieren."
            }
            // The list's own format, not the one of its packs: a pack this app cannot read yet is shown as such.
            require(index.format <= INDEX_FORMAT) { NEWER_INDEX }
            val name = index.name.ifBlank { clean.substringAfter("://").substringBefore('/') }
            val existing = content.source(clean)
            content.upsertSource(
                SourceEntity(clean, name, enabled = true, builtIn = existing?.builtIn ?: false, lastChecked = clock.now(), lastError = null),
            )
            name
        }
    }

    suspend fun removeSource(url: String) = withContext(Dispatchers.IO) { content.deleteSource(url) }

    suspend fun setSourceEnabled(source: SourceEntity, enabled: Boolean) = withContext(Dispatchers.IO) {
        content.setSourceEnabled(source.url, enabled)
    }

    /**
     * True if [pack] is the installed version and has nothing its copy lacks. A completion offer goes by the counts in
     * the index; one that counts more than the pack holds (a hand-written list of a foreign source, say) would bring
     * the same pack again and again, and be offered again after each import. So it is not imported: the copy stays as
     * it is (also its origin), and the user learns why.
     */
    private suspend fun bringsNothingNew(pack: ContentPack): Boolean {
        val copy = content.pack(pack.id) ?: return false
        return copy.version == pack.version && !copy.contentCounts.lacksAnyOf(pack.contentCounts)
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

    /**
     * After an install the cached offer list must reflect the new versions - and the new counts: a pack fetched again
     * at the same version is up to date now, one that still lacks content stays an update.
     */
    private suspend fun refreshOffers() {
        val state = _updateState.value as? UpdateState.Done ?: return
        val installed = content.packs().associateBy { it.id }
        val refreshed = state.offers.map { offer ->
            val pack = installed[offer.entry.id]
            val status = if (offer.status == PackStatus.INCOMPATIBLE) {
                PackStatus.INCOMPATIBLE
            } else {
                UpdatePlanner.statusFor(offer.entry, pack?.version, pack?.contentCounts)
            }
            offer.copy(status = status, installedVersion = pack?.version)
        }
        _updateState.value = state.copy(offers = refreshed)
    }

    companion object {
        const val MAX_INDEX_BYTES = 512 * 1024
        const val MAX_PACK_BYTES = 10 * 1024 * 1024
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private const val NEWER_INDEX = "Diese Paketliste braucht eine neuere Version der App."
        internal const val NOTHING_TO_COMPLETE = "Die Paketliste der Quelle nennt mehr Inhalte, als das Paket hat. Es gibt nichts zu ergänzen."

        /** Suffix of the [dismissKey] of a completion, e.g. "hundeerziehung-mythen#complete". */
        private const val COMPLETION_KEY = "#complete"

        /** "Grundwissen (316 Fragen, 12 Übungen)": what a file import brought. */
        internal fun importedText(pack: ContentPack): String = buildString {
            append(pack.title).append(" (")
            append(pack.questions.size).append(if (pack.questions.size == 1) " Frage" else " Fragen")
            if (pack.exercises.isNotEmpty()) append(", ").append(pack.exercises.size).append(if (pack.exercises.size == 1) " Übung" else " Übungen")
            append(')')
        }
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
