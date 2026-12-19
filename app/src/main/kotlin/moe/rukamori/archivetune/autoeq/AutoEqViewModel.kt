/*
 * Ariya (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.autoeq

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.audiodsp.ParametricEQ
import timber.log.Timber
import javax.inject.Inject

/** Why a browse came up short, in kinds the screen can put words to. */
enum class AutoEqBrowseFailure {
    /** The repository could not be reached and no index is on disk. */
    Network,

    /** The index is on disk but holds nothing usable. */
    EmptyIndex,
}

/** One headphone's published curve, read and judged, ready to be applied or thrown away. */
data class AutoEqPreview(
    val entry: AutoEqEntry,
    val profile: AutoEqProfile,
    val cached: Boolean,
    val measurement: AutoEqMeasurement?,
)

/** Space the downloaded profiles take on this device, as the browser footer reports it. */
data class AutoEqCacheInfo(
    val sizeBytes: Long = 0L,
    val isLoading: Boolean = false,
)

/** Everything the AutoEq part of the equalizer screen draws. */
data class AutoEqBrowseState(
    val query: String = "",
    val isSearching: Boolean = false,
    val results: List<AutoEqEntry> = emptyList(),
    val indexCount: Int = 0,
    val servedFromCache: Boolean = false,
    val failure: AutoEqBrowseFailure? = null,
    val preview: AutoEqPreview? = null,
    val isPreviewLoading: Boolean = false,
    val previewFailure: String? = null,
    val isWorking: Boolean = false,
    /** Why the last action (apply, import, save) did not happen, as the throwable said it. */
    val actionFailure: String? = null,
) {
    /** Nothing to show yet: no query, no list, no preview and no failure. */
    val isIdle: Boolean
        get() = query.isBlank() && results.isEmpty() && preview == null && failure == null && !isSearching
}

/**
 * Drives the AutoEq experience: browsing the catalogue, previewing a headphone's curve, and the
 * listener's own edits to it.
 *
 * The rule it exists to keep is that nothing reaches the audio chain except through [AutoEqStore]
 * writing a preference. The playback service installs the curve when that preference changes, so
 * the screen never holds a player and a profile cannot be applied in one place and remembered in
 * another.
 */
