/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.menu.song

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ariya.music.R
import moe.rukamori.archivetune.aicontentfilter.MarkedAiArtist
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.library.HiddenContentRepository
import moe.rukamori.archivetune.library.HiddenList
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.spotify.SpotifyPageTargets
import moe.rukamori.archivetune.ui.component.BottomSheetPageState
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.main.LocalSnackbarHostState
import moe.rukamori.archivetune.ui.main.LocalSyncUtils
import moe.rukamori.archivetune.ui.utils.ShowMediaInfo
import moe.rukamori.archivetune.ui.utils.isArtistInMarkedList
import moe.rukamori.archivetune.ui.utils.showDislikeUndoSnackbar
import moe.rukamori.archivetune.utils.RingtoneSetter
import moe.rukamori.archivetune.utils.SpeedDialPin
import moe.rukamori.archivetune.utils.serializeSpeedDialPins
import moe.rukamori.archivetune.utils.toggleSpeedDialPin

@Composable
internal fun SongMenuLibraryAndSpeedDialSection(
    song: Song,
    isLocalSong: Boolean,
    isInSpeedDial: Boolean,
    songPin: SpeedDialPin,
    speedDialPins: List<SpeedDialPin>,
    database: MusicDatabase,
    onSpeedDialSongIdsChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val playerConnection = LocalPlayerConnection.current
    val syncUtils = LocalSyncUtils.current
    val snackbarHostState = LocalSnackbarHostState.current
    val fallbackScope = rememberCoroutineScope()
    val snackbarScope = playerConnection?.scope ?: fallbackScope
    val dislikedIds by (playerConnection?.dislikedIds ?: remember { MutableStateFlow<Set<String>>(emptySet()) }).collectAsStateWithLifecycle()
    val isDisliked = song.id in dislikedIds
    val dislikedTrackText = stringResource(R.string.disliked_track)
    val undoText = stringResource(R.string.undo)
    val primaryArtist = remember(song.artists) { song.artists.firstOrNull { it.name.isNotBlank() } }
    val markedAiArtists by (playerConnection?.markedAiArtists ?: remember { MutableStateFlow<List<MarkedAiArtist>>(emptyList()) }).collectAsStateWithLifecycle()
    val hasMarkAiAction = playerConnection != null && primaryArtist != null
    val isMarkedAi = primaryArtist != null && isArtistInMarkedList(markedAiArtists, primaryArtist.id, primaryArtist.name)
    val markedArtistText = primaryArtist?.let { stringResource(R.string.ai_content_filter_artist_marked, it.name) }.orEmpty()
    val context = LocalContext.current
    val hidden by HiddenContentRepository.state.collectAsStateWithLifecycle()
    val isSongHidden = hidden.hidesSong(song.id)
    val isArtistHidden = primaryArtist != null && hidden.hidesArtist(primaryArtist.name, primaryArtist.id)

    val baseCount = (if (!isLocalSong) 3 else 2) + (if (hasMarkAiAction) 1 else 0)
    val hiddenActionCount = 1 + (if (primaryArtist != null) 1 else 0)
    val sectionCount = baseCount + hiddenActionCount
    MenuSurfaceSection {
        if (!isLocalSong) {
            NewMenuItem(
                headlineContent = {
                    Text(
                        text =
                            stringResource(
                                if (song.song.inLibrary == null) {
                                    R.string.add_to_library
                                } else {
                                    R.string.remove_from_library
                                },
                            ),
                    )
                },
                leadingContent = {
                    Icon(
                        painter =
                            painterResource(
                                if (song.song.inLibrary == null) {
                                    R.drawable.library_add
                                } else {
                                    R.drawable.library_add_check
                                },
                            ),
                        contentDescription = null,
                    )
                },
                onClick = {
                    onDismiss()
                    database.query {
                        update(song.song.toggleLibrary())
                    }
                },
                index = 0,
                count = sectionCount,
            )
        }

        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        stringResource(
                            if (isInSpeedDial) {
                                R.string.remove_from_speed_dial
                            } else {
                                R.string.pin_to_speed_dial
                            },
                        ),
                )
            },
            leadingContent = {
                Icon(
                    painter = painterResource(if (isInSpeedDial) R.drawable.bookmark_filled else R.drawable.bookmark),
                    contentDescription = null,
                )
            },
            onClick = {
                val updatedPins = toggleSpeedDialPin(speedDialPins, songPin)
                onSpeedDialSongIdsChange(serializeSpeedDialPins(updatedPins))
                onDismiss()
            },
            index = if (!isLocalSong) 1 else 0,
            count = sectionCount,
        )

        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        stringResource(
                            if (isDisliked) R.string.remove_dislike else R.string.dislike,
                        ),
                )
            },
            leadingContent = {
                Icon(
                    imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                    contentDescription = null,
                )
            },
            onClick = {
                val targetDisliked = !isDisliked
                if (playerConnection != null) {
                    playerConnection.setDislike(song.id, targetDisliked)
                } else {
                    syncUtils.dislikeSong(song.id, targetDisliked)
                }
                onDismiss()
                if (targetDisliked) {
                    showDislikeUndoSnackbar(
                        scope = snackbarScope,
                        snackbarHostState = snackbarHostState,
                        message = dislikedTrackText,
                        undoLabel = undoText,
                        onUndo = {
                            if (playerConnection != null) {
                                playerConnection.setDislike(song.id, false)
                            } else {
                                syncUtils.dislikeSong(song.id, false)
                            }
                        },
                    )
                }
            },
            index = if (!isLocalSong) 2 else 1,
            count = sectionCount,
        )

        if (playerConnection != null && primaryArtist != null) {
            NewMenuItem(
                headlineContent = {
                    Text(
                        text =
                            stringResource(
                                if (isMarkedAi) {
                                    R.string.ai_content_filter_unmark_artist
                                } else {
                                    R.string.ai_content_filter_mark_artist
                                },
                            ),
                    )
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(if (isMarkedAi) R.drawable.block else R.drawable.auto_awesome),
                        contentDescription = null,
                    )
                },
                onClick = {
                    val targetMarked = !isMarkedAi
                    if (targetMarked) {
                        playerConnection.markArtistAsAi(primaryArtist.id, primaryArtist.name)
                    } else {
                        playerConnection.unmarkArtistAsAi(primaryArtist.id, primaryArtist.name)
                    }
                    onDismiss()
                    if (targetMarked) {
                        showDislikeUndoSnackbar(
                            scope = snackbarScope,
                            snackbarHostState = snackbarHostState,
                            message = markedArtistText,
                            undoLabel = undoText,
                            onUndo = {
                                playerConnection.unmarkArtistAsAi(primaryArtist.id, primaryArtist.name)
                            },
                        )
                    }
                },
                index = if (!isLocalSong) 3 else 2,
                count = sectionCount,
            )
        }

        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        stringResource(
                            if (isSongHidden) R.string.hidden_suggest_again else R.string.hidden_not_interested,
                        ),
                )
            },
            leadingContent = {
                Icon(
                    painter = painterResource(if (isSongHidden) R.drawable.visibility else R.drawable.visibility_off),
                    contentDescription = null,
                )
            },
            onClick = {
                onDismiss()
                fallbackScope.launch {
                    if (isSongHidden) {
                        HiddenContentRepository.unhideSong(context, song.id)
                    } else {
                        HiddenContentRepository.hideSong(
                            context = context,
                            videoId = song.id,
                            title = song.title,
                            artist = song.artists.joinToString(", ") { it.name },
                            thumbnailUrl = song.thumbnailUrl,
                        )
                    }
                }
            },
            index = baseCount,
            count = sectionCount,
        )

        if (primaryArtist != null) {
            NewMenuItem(
                headlineContent = {
                    Text(
                        text =
                            stringResource(
                                if (isArtistHidden) {
                                    R.string.hidden_play_artist_again
                                } else {
                                    R.string.hidden_dont_play_artist
                                },
                            ),
                    )
                },
                leadingContent = {
                    Icon(
                        painter = painterResource(if (isArtistHidden) R.drawable.artist else R.drawable.block),
                        contentDescription = null,
                    )
                },
                onClick = {
                    onDismiss()
                    fallbackScope.launch {
                        if (isArtistHidden) {
                            HiddenContentRepository.unhideArtist(context, HiddenList.normalize(primaryArtist.name))
                        } else {
                            HiddenContentRepository.hideArtist(context, primaryArtist.name, primaryArtist.id)
                        }
                    }
                },
                index = baseCount + 1,
                count = sectionCount,
            )
        }
    }
}

