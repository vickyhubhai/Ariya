/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.menu.youtube.artist

import android.content.Intent
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.library.HiddenContentRepository
import moe.rukamori.archivetune.library.HiddenList
import moe.rukamori.archivetune.releases.NewReleases
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import com.ariya.music.R
import moe.rukamori.archivetune.db.entities.Artist
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.playback.queues.YouTubeQueue
import moe.rukamori.archivetune.ui.component.MenuSurfaceSection
import moe.rukamori.archivetune.ui.component.NewAction
import moe.rukamori.archivetune.ui.component.NewActionGrid
import moe.rukamori.archivetune.ui.component.NewMenuItem
import moe.rukamori.archivetune.utils.SpeedDialPin
import moe.rukamori.archivetune.utils.serializeSpeedDialPins
import moe.rukamori.archivetune.utils.toggleSpeedDialPin

@Composable
internal fun YouTubeArtistMenuActionGrid(
    artist: ArtistItem,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return
    MenuSurfaceSection {
        NewActionGrid(
            actions =
                buildList {
                    artist.radioEndpoint?.let { watchEndpoint ->
                        add(
                            NewAction(
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.radio),
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                text = stringResource(R.string.start_radio),
                                onClick = {
                                    playerConnection.playQueue(YouTubeQueue(watchEndpoint))
                                    onDismiss()
                                },
                            ),
                        )
                    }

                    artist.shuffleEndpoint?.let { watchEndpoint ->
                        add(
                            NewAction(
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.shuffle),
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                text = stringResource(R.string.shuffle),
                                onClick = {
                                    playerConnection.playQueue(YouTubeQueue(watchEndpoint))
                                    onDismiss()
                                },
                            ),
                        )
                    }

                    add(
                        NewAction(
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_share),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            text = stringResource(R.string.share),
                            onClick = {
                                val intent =
                                    Intent().apply {
                                        action = Intent.ACTION_SEND
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, artist.shareLink)
                                    }
                                context.startActivity(Intent.createChooser(intent, null))
                                onDismiss()
                            },
                        ),
                    )
                },
        )
    }
}

@Composable
internal fun YouTubeArtistMenuOptions(
    artist: ArtistItem,
    libraryArtist: Artist?,
    isInSpeedDial: Boolean,
    speedDialPins: List<SpeedDialPin>,
    artistPin: SpeedDialPin,
    onSpeedDialSongIdsChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val database = LocalDatabase.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val hidden by HiddenContentRepository.state.collectAsStateWithLifecycle()
    val followed by NewReleases.followed.collectAsStateWithLifecycle()
    val isHidden = hidden.hidesArtist(artist.title, artist.id)
    val isFollowed = followed.any { it.browseId == artist.id }
    val actionCount = 4
    MenuSurfaceSection {
        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        if (libraryArtist?.artist?.bookmarkedAt !=
                            null
                        ) {
                            stringResource(R.string.subscribed)
                        } else {
                            stringResource(R.string.subscribe)
                        },
                )
            },
            leadingContent = {
                Icon(
                    painter =
                        painterResource(
                            if (libraryArtist?.artist?.bookmarkedAt != null) {
                                R.drawable.subscribed
                            } else {
                                R.drawable.subscribe
                            },
                        ),
                    contentDescription = null,
                )
            },
            onClick = {
                database.query {
                    val libraryArtist = libraryArtist
                    if (libraryArtist != null) {
                        update(libraryArtist.artist.toggleLike())
                    } else {
                        insert(
                            ArtistEntity(
                                id = artist.id,
                                name = artist.title,
                                channelId = artist.channelId,
                                thumbnailUrl = artist.thumbnail,
                            ).toggleLike(),
                        )
                    }
                }
            },
            index = 0,
            count = actionCount,
        )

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
                coroutineScope.launch {
                    if (!isInSpeedDial) {
                        withContext(Dispatchers.IO) {
                            database.transaction {
                                insert(
                                    ArtistEntity(
                                        id = artist.id,
                                        name = artist.title,
                                        channelId = artist.channelId,
                                        thumbnailUrl = artist.thumbnail,
                                    ),
                                )
                            }
                        }
                    }

                    val updatedPins = toggleSpeedDialPin(speedDialPins, artistPin)
                    onSpeedDialSongIdsChange(serializeSpeedDialPins(updatedPins))
                    onDismiss()
                }
            },
            index = 1,
            count = actionCount,
        )

        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        stringResource(
                            if (isFollowed) R.string.unfollow_artist else R.string.follow_artist,
                        ),
                )
            },
            leadingContent = {
                Icon(
                    painter = painterResource(R.drawable.new_release),
                    contentDescription = null,
                )
            },
            onClick = {
                onDismiss()
                if (isFollowed) {
                    NewReleases.unfollow(context, artist.id)
                } else {
                    NewReleases.follow(context, artist.id, artist.title, artist.thumbnail)
                }
            },
            index = 2,
            count = actionCount,
        )

        NewMenuItem(
            headlineContent = {
                Text(
                    text =
                        stringResource(
                            if (isHidden) R.string.hidden_play_artist_again else R.string.hidden_dont_play_artist,
                        ),
                )
            },
            leadingContent = {
                Icon(
                    painter = painterResource(if (isHidden) R.drawable.artist else R.drawable.block),
                    contentDescription = null,
                )
            },
            onClick = {
                onDismiss()
                coroutineScope.launch {
                    if (isHidden) {
                        HiddenContentRepository.unhideArtist(context, HiddenList.normalize(artist.title))
                    } else {
                        HiddenContentRepository.hideArtist(context, artist.title, artist.id)
                    }
                }
            },
            index = 3,
            count = actionCount,
        )
    }
}