@HiltViewModel
class AutoEqViewModel
    @Inject
    constructor(
        private val catalog: AutoEqCatalog,
        private val store: AutoEqStore,
    ) : ViewModel() {
        private val _browse = MutableStateFlow(AutoEqBrowseState())
        val browse: StateFlow<AutoEqBrowseState> = _browse.asStateFlow()

        val selection: StateFlow<AutoEqSelection> =
            store.selection
                .catch { error ->
                    // A preference store that cannot be read leaves the correction the service is
                    // already running in place; the screen must not claim there is none.
                    Timber.tag(TAG).w(error, "AutoEq selection could not be read")
                    emit(store.currentSelection())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Eagerly,
                    initialValue = AutoEqSelection(),
                )

        private var searchJob: Job? = null

        private val _cache = MutableStateFlow(AutoEqCacheInfo(isLoading = true))
        val cache: StateFlow<AutoEqCacheInfo> = _cache.asStateFlow()

        /** Opens the browser: reads the index from disk when it is there, and the cache footprint. */
        fun startBrowsing() {
            viewModelScope.launch { runBrowse(_browse.value.query.trim()) }
            refreshCacheInfo()
        }

        fun refreshCacheInfo() {
            viewModelScope.launch {
                _cache.value = AutoEqCacheInfo(isLoading = true)
                val size = runCatching { catalog.cacheSizeBytes() }.getOrDefault(0L)
                _cache.value = AutoEqCacheInfo(sizeBytes = size, isLoading = false)
            }
        }

        fun onQueryChange(query: String) {
            val trimmed = query.trim()
            _browse.value = _browse.value.copy(query = query)
            searchJob?.cancel()
            if (trimmed.length < MIN_QUERY_LENGTH) {
                _browse.value = _browse.value.copy(results = emptyList(), isSearching = false, failure = null)
                return
            }
            searchJob =
                viewModelScope.launch {
                    _browse.value = _browse.value.copy(isSearching = true)
                    // Let a fast typist finish before fetching: the index is a few megabytes, and
                    // searching the copy on disk is cheap but not free.
                    delay(DEBOUNCE_MS)
                    runBrowse(trimmed)
                }
        }

        fun refreshIndex() {
            viewModelScope.launch {
                _browse.value = _browse.value.copy(isSearching = true)
                val outcome = catalog.refreshIndex()
                applyOutcome(outcome, query = _browse.value.query.trim())
            }
        }

        /** Loads the lab's curve for [entry] so it can be looked at before it is applied. */
        fun openPreview(entry: AutoEqEntry) {
            viewModelScope.launch {
                _browse.value = _browse.value.copy(isPreviewLoading = true, previewFailure = null, preview = null)
                runCatching {
                    val profile = catalog.profile(entry)
                    AutoEqPreview(
                        entry = entry,
                        profile = profile,
                        cached = true,
                        measurement = catalog.measurement(entry),
                    )
                }.onSuccess { preview ->
                    _browse.value = _browse.value.copy(preview = preview, isPreviewLoading = false, previewFailure = null)
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "AutoEq profile %s could not be read", entry.name)
                    _browse.value = _browse.value.copy(isPreviewLoading = false, previewFailure = error.message ?: error.javaClass.simpleName)
                }
            }
        }

        fun closePreview() {
            _browse.value = _browse.value.copy(preview = null, previewFailure = null, isPreviewLoading = false)
        }

        /** Makes the previewed curve the live correction. */
        fun applyPreview() {
            val preview = _browse.value.preview ?: return
            if (preview.profile.isFlat) {
                // Nothing to install. The screen says so on the panel; pretending to apply a curve
                // that changes no samples would be a lie the listener believes for a week.
                Timber.tag(TAG).d("AutoEq profile %s holds no shaping filters", preview.entry.name)
                return
            }
            runWhileBusy {
                // The panel stays open: the listener sees "already applied" on the curve they just
                // picked rather than being thrown back at a search list.
                store.select(preview.profile.toDto())
            }
        }

        /** Reads a `ParametricEQ.txt` the listener brought themselves and makes it the correction. */
        fun applyImportedText(
            name: String,
            text: String,
        ) {
            viewModelScope.launch {
                _browse.value = _browse.value.copy(isWorking = true, actionFailure = null)
                val entry = catalog.importedEntry(name = name)
                runCatching { catalog.importProfile(entry, text) }
                    .onSuccess { profile ->
                        if (profile.isFlat) {
                            // The dialog refuses text with no filters before it gets here; this is
                            // the last gate, and it stays shut rather than storing a silent curve.
                            Timber.tag(TAG).d("Imported AutoEq profile %s holds no shaping filters", profile.entry.name)
                            _browse.value = _browse.value.copy(isWorking = false)
                            return@onSuccess
                        }
                        store.select(profile.toDto())
                        _browse.value = _browse.value.copy(isWorking = false, preview = null)
                    }
                    .onFailure { error ->
                        Timber.tag(TAG).w(error, "Imported AutoEq profile could not be parsed")
                        _browse.value =
                            _browse.value.copy(
                                isWorking = false,
                                actionFailure = error.message ?: error.javaClass.simpleName,
                            )
                    }
            }
        }

        fun setEnabled(enabled: Boolean) {
            viewModelScope.launch { store.setEnabled(enabled) }
        }

        fun clearSelection() {
            viewModelScope.launch { store.clear() }
        }

        fun resetToLabProfile() {
            viewModelScope.launch { store.resetToLabProfile() }
        }

        /**
         * Writes the editor's curve as the live correction.
         *
         * The lab's own text stays in the record, so "reset to lab" still has something to go back to
         * after a hand edit, and the numbers the listener dragged are the numbers that get stored.
         */
        fun commitEdit(eq: ParametricEQ) {
            viewModelScope.launch {
                store.update { profile ->
                    AutoEqCodec.editableCopy(profile) { draft ->
                        draft.copy(
                            preampOverrideDb = AutoEqLimits.clampPreamp(eq.preamp),
                            bands = eq.bands.map(AutoEqBandDto::from),
                        )
                    }
                }
            }
        }

        fun saveCurrentAs(name: String) {
            viewModelScope.launch { store.saveAs(name) }
        }

        fun applySaved(id: String) {
            viewModelScope.launch { store.applySaved(id) }
        }

        fun deleteSaved(id: String) {
            viewModelScope.launch { store.deleteSaved(id) }
        }

        private suspend fun runBrowse(query: String) = applyOutcome(catalog.entries(), query)

        private fun applyOutcome(
            outcome: AutoEqCatalog.IndexOutcome,
            query: String,
        ) {
            when (outcome) {
                is AutoEqCatalog.IndexOutcome.Failure ->
                    _browse.value =
                        _browse.value.copy(
                            isSearching = false,
                            results = outcome.entries,
                            indexCount = outcome.entries.size,
                            servedFromCache = false,
                            failure =
                                if (outcome.entries.isEmpty() && catalog.hasCachedIndex) {
                                    AutoEqBrowseFailure.EmptyIndex
                                } else {
                                    AutoEqBrowseFailure.Network
                                },
                        )

                is AutoEqCatalog.IndexOutcome.StaleCache ->
                    _browse.value =
                        _browse.value.copy(
                            isSearching = false,
                            results = if (query.isEmpty()) emptyList() else AutoEqIndexParser.search(outcome.entries, query),
                            indexCount = outcome.entries.size,
                            servedFromCache = true,
                            failure = null,
                        )

                is AutoEqCatalog.IndexOutcome.Fresh ->
                    _browse.value =
                        _browse.value.copy(
                            isSearching = false,
                            results = if (query.isEmpty()) emptyList() else AutoEqIndexParser.search(outcome.entries, query),
                            indexCount = outcome.entries.size,
                            servedFromCache = false,
                            failure = null,
                        )
            }
        }

        private fun runWhileBusy(block: suspend () -> Unit) {
            viewModelScope.launch {
                _browse.value = _browse.value.copy(isWorking = true, actionFailure = null)
                runCatching { block() }
                    .onFailure { error ->
                        Timber.tag(TAG).w(error, "AutoEq action failed")
                        _browse.value = _browse.value.copy(actionFailure = error.message ?: error.javaClass.simpleName)
                    }
                _browse.value = _browse.value.copy(isWorking = false)
            }
        }

        private companion object {
            const val TAG = "AutoEqViewModel"
            const val MIN_QUERY_LENGTH = 2
            const val DEBOUNCE_MS = 220L
        }
    }

/** A downloaded curve as a stored record: the lab's own text, no overrides yet. */
internal fun AutoEqProfile.toDto(): AutoEqProfileDto =
    AutoEqProfileDto(
        name = entry.name,
        source = entry.source,
        rig = entry.rig,
        encodedPath = entry.encodedPath,
        labText = sourceText,
        selectedAtMillis = System.currentTimeMillis(),
    )