@Composable
internal fun SongMenuArtistAndAlbumSection(
    songId: String,
    splitArtists: List<SongMenuSplitArtist>,
    albumId: String?,
    albumTitle: String?,
    database: MusicDatabase,
    context: Context,
    navController: NavController,
    onDismiss: () -> Unit,
    onShowSelectArtistDialog: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(songId) {
        splitArtists.mapNotNull { it.originalArtist }.take(4).forEach { artist ->
            launch { SpotifyPageTargets.artistId(songId, artist.id, artist.name, database) }
        }
        if (albumId != null) {
            launch { SpotifyPageTargets.albumId(songId, albumId, albumTitle, splitArtists.firstOrNull()?.name, database) }
        }
    }
    val navItemCount = 1 + (if (albumId != null) 1 else 0)
    MenuSurfaceSection {
        NewMenuItem(
            headlineContent = { Text(text = stringResource(R.string.view_artist)) },
            leadingContent = {
                Icon(
                    painter = painterResource(R.drawable.artist),
                    contentDescription = null,
                )
            },
            onClick = {
                val artist = splitArtists.singleOrNull()?.originalArtist
                if (artist != null) {
                    openArtistPage(scope, context, database, navController, songId, artist, onOpened = onDismiss)
                } else {
                    onShowSelectArtistDialog()
                }
            },
            index = 0,
            count = navItemCount,
        )

        if (albumId != null) {
            NewMenuItem(
                headlineContent = { Text(text = stringResource(R.string.view_album)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.album),
                        contentDescription = null,
                    )
                },
                onClick = {
                    scope.launch {
                        val target =
                            SpotifyPageTargets.albumId(
                                songId = songId,
                                albumId = albumId,
                                albumTitle = albumTitle,
                                artistName = splitArtists.firstOrNull()?.name,
                                database = database,
                            )
                        if (target == null) {
                            Toast.makeText(context, R.string.page_not_found_on_youtube, Toast.LENGTH_SHORT).show()
                        } else {
                            navController.navigate("album/$target")
                            onDismiss()
                        }
                    }
                },
                index = 1,
                count = navItemCount,
            )
        }
    }
}

