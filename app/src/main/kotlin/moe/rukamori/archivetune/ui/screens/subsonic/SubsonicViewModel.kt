/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.subsonic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.subsonic.SubsonicAlbum
import moe.rukamori.archivetune.subsonic.SubsonicArtist
import moe.rukamori.archivetune.subsonic.SubsonicPlaylist
import moe.rukamori.archivetune.subsonic.SubsonicRepository
import moe.rukamori.archivetune.subsonic.SubsonicServerConfig
import moe.rukamori.archivetune.subsonic.SubsonicSong
import javax.inject.Inject

enum class SubsonicTab { ALBUMS, ARTISTS, PLAYLISTS, RANDOM }

data class SubsonicUiState(
    val server: SubsonicServerConfig? = null,
    val tab: SubsonicTab = SubsonicTab.ALBUMS,
    val query: String = "",
    val albums: List<SubsonicAlbum> = emptyList(),
    val artists: List<SubsonicArtist> = emptyList(),
    val playlists: List<SubsonicPlaylist> = emptyList(),
    val songs: List<SubsonicSong> = emptyList(),
    val selectedTitle: String? = null,
    val loading: Boolean = false,
    val connecting: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class SubsonicViewModel
    @Inject
    constructor(
        private val repository: SubsonicRepository,
    ) : ViewModel() {
        private val _localState = MutableStateFlow(SubsonicUiState())
        val uiState: StateFlow<SubsonicUiState> =
            combine(_localState, repository.server) { state, server ->
                state.copy(server = server)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SubsonicUiState(server = repository.server.value),
            )

        private var loadJob: Job? = null

        init {
            if (repository.server.value != null) {
                loadCurrentTab()
            }
        }

        fun connect(
            address: String,
            user: String,
            password: String,
        ) {
            viewModelScope.launch {
                _localState.update { it.copy(connecting = true, error = null) }
                repository
                    .connect(address, user, password)
                    .onSuccess {
                        _localState.update { it.copy(connecting = false, error = null) }
                        loadCurrentTab()
                    }.onFailure { err ->
                        _localState.update { it.copy(connecting = false, error = err.message ?: "Connection failed") }
                    }
            }
        }

        fun disconnect() {
            repository.disconnect()
            _localState.update {
                SubsonicUiState()
            }
        }

        fun selectTab(tab: SubsonicTab) {
            _localState.update { it.copy(tab = tab, selectedTitle = null, error = null) }
            loadCurrentTab()
        }

        fun onQueryChange(query: String) {
            _localState.update { it.copy(query = query, selectedTitle = null, error = null) }
            loadJob?.cancel()
            if (query.isBlank()) {
                loadCurrentTab()
                return
            }
            loadJob =
                viewModelScope.launch {
                    delay(350L)
                    _localState.update { it.copy(loading = true) }
                    try {
                        val res = repository.search(query.trim())
                        _localState.update {
                            it.copy(
                                albums = res.albums,
                                artists = res.artists,
                                songs = res.songs,
                                loading = false,
                                error = null,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _localState.update { it.copy(loading = false, error = e.message) }
                    }
                }
        }

        fun loadCurrentTab() {
            if (repository.server.value == null) return
            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    _localState.update { it.copy(loading = true, error = null) }
                    try {
                        when (_localState.value.tab) {
                            SubsonicTab.ALBUMS -> {
                                val list = repository.getAlbums()
                                _localState.update { it.copy(albums = list, songs = emptyList(), loading = false) }
                            }
                            SubsonicTab.ARTISTS -> {
                                val list = repository.getArtists()
                                _localState.update { it.copy(artists = list, songs = emptyList(), loading = false) }
                            }
                            SubsonicTab.PLAYLISTS -> {
                                val list = repository.getPlaylists()
                                _localState.update { it.copy(playlists = list, songs = emptyList(), loading = false) }
                            }
                            SubsonicTab.RANDOM -> {
                                val list = repository.getRandomSongs()
                                _localState.update { it.copy(songs = list, loading = false) }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _localState.update { it.copy(loading = false, error = e.message ?: "Request failed") }
                    }
                }
        }

        fun openAlbum(album: SubsonicAlbum) {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    _localState.update { it.copy(loading = true, error = null) }
                    try {
                        val (info, tracks) = repository.getAlbum(album.id)
                        _localState.update {
                            it.copy(
                                selectedTitle = info.name,
                                songs = tracks,
                                loading = false,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _localState.update { it.copy(loading = false, error = e.message) }
                    }
                }
        }

        fun openPlaylist(playlist: SubsonicPlaylist) {
            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    _localState.update { it.copy(loading = true, error = null) }
                    try {
                        val (info, tracks) = repository.getPlaylist(playlist.id)
                        _localState.update {
                            it.copy(
                                selectedTitle = info.name,
                                songs = tracks,
                                loading = false,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _localState.update { it.copy(loading = false, error = e.message) }
                    }
                }
        }

        fun clearSelection() {
            _localState.update { it.copy(selectedTitle = null, songs = emptyList()) }
        }

        fun coverUrl(coverId: String?): String? = repository.coverUrl(coverId)

        fun playTracks(
            tracks: List<SubsonicSong>,
            startIndex: Int,
            queueTitle: String?,
            playerConnection: PlayerConnection,
        ) {
            if (tracks.isEmpty()) return
            val items = tracks.map(repository::toMediaItem)
            playerConnection.playQueue(
                ListQueue(
                    title = queueTitle ?: "Subsonic",
                    items = items,
                    startIndex = startIndex.coerceIn(0, items.lastIndex),
                ),
            )
        }
    }
