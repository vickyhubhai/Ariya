/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Smart playlist screens adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.smartplaylists

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.common.collect.ImmutableList
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.library.SmartPlaylist
import moe.rukamori.archivetune.library.SmartPlaylistFactsSource
import moe.rukamori.archivetune.library.SmartPlaylistPreset
import moe.rukamori.archivetune.library.SmartPlaylistStore
import moe.rukamori.archivetune.library.SmartPlaylists
import moe.rukamori.archivetune.models.MediaMetadata
import java.util.UUID
import javax.inject.Inject

@Immutable
data class SmartPlaylistUiModel(
    val playlist: SmartPlaylist,
    val songs: ImmutableList<MediaMetadata>,
)

@Immutable
data class SmartPlaylistsUiState(
    val entries: List<SmartPlaylistUiModel> = emptyList(),
    val presets: List<SmartPlaylistPreset> = SmartPlaylists.presets,
    val artists: List<String> = emptyList(),
    val loaded: Boolean = false,
)

@HiltViewModel
class SmartPlaylistsViewModel
    @Inject
    constructor(
        private val store: SmartPlaylistStore,
        private val factsSource: SmartPlaylistFactsSource,
    ) : ViewModel() {
        val uiState: StateFlow<SmartPlaylistsUiState> =
            combine(store.playlists, factsSource.facts) { playlists, facts ->
                SmartPlaylistsUiState(
                    entries =
                        playlists.map { playlist ->
                            SmartPlaylistUiModel(
                                playlist = playlist,
                                songs =
                                    ImmutableList.copyOf(
                                        SmartPlaylists
                                            .songs(playlist.rules, facts, seed = playlist.createdAt)
                                            .map { it.toMediaMetadata() },
                                    ),
                            )
                        },
                    artists = SmartPlaylists.artists(facts),
                    loaded = true,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmartPlaylistsUiState())

        val playlists: StateFlow<List<SmartPlaylist>> =
            store.playlists.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        fun createFromPreset(preset: SmartPlaylistPreset) {
            viewModelScope.launch {
                val taken = store.playlists.first().map { it.name }
                store.save(
                    SmartPlaylist(
                        id = "smart-${UUID.randomUUID()}",
                        name = uniqueName(preset.name, taken),
                        rules = preset.rules,
                    ),
                )
            }
        }

        fun save(playlist: SmartPlaylist) {
            viewModelScope.launch { store.save(playlist) }
        }

        fun delete(id: String) {
            viewModelScope.launch { store.delete(id) }
        }

        internal fun uniqueName(
            base: String,
            taken: Collection<String>,
        ): String {
            if (base !in taken) return base
            var index = 2
            while ("$base $index" in taken) index++
            return "$base $index"
        }
    }

internal fun moe.rukamori.archivetune.library.SmartPlaylistSong.toMediaMetadata(): MediaMetadata =
    MediaMetadata(
        id = id,
        title = title,
        artists =
            artist
                .split(", ")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf("") }
                .map { MediaMetadata.Artist(id = null, name = it) },
        duration = durationSec,
        thumbnailUrl = thumbnailUrl,
        album = albumName?.let { MediaMetadata.Album(id = albumId.orEmpty(), title = it) },
        explicit = explicit,
    )
