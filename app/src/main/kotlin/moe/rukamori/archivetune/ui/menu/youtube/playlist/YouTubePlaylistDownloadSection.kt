/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.menu.youtube.playlist

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ariya.music.R
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.utils.completed
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.ui.utils.HeaderDownloadItem
import moe.rukamori.archivetune.ui.utils.sendAddMissingDownloads

@Composable
internal fun YouTubePlaylistDownloadSection(
    downloadState: Int,
    songs: List<SongItem>,
    playlist: PlaylistItem,
    downloads: Map<String, Download>,
    coroutineScope: CoroutineScope,
    context: Context,
    onShowRemoveDownloadDialog: () -> Unit,
) {
    val (playbackSource) = moe.rukamori.archivetune.utils.rememberEnumPreference(
        moe.rukamori.archivetune.constants.PlaybackSourceKey,
        defaultValue = moe.rukamori.archivetune.constants.PlaybackSource.YT_MUSIC,
    )
    val showFlacBatch = playbackSource == moe.rukamori.archivetune.constants.PlaybackSource.FLAC
    val itemCount = if (showFlacBatch) 2 else 1
    MenuSurfaceSection {
        when (downloadState) {
            Download.STATE_COMPLETED -> {
                NewMenuItem(
                    headlineContent = {
                        Text(
                            text = stringResource(R.string.remove_download),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.offline),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = onShowRemoveDownloadDialog,
                    index = 0,
                    count = itemCount,
                )
            }

            Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                NewMenuItem(
                    headlineContent = { Text(text = stringResource(R.string.downloading)) },
                    leadingContent = {
                        CircularWavyProgressIndicator(
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    onClick = onShowRemoveDownloadDialog,
                    index = 0,
                    count = itemCount,
                )
            }

            else -> {
                NewMenuItem(
                    headlineContent = { Text(text = stringResource(R.string.action_download)) },
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.download),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        coroutineScope.launch {
                            songs
                                .ifEmpty {
                                    withContext(Dispatchers.IO) {
                                        YouTube
                                            .playlist(playlist.id)
                                            .completed()
                                            .getOrNull()
                                            ?.songs
                                            .orEmpty()
                                    }
                                }.let { playlistSongs ->
                                    sendAddMissingDownloads(
                                        context = context,
                                        songs =
                                            playlistSongs.map { song ->
                                                HeaderDownloadItem(
                                                    id = song.id,
                                                    title = song.title,
                                                )
                                            },
                                        downloads = downloads,
                                    )
                                }
                        }
                    },
                    index = 0,
                    count = itemCount,
                )
            }
        }
        if (showFlacBatch) {
            NewMenuItem(
                headlineContent = { Text(text = stringResource(R.string.download_flac)) },
                supportingContent = { Text(text = stringResource(R.string.lossless_flac_desc)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.download),
                        contentDescription = null,
                    )
                },
                onClick = {
                    coroutineScope.launch {
                        val playlistSongs = songs.ifEmpty {
                            withContext(Dispatchers.IO) {
                                YouTube
                                    .playlist(playlist.id)
                                    .completed()
                                    .getOrNull()
                                    ?.songs
                                    .orEmpty()
                            }
                        }
                        moe.rukamori.archivetune.download.FlacDownloader.downloadFlacBatch(
                            context = context,
                            tracks = playlistSongs.map { song ->
                                moe.rukamori.archivetune.download.FlacBatchTrack(
                                    songId = song.id,
                                    title = song.title,
                                    artist = song.artists.joinToString(", ") { it.name },
                                    album = song.album?.name.orEmpty(),
                                )
                            },
                        )
                    }
                },
                index = 1,
                count = itemCount,
            )
        }
    }
}




