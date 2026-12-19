/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Live Radio browser adapted to Ariya design system
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.radio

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.ariya.music.R
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.radio.LiveRadioRepository
import moe.rukamori.archivetune.radio.RadioStation
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

@Composable
fun LiveRadioScreen(
    navController: NavController,
    viewModel: LiveRadioViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentMedia by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        AddRadioStreamDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, url ->
                viewModel.addCustomStation(name, url)
                showAddDialog = false
            },
        )
    }

    val favoriteIds = remember(state.favorites) { state.favorites.mapTo(HashSet()) { it.uuid } }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.live_radio_title),
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = navController::navigateUp) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.back_button_desc),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(
                            painter = painterResource(R.drawable.add),
                            contentDescription = stringResource(R.string.live_radio_add_stream),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { innerPadding ->
        val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomInset + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "radio_search") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.live_radio_search_hint)) },
                    leadingIcon = {
                        Icon(painter = painterResource(R.drawable.search), contentDescription = null)
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(painter = painterResource(R.drawable.close), contentDescription = null)
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                )
            }

            if (state.query.isBlank()) {
                item(key = "radio_chips") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            FilterChip(
                                selected = state.category == LiveRadioCategory.Favorites,
                                onClick = { viewModel.selectCategory(LiveRadioCategory.Favorites) },
                                label = { Text(stringResource(R.string.live_radio_favorites)) },
                            )
                        }
                        item {
                            FilterChip(
                                selected = state.category == LiveRadioCategory.Popular,
                                onClick = { viewModel.selectCategory(LiveRadioCategory.Popular) },
                                label = { Text(stringResource(R.string.live_radio_popular)) },
                            )
                        }
                        state.countryDisplayName?.let { countryName ->
                            item {
                                FilterChip(
                                    selected = state.category == LiveRadioCategory.Country,
                                    onClick = { viewModel.selectCategory(LiveRadioCategory.Country) },
                                    label = { Text(countryName) },
                                )
                            }
                        }
                        items(LiveRadioRepository.GENRE_TAGS, key = { it }) { tag ->
                            FilterChip(
                                selected = (state.category as? LiveRadioCategory.Genre)?.tag == tag,
                                onClick = { viewModel.selectCategory(LiveRadioCategory.Genre(tag)) },
                                label = { Text(tag.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                }
            }

            val isFavoritesView = state.query.isBlank() && state.category == LiveRadioCategory.Favorites
            when {
                isFavoritesView -> {
                    val displayed = (state.favorites + state.recent.filterNot { it.uuid in favoriteIds })
                    if (displayed.isEmpty()) {
                        item(key = "radio_fav_empty") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.live_radio_empty_favorites),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        items(displayed, key = { "fav:${it.uuid}" }) { station ->
                            RadioStationRow(
                                station = station,
                                isPlayingCurrent = currentMedia?.id == station.mediaId,
                                isFavorite = station.uuid in favoriteIds,
                                onPlay = { viewModel.playStation(station, playerConnection) },
                                onToggleFavorite = { viewModel.toggleFavorite(station) },
                            )
                        }
                    }
                }

                state.loading -> {
                    item(key = "radio_loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                state.errorMessage != null -> {
                    item(key = "radio_error") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.live_radio_load_failed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { viewModel.refresh() }) {
                                Text(stringResource(R.string.retry_button))
                            }
                        }
                    }
                }

                state.stations.isEmpty() -> {
                    item(key = "radio_empty") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.live_radio_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    items(state.stations, key = { it.uuid }) { station ->
                        RadioStationRow(
                            station = station,
                            isPlayingCurrent = currentMedia?.id == station.mediaId,
                            isFavorite = station.uuid in favoriteIds,
                            onPlay = { viewModel.playStation(station, playerConnection) },
                            onToggleFavorite = { viewModel.toggleFavorite(station) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioStationRow(
    station: RadioStation,
    isPlayingCurrent: Boolean,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onPlay)
                .yumaGlassCard(
                    shape = shape,
                    backgroundColor =
                        if (isPlayingCurrent) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        } else {
                            colors.glassBackground
                        },
                    borderColor =
                        if (isPlayingCurrent) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            colors.glassBorder
                        },
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.radio),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            if (!station.favicon.isNullOrBlank()) {
                AsyncImage(
                    model = station.favicon,
                    contentDescription = station.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = LocalArchiveTuneFontFamily.current,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPlayingCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isPlayingCurrent) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            if (station.details.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = station.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(onClick = onToggleFavorite) {
            Icon(
                painter = painterResource(if (isFavorite) R.drawable.favorite else R.drawable.favorite_border),
                contentDescription = null,
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AddRadioStreamDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.live_radio_add_stream)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.live_radio_add_name_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = false
                    },
                    singleLine = true,
                    isError = urlError,
                    placeholder = { Text(stringResource(R.string.live_radio_add_url_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (urlError) {
                    Text(
                        text = stringResource(R.string.live_radio_invalid_url),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (LiveRadioRepository.isValidStreamUrl(url)) {
                        onAdd(name, url)
                    } else {
                        urlError = true
                    }
                },
            ) {
                Text(stringResource(R.string.add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
