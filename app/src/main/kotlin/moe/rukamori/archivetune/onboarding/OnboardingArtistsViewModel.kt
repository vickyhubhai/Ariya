/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.pages.ArtistPage
import moe.rukamori.archivetune.innertube.pages.ArtistSectionLayout
import javax.inject.Inject

data class OnboardingArtistsUiState(
    val popular: List<ArtistItem> = emptyList(),
    val results: List<ArtistItem>? = null,
    val query: String = "",
    val selectedIds: Set<String> = emptySet(),
    val pickedArtists: List<ArtistItem> = emptyList(),
    val similarSourceByArtistId: Map<String, String> = emptyMap(),
    val expandingArtistId: String? = null,
    val loading: Boolean = false,
    val searching: Boolean = false,
    val loadFailed: Boolean = false,
    val searchFailed: Boolean = false,
) {
    val artists: List<ArtistItem>
        get() = results ?: popular
}

internal object OnboardingArtistChain {
    const val MAX_SIMILAR_PER_PICK = 5

    fun extractSimilarArtists(
        page: ArtistPage,
        anchorId: String,
        limit: Int = MAX_SIMILAR_PER_PICK,
    ): List<ArtistItem> {
        val gridCandidates =
            page.sections
                .asSequence()
                .filter { it.layout == ArtistSectionLayout.GRID }
                .flatMap { it.items.asSequence() }
                .filterIsInstance<ArtistItem>()
                .filter { it.id != anchorId }
                .distinctBy { it.id }
                .take(limit)
                .toList()
        if (gridCandidates.isNotEmpty()) return gridCandidates

        return page.sections
            .asSequence()
            .flatMap { it.items.asSequence() }
            .filterIsInstance<ArtistItem>()
            .filter { it.id != anchorId }
            .distinctBy { it.id }
            .take(limit)
            .toList()
    }

    fun insertSimilarArtists(
        current: List<ArtistItem>,
        anchor: ArtistItem,
        candidates: List<ArtistItem>,
        limit: Int = MAX_SIMILAR_PER_PICK,
    ): Pair<List<ArtistItem>, List<ArtistItem>> {
        val existingIds = current.mapTo(HashSet()) { it.id }
        val fresh =
            candidates
                .asSequence()
                .filter { it.id != anchor.id && it.id !in existingIds }
                .distinctBy { it.id }
                .take(limit)
                .toList()
        if (fresh.isEmpty()) return current to emptyList()

        val anchorIndex = current.indexOfFirst { it.id == anchor.id }
        val updated =
            if (anchorIndex >= 0) {
                buildList(current.size + fresh.size) {
                    addAll(current.subList(0, anchorIndex + 1))
                    addAll(fresh)
                    addAll(current.subList(anchorIndex + 1, current.size))
                }
            } else {
                buildList(current.size + fresh.size + 1) {
                    if (anchor.id !in existingIds) add(anchor)
                    addAll(fresh)
                    addAll(current)
                }
            }
        return updated to fresh
    }
}