internal fun openArtistPage(
    scope: CoroutineScope,
    context: Context,
    database: MusicDatabase,
    navController: NavController,
    songId: String,
    artist: ArtistEntity,
    onOpened: () -> Unit,
) {
    scope.launch {
        val target = SpotifyPageTargets.artistId(songId, artist.id, artist.name, database)
        if (target == null) {
            Toast.makeText(context, R.string.page_not_found_on_youtube, Toast.LENGTH_SHORT).show()
        } else {
            navController.navigate("artist/$target")
            onOpened()
        }
    }
}

@Composable
internal fun SongMenuRefetchAndDetailsSection(
    song: Song,
    isLocalSong: Boolean,
    rotationAnimation: Float,
    database: MusicDatabase,
    coroutineScope: CoroutineScope,
    bottomSheetPageState: BottomSheetPageState,
    context: Context,
    onRotateRefetch: () -> Unit,
    onDismiss: () -> Unit,
) {
    val detailsIndex = if (!isLocalSong) 1 else 0
    val ringtoneAvailable by produceState(false, song.id) {
        value = withContext(Dispatchers.IO) { RingtoneSetter.canUse(context, song) }
    }
    var showRingtoneDialog by rememberSaveable { mutableStateOf(false) }
    val ringtoneIndex = detailsIndex + 1
    val infoItemCount = (if (!isLocalSong) 1 else 0) + 1 + (if (ringtoneAvailable) 1 else 0)
    MenuSurfaceSection {
        if (!isLocalSong) {
            NewMenuItem(
                headlineContent = { Text(text = stringResource(R.string.refetch)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.sync),
                        contentDescription = null,
                        modifier = Modifier.graphicsLayer(rotationZ = rotationAnimation),
                    )
                },
                onClick = {
                    onRotateRefetch()
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(listOf(song.id)).onSuccess {
                            val newSong = it.firstOrNull()
                            if (newSong != null) {
                                database.transaction {
                                    update(song, newSong.toMediaMetadata())
                                }
                            }
                        }
                    }
                },
                index = 0,
                count = infoItemCount,
            )
        }

        NewMenuItem(
            headlineContent = { Text(text = stringResource(R.string.details)) },
            leadingContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_about),
                    contentDescription = null,
                )
            },
            onClick = {
                onDismiss()
                bottomSheetPageState.show {
                    ShowMediaInfo(song.id)
                }
            },
            index = detailsIndex,
            count = infoItemCount,
        )

        if (ringtoneAvailable) {
            NewMenuItem(
                headlineContent = { Text(text = stringResource(R.string.set_as_ringtone)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.music_note),
                        contentDescription = null,
                    )
                },
                onClick = { showRingtoneDialog = true },
                index = ringtoneIndex,
                count = infoItemCount,
            )
        }
    }

    if (showRingtoneDialog) {
        val scope = rememberCoroutineScope()
        val kindLabels = listOf(
            RingtoneSetter.Kind.RINGTONE to stringResource(R.string.ringtone),
            RingtoneSetter.Kind.NOTIFICATION to stringResource(R.string.notification_sound),
            RingtoneSetter.Kind.ALARM to stringResource(R.string.alarm_sound),
        )
        AlertDialog(
            onDismissRequest = { showRingtoneDialog = false },
            title = { Text(stringResource(R.string.set_as_ringtone)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    kindLabels.forEach { (kind, label) ->
                        TextButton(
                            onClick = {
                                showRingtoneDialog = false
                                if (!RingtoneSetter.allowed(context)) {
                                    Toast.makeText(
                                        context,
                                        R.string.ringtone_needs_permission,
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                            Uri.parse("package:${context.packageName}"),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                } else {
                                    scope.launch {
                                        val result = runCatching {
                                            RingtoneSetter.set(context, song, kind)
                                        }
                                        Toast.makeText(
                                            context,
                                            if (result.isSuccess) R.string.ringtone_set else R.string.ringtone_failed,
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                                onDismiss()
                            },
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showRingtoneDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}




