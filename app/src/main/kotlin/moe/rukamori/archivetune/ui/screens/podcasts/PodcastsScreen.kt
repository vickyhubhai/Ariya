/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.podcasts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.ariya.music.R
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
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import moe.rukamori.archivetune.podcasts.PodcastEpisode
import moe.rukamori.archivetune.podcasts.PodcastShow
import moe.rukamori.archivetune.podcasts.PodcastShowPage
import moe.rukamori.archivetune.podcasts.PodcastsRepository
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import javax.inject.Inject

data class PodcastsUiState(
    val query: String = "",
    val selectedTopic: String = "Subscriptions",
    val shows: List<PodcastShow> = emptyList(),
    val subscriptions: List<PodcastShow> = emptyList(),
    val activeShowPage: PodcastShowPage? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class PodcastsViewModel
    @Inject
    constructor(
        private val repository: PodcastsRepository,
    ) : ViewModel() {
        private val _local = MutableStateFlow(PodcastsUiState())
        val uiState: StateFlow<PodcastsUiState> =
            combine(_local, repository.subscriptions) { s, subs ->
                s.copy(subscriptions = subs)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = PodcastsUiState(subscriptions = repository.subscriptions.value),
            )

        private var job: Job? = null

        init {
            selectTopic("Music history")
        }

        fun selectTopic(topic: String) {
            _local.update { it.copy(selectedTopic = topic, activeShowPage = null, error = null) }
            if (topic == "Subscriptions") return
            loadShows(topic)
        }

        fun onQueryChange(query: String) {
            _local.update { it.copy(query = query, activeShowPage = null, error = null) }
            if (query.isBlank()) {
                selectTopic(_local.value.selectedTopic.takeIf { it != "Subscriptions" } ?: "Music history")
            } else {
                loadShows(query.trim(), debounced = true)
            }
        }

        private fun loadShows(
            query: String,
            debounced: Boolean = false,
        ) {
            job?.cancel()
            job =
                viewModelScope.launch {
                    if (debounced) delay(350L)
                    _local.update { it.copy(loading = true, error = null) }
                    try {
                        val shows = repository.searchShows(query)
                        _local.update { it.copy(shows = shows, loading = false) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _local.update { it.copy(loading = false, error = e.message ?: "Unable to load podcasts") }
                    }
                }
        }

        fun openShow(show: PodcastShow) {
            job?.cancel()
            job =
                viewModelScope.launch {
                    _local.update { it.copy(loading = true, error = null) }
                    try {
                        val page = repository.loadFeed(show.id)
                        _local.update { it.copy(activeShowPage = page, loading = false) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        _local.update { it.copy(loading = false, error = e.message ?: "Unable to load feed") }
                    }
                }
        }

        fun closeShow() {
            _local.update { it.copy(activeShowPage = null, error = null) }
        }

        fun toggleSubscription(show: PodcastShow) {
            repository.toggleSubscription(show)
        }

        fun playEpisode(
            episodes: List<PodcastEpisode>,
            startIndex: Int,
            showTitle: String,
            playerConnection: PlayerConnection,
        ) {
            val items = episodes.map(repository::toMediaItem)
            playerConnection.playQueue(
                ListQueue(
                    title = showTitle,
                    items = items,
                    startIndex = startIndex.coerceIn(0, items.lastIndex),
                ),
            )
        }
    }

@Composable
fun PodcastsScreen(
    navController: NavController,
    viewModel: PodcastsViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalYumaColors.current
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.activeShowPage?.show?.title ?: stringResource(R.string.podcasts_title),
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (state.activeShowPage != null) {
                                viewModel.closeShow()
                            } else {
                                navController.navigateUp()
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.back_button_desc),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomInset + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val activePage = state.activeShowPage
            if (activePage == null) {
                item(key = "podcasts_search") {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::onQueryChange,
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.podcasts_search_hint)) },
                        leadingIcon = { Icon(painterResource(R.drawable.search), contentDescription = null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onQueryChange("") }) {
                                    Icon(painterResource(R.drawable.close), contentDescription = null)
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (state.query.isBlank()) {
                    item(key = "podcasts_chips") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = state.selectedTopic == "Subscriptions",
                                    onClick = { viewModel.selectTopic("Subscriptions") },
                                    label = { Text(stringResource(R.string.podcasts_subscriptions)) },
                                )
                            }
                            items(PodcastsRepository.TOPICS, key = { it }) { topic ->
                                FilterChip(
                                    selected = state.selectedTopic == topic,
                                    onClick = { viewModel.selectTopic(topic) },
                                    label = { Text(topic) },
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "show_header") {
                    val isSub = state.subscriptions.any { it.id == activePage.show.id }
                    val shape = RoundedCornerShape(18.dp)
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .yumaGlassCard(shape = shape, backgroundColor = colors.glassBackground, borderColor = colors.glassBorder)
                                .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(
                                model = activePage.show.thumbnailUrl,
                                contentDescription = activePage.show.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activePage.show.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (activePage.show.author.isNotBlank()) {
                                    Text(activePage.show.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (isSub) {
                                OutlinedButton(onClick = { viewModel.toggleSubscription(activePage.show) }) {
                                    Text(stringResource(R.string.podcasts_subscribed))
                                }
                            } else {
                                Button(onClick = { viewModel.toggleSubscription(activePage.show) }) {
                                    Text(stringResource(R.string.podcasts_subscribe))
                                }
                            }
                        }
                        activePage.show.description?.let { desc ->
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            when {
                state.loading -> {
                    item(key = "podcasts_loading") {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }

                state.error != null -> {
                    item(key = "podcasts_error") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                            Button(onClick = { viewModel.selectTopic(state.selectedTopic) }) {
                                Text(stringResource(R.string.retry_button))
                            }
                        }
                    }
                }

                activePage != null -> {
                    itemsIndexed(activePage.episodes, key = { index, ep -> "${ep.id}_$index" }) { index, ep ->
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .clickable {
                                        viewModel.playEpisode(activePage.episodes, index, activePage.show.title, playerConnection)
                                    }
                                    .yumaGlassCard(shape = shape, backgroundColor = colors.glassBackground, borderColor = colors.glassBorder)
                                    .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ep.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                val meta = listOfNotNull(ep.published, ep.durationText).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(painterResource(R.drawable.play), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                else -> {
                    val list = if (state.query.isBlank() && state.selectedTopic == "Subscriptions") state.subscriptions else state.shows
                    items(list, key = { it.id }) { show ->
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .clickable { viewModel.openShow(show) }
                                    .yumaGlassCard(shape = shape, backgroundColor = colors.glassBackground, borderColor = colors.glassBorder)
                                    .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = show.thumbnailUrl,
                                contentDescription = show.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(show.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (show.author.isNotBlank()) {
                                    Text(show.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