@HiltViewModel
class OnboardingArtistsViewModel
    @Inject
    constructor(
        private val database: MusicDatabase,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(OnboardingArtistsUiState())
        val uiState = _uiState.asStateFlow()

        private var popularJob: Job? = null
        private var searchJob: Job? = null
        private val expandedSeeds = HashSet<String>()

        init {
            loadPopular()
            loadSelected()
        }

        fun loadPopular() {
            if (popularJob?.isActive == true) return
            _uiState.update { it.copy(loading = true, loadFailed = false) }
            popularJob =
                viewModelScope.launch {
                    val result = YouTube.getChartsPage()
                    val artists =
                        result
                            .getOrNull()
                            ?.sections
                            ?.flatMap { section -> section.items }
                            ?.filterIsInstance<ArtistItem>()
                            ?.distinctBy { it.id }
                            ?.take(MaxPopularArtists)
                            .orEmpty()
                    _uiState.update {
                        it.copy(
                            popular = artists,
                            loading = false,
                            loadFailed = result.isFailure || artists.isEmpty(),
                        )
                    }
                }
        }

        fun onQueryChange(query: String) {
            _uiState.update { it.copy(query = query, searchFailed = false) }
            searchJob?.cancel()
            if (query.isBlank()) {
                _uiState.update { it.copy(results = null, searching = false) }
                return
            }
            searchJob =
                viewModelScope.launch {
                    delay(SearchDebounceMs)
                    _uiState.update { it.copy(searching = true) }
                    val result =
                        YouTube.search(
                            query = query.trim(),
                            filter = YouTube.SearchFilter.FILTER_ARTIST,
                            useAccountContext = false,
                        )
                    val items =
                        result
                            .getOrNull()
                            ?.items
                            ?.filterIsInstance<ArtistItem>()
                            ?.distinctBy { it.id }
                            .orEmpty()
                    _uiState.update {
                        if (it.query.trim() != query.trim()) {
                            it
                        } else {
                            it.copy(
                                results = items,
                                searching = false,
                                searchFailed = result.isFailure,
                            )
                        }
                    }
                }
        }

        fun toggle(artist: ArtistItem) {
            viewModelScope.launch {
                val selected =
                    database.withTransaction {
                        val current = getArtistById(artist.id)
                        val updated =
                            (
                                current ?: ArtistEntity(
                                    id = artist.id,
                                    name = artist.title,
                                    thumbnailUrl = artist.thumbnail,
                                    channelId = artist.channelId,
                                )
                            ).toggleLike()
                        upsert(updated)
                        updated.bookmarkedAt != null
                    }
                _uiState.update { state ->
                    val nextIds =
                        if (selected) {
                            state.selectedIds + artist.id
                        } else {
                            state.selectedIds - artist.id
                        }
                    val nextPicked =
                        if (selected) {
                            (listOf(artist) + state.pickedArtists.filterNot { it.id == artist.id })
                        } else {
                            state.pickedArtists.filterNot { it.id == artist.id }
                        }
                    state.copy(
                        selectedIds = nextIds,
                        pickedArtists = nextPicked,
                    )
                }
                if (selected) {
                    expandSimilar(artist)
                }
            }
        }

        private fun expandSimilar(anchor: ArtistItem) {
            if (!expandedSeeds.add(anchor.id)) return
            viewModelScope.launch {
                _uiState.update { it.copy(expandingArtistId = anchor.id) }
                try {
                    val page = YouTube.artist(anchor.id).getOrNull() ?: return@launch
                    val similar = OnboardingArtistChain.extractSimilarArtists(page, anchor.id)
                    if (similar.isEmpty()) return@launch
                    _uiState.update { state ->
                        val (nextPopular, inserted) =
                            OnboardingArtistChain.insertSimilarArtists(
                                current = state.popular,
                                anchor = anchor,
                                candidates = similar,
                            )
                        if (inserted.isEmpty()) {
                            state
                        } else {
                            val nextReasons = state.similarSourceByArtistId.toMutableMap()
                            inserted.forEach { child -> nextReasons[child.id] = anchor.title }
                            state.copy(
                                popular = nextPopular,
                                similarSourceByArtistId = nextReasons,
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                } finally {
                    _uiState.update {
                        if (it.expandingArtistId == anchor.id) it.copy(expandingArtistId = null) else it
                    }
                }
            }
        }

        private fun loadSelected() {
            viewModelScope.launch {
                val entities = database.artistsBookmarkedByNameAsc().first()
                val ids = entities.map { it.id }.toSet()
                val picked =
                    entities.mapNotNull { wrapped ->
                        val record = wrapped.artist
                        val thumb = record.thumbnailUrl ?: return@mapNotNull null
                        ArtistItem(
                            id = record.id,
                            title = record.name,
                            thumbnail = thumb,
                            channelId = record.channelId,
                            shuffleEndpoint = null,
                            radioEndpoint = null,
                        )
                    }
                _uiState.update { state ->
                    state.copy(
                        selectedIds = state.selectedIds + ids,
                        pickedArtists =
                            if (state.pickedArtists.isEmpty()) {
                                picked
                            } else {
                                state.pickedArtists
                            },
                    )
                }
            }
        }

        private companion object {
            const val MaxPopularArtists = 30
            const val SearchDebounceMs = 350L
        }
    }
