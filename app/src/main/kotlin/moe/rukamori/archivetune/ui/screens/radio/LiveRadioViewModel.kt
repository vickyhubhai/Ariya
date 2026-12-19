/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.radio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.radio.LiveRadioRepository
import moe.rukamori.archivetune.radio.RadioStation
import java.util.Locale
import javax.inject.Inject

sealed interface LiveRadioCategory {
    data object Favorites : LiveRadioCategory

    data object Popular : LiveRadioCategory

    data object Country : LiveRadioCategory

    data class Genre(
        val tag: String,
    ) : LiveRadioCategory
}

data class LiveRadioUiState(
    val category: LiveRadioCategory = LiveRadioCategory.Popular,
    val query: String = "",
    val stations: List<RadioStation> = emptyList(),
    val favorites: List<RadioStation> = emptyList(),
    val recent: List<RadioStation> = emptyList(),
    val countryCode: String? = null,
    val countryDisplayName: String? = null,
    val loading: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class LiveRadioViewModel
    @Inject
    constructor(
        private val repository: LiveRadioRepository,
    ) : ViewModel() {
        private val deviceCountryCode = Locale.getDefault().country.takeIf { it.length == 2 }
        private val deviceCountryName =
            deviceCountryCode?.let { code ->
                Locale("", code).displayCountry.takeIf { it.isNotBlank() }
            }

        private val _localState =
            MutableStateFlow(
                LiveRadioUiState(
                    countryCode = deviceCountryCode,
                    countryDisplayName = deviceCountryName,
                ),
            )

        val uiState: StateFlow<LiveRadioUiState> =
            combine(
                _localState,
                repository.favorites,
                repository.recent,
            ) { state, favs, recents ->
                state.copy(favorites = favs, recent = recents)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = _localState.value,
            )

        private var loadJob: Job? = null

        init {
            refresh()
        }

        fun selectCategory(category: LiveRadioCategory) {
            _localState.update { it.copy(category = category, errorMessage = null) }
            if (_localState.value.query.isBlank() && category != LiveRadioCategory.Favorites) {
                refresh()
            }
        }

        fun onQueryChange(query: String) {
            _localState.update { it.copy(query = query, errorMessage = null) }
            if (query.isBlank()) {
                if (_localState.value.category != LiveRadioCategory.Favorites) {
                    refresh()
                }
            } else {
                refresh(debounced = true)
            }
        }

        fun refresh(debounced: Boolean = false) {
            val current = _localState.value
            if (current.query.isBlank() && current.category == LiveRadioCategory.Favorites) return

            loadJob?.cancel()
            loadJob =
                viewModelScope.launch {
                    if (debounced) delay(350L)
                    _localState.update { it.copy(loading = true, errorMessage = null) }
                    try {
                        val trimmed = _localState.value.query.trim()
                        val stations =
                            when {
                                trimmed.isNotEmpty() -> repository.search(trimmed)
                                current.category == LiveRadioCategory.Country && deviceCountryCode != null ->
                                    repository.fetchInCountry(deviceCountryCode)
                                current.category is LiveRadioCategory.Genre ->
                                    repository.fetchByTag(current.category.tag)
                                else -> repository.fetchPopular()
                            }
                        _localState.update {
                            it.copy(
                                stations = stations,
                                loading = false,
                                errorMessage = null,
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _localState.update {
                            it.copy(
                                loading = false,
                                errorMessage = e.message ?: "Unable to reach directory",
                            )
                        }
                    }
                }
        }

        fun playStation(
            station: RadioStation,
            playerConnection: PlayerConnection,
        ) {
            repository.recordPlayed(station)
            playerConnection.playQueue(
                ListQueue(
                    title = station.name,
                    items = listOf(station.toMediaItem()),
                    startIndex = 0,
                ),
            )
        }

        fun toggleFavorite(station: RadioStation) {
            repository.toggleFavorite(station)
        }

        fun addCustomStation(
            name: String,
            streamUrl: String,
        ) {
            repository.addCustomStation(name = name, streamUrl = streamUrl)
            _localState.update {
                it.copy(
                    query = "",
                    category = LiveRadioCategory.Favorites,
                    errorMessage = null,
                )
            }
        }
    }
