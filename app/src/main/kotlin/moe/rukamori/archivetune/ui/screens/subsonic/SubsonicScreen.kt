/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Subsonic / Navidrome browser adapted to Ariya design system
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.subsonic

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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.ariya.music.R
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

@Composable
fun SubsonicScreen(
    navController: NavController,
    viewModel: SubsonicViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.selectedTitle ?: stringResource(R.string.subsonic_title),
                        fontFamily = LocalArchiveTuneFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (state.selectedTitle != null) {
                                viewModel.clearSelection()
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
                actions = {
                    if (state.server != null) {
                        TextButton(onClick = viewModel::disconnect) {
                            Text(stringResource(R.string.subsonic_disconnect))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { innerPadding ->
        val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
        val server = state.server

        if (server == null) {
            SubsonicConnectCard(
                connecting = state.connecting,
                error = state.error,
                onConnect = viewModel::connect,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding(), bottom = bottomInset)
                        .padding(20.dp),
            )
            return@Scaffold
        }

        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomInset + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "subsonic_status") {
                Text(
                    text =
                        stringResource(
                            R.string.subsonic_connected_as,
                            server.user,
                            server.serverType ?: "Subsonic",
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            item(key = "subsonic_search") {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::onQueryChange,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.subsonic_search_hint)) },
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

            if (state.query.isBlank() && state.selectedTitle == null) {
                item(key = "subsonic_tabs") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = state.tab == SubsonicTab.ALBUMS,
                                onClick = { viewModel.selectTab(SubsonicTab.ALBUMS) },
                                label = { Text(stringResource(R.string.subsonic_albums)) },
                            )
                        }
                        item {
                            FilterChip(
                                selected = state.tab == SubsonicTab.ARTISTS,
                                onClick = { viewModel.selectTab(SubsonicTab.ARTISTS) },
                                label = { Text(stringResource(R.string.subsonic_artists)) },
                            )
                        }
                        item {
                            FilterChip(
                                selected = state.tab == SubsonicTab.PLAYLISTS,
                                onClick = { viewModel.selectTab(SubsonicTab.PLAYLISTS) },
                                label = { Text(stringResource(R.string.subsonic_playlists)) },
                            )
                        }
                        item {
                            FilterChip(
                                selected = state.tab == SubsonicTab.RANDOM,
                                onClick = { viewModel.selectTab(SubsonicTab.RANDOM) },
                                label = { Text(stringResource(R.string.subsonic_random)) },
                            )
                        }
                    }
                }
            }

            when {
                state.loading -> {
                    item(key = "subsonic_loading") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                state.error != null -> {
                    item(key = "subsonic_error") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                            Button(onClick = viewModel::loadCurrentTab) {
                                Text(stringResource(R.string.retry_button))
                            }
                        }
                    }
                }

                state.songs.isNotEmpty() -> {
                    itemsIndexed(state.songs, key = { index, s -> "${s.id}_$index" }) { index, song ->
                        SubsonicRow(
                            title = song.title,
                            subtitle =
                                listOfNotNull(
                                    song.artist.takeIf { it.isNotBlank() },
                                    song.suffix?.uppercase(),
                                    song.bitRate?.let { "$it kbps" },
                                ).joinToString(" · "),
                            coverUrl = viewModel.coverUrl(song.coverId),
                            fallbackIcon = R.drawable.music_note,
                            onClick = {
                                viewModel.playTracks(
                                    tracks = state.songs,
                                    startIndex = index,
                                    queueTitle = state.selectedTitle ?: server.serverType ?: "Subsonic",
                                    playerConnection = playerConnection,
                                )
                            },
                        )
                    }
                }

                state.tab == SubsonicTab.ALBUMS -> {
                    items(state.albums, key = { it.id }) { album ->
                        SubsonicRow(
                            title = album.name,
                            subtitle =
                                listOfNotNull(
                                    album.artist.takeIf { it.isNotBlank() },
                                    album.year?.toString(),
                                    "${album.songCount} tracks".takeIf { album.songCount > 0 },
                                ).joinToString(" · "),
                            coverUrl = viewModel.coverUrl(album.coverId),
                            fallbackIcon = R.drawable.album,
                            onClick = { viewModel.openAlbum(album) },
                        )
                    }
                }

                state.tab == SubsonicTab.ARTISTS -> {
                    items(state.artists, key = { it.id }) { artist ->
                        SubsonicRow(
                            title = artist.name,
                            subtitle = "${artist.albumCount} albums",
                            coverUrl = viewModel.coverUrl(artist.coverId),
                            fallbackIcon = R.drawable.artist,
                            onClick = { viewModel.onQueryChange(artist.name) },
                        )
                    }
                }

                state.tab == SubsonicTab.PLAYLISTS -> {
                    items(state.playlists, key = { it.id }) { playlist ->
                        SubsonicRow(
                            title = playlist.name,
                            subtitle = "${playlist.songCount} tracks",
                            coverUrl = viewModel.coverUrl(playlist.coverId),
                            fallbackIcon = R.drawable.queue_music,
                            onClick = { viewModel.openPlaylist(playlist) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubsonicConnectCard(
    connecting: Boolean,
    error: String?,
    onConnect: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var address by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val colors = LocalYumaColors.current
    val shape = RoundedCornerShape(22.dp)

    Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .yumaGlassCard(shape = shape, backgroundColor = colors.glassBackground, borderColor = colors.glassBorder)
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.subsonic_title),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = LocalArchiveTuneFontFamily.current,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.subsonic_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(stringResource(R.string.subsonic_server_address)) },
                placeholder = { Text(stringResource(R.string.subsonic_server_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                label = { Text(stringResource(R.string.subsonic_username)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(R.string.subsonic_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            if (!error.isNullOrBlank()) {
                Text(text = error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { onConnect(address, user, password) },
                enabled = !connecting && address.isNotBlank() && user.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (connecting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.subsonic_connect))
                }
            }
        }
    }
}

@Composable
private fun SubsonicRow(
    title: String,
    subtitle: String,
    coverUrl: String?,
    fallbackIcon: Int,
    onClick: () -> Unit,
) {
    val colors = LocalYumaColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onClick)
                .yumaGlassCard(shape = shape, backgroundColor = colors.glassBackground, borderColor = colors.glassBorder)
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
                painter = painterResource(fallbackIcon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            if (!coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = LocalArchiveTuneFontFamily.current,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
