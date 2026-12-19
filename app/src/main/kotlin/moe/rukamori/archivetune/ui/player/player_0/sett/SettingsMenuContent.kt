package moe.rukamori.archivetune.ui.player.player_0.sett

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import com.ariya.music.R
import moe.rukamori.archivetune.aicontentfilter.MarkedAiArtist
import moe.rukamori.archivetune.constants.SpeedDialSongIdsKey
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.main.LocalSnackbarHostState
import moe.rukamori.archivetune.ui.menu.rememberCastPlayerMenuAction
import moe.rukamori.archivetune.ui.player.player_0.buttons.PlayerAction
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.state.PlayerUiState
import moe.rukamori.archivetune.ui.state.UpdateState
import moe.rukamori.archivetune.ui.theme.LocalArchiveTuneFontFamily
import moe.rukamori.archivetune.ui.theme.yumaCombinedClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard
import moe.rukamori.archivetune.ui.utils.isArtistInMarkedList
import moe.rukamori.archivetune.ui.utils.showDislikeUndoSnackbar
import moe.rukamori.archivetune.utils.SpeedDialPin
import moe.rukamori.archivetune.utils.SpeedDialPinType
import moe.rukamori.archivetune.utils.parseSpeedDialPins
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.utils.serializeSpeedDialPins
import moe.rukamori.archivetune.utils.toggleSpeedDialPin

@Composable
fun SettingsMenuContent(
    state: PlayerUiState,
    updateState: UpdateState,
    onNavigateToAbout: () -> Unit,
    onNavigateToCustomization: () -> Unit,
    onNavigateToSleepTimer: () -> Unit,
    onNavigateToDetails: () -> Unit,
    onNavigateToCredits: () -> Unit = {},
    onNavigateToComments: () -> Unit = {},
    onNavigateToDownload: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSignalPath: () -> Unit = {},
    onCopyLog: () -> Unit = {},
    onOpenPlaybackSpeed: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onOpenRemixSheet: () -> Unit,
    onOpenOtherVersions: () -> Unit,
    onDismissRequest: () -> Unit,
    hasArtistId: Boolean,
    hasAlbumId: Boolean,
    onAction: (PlayerAction) -> Unit
) {
    val uriHandler = LocalUriHandler.current

    val (speedDialSongIds, onSpeedDialSongIdsChange) = rememberPreference(SpeedDialSongIdsKey, "")
    val speedDialPins = remember(speedDialSongIds) { parseSpeedDialPins(speedDialSongIds) }
    val songId = state.trackUrl
    val songPin = remember(songId) { SpeedDialPin(type = SpeedDialPinType.SONG, id = songId) }
    val isPinned = remember(speedDialPins, songPin) {
        speedDialPins.any { it.type == songPin.type && it.id == songPin.id }
    }
    val playerConnection = LocalPlayerConnection.current
    val snackbarHostState = LocalSnackbarHostState.current
    val fallbackScope = rememberCoroutineScope()
    val snackbarScope = playerConnection?.scope ?: fallbackScope
    val dislikedIds by (playerConnection?.dislikedIds ?: remember { MutableStateFlow<Set<String>>(emptySet()) }).collectAsStateWithLifecycle()
    val isDisliked = songId.isNotEmpty() && songId in dislikedIds
    val hasDislikeRow = songId.isNotEmpty() && playerConnection != null
    val dislikedTrackText = stringResource(R.string.disliked_track)
    val undoText = stringResource(R.string.undo)
    val mediaMetadata by (playerConnection?.mediaMetadata ?: remember { MutableStateFlow(null) }).collectAsStateWithLifecycle()
    val markedAiArtists by (playerConnection?.markedAiArtists ?: remember { MutableStateFlow<List<MarkedAiArtist>>(emptyList()) }).collectAsStateWithLifecycle()
    val primaryArtist = remember(mediaMetadata, state.artist, songId) {
        val fromMeta = mediaMetadata?.artists?.firstOrNull { it.name.isNotBlank() }
        if (fromMeta != null) {
            fromMeta.id to fromMeta.name
        } else {
            val fallback = state.artist.trim()
            if (songId.isNotEmpty() && fallback.isNotEmpty() && fallback != "Playback...") {
                null to fallback
            } else {
                null
            }
        }
    }
    val hasMarkAiRow = playerConnection != null && primaryArtist != null
    val isMarkedAi = primaryArtist != null && isArtistInMarkedList(markedAiArtists, primaryArtist.first, primaryArtist.second)
    val markedArtistText = primaryArtist?.let { stringResource(R.string.ai_content_filter_artist_marked, it.second) }.orEmpty()
    val vibrantColor = Color(state.vibrantColor)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MenuRowButton(
                iconRes = R.drawable.ic_share,
                onClick = { onAction(PlayerAction.Share) },
                modifier = Modifier.weight(1f)
            )

            val sleepTimerText by remember(state.sleepTimerRemainingSeconds) {
                derivedStateOf {
                    val totalSecs = state.sleepTimerRemainingSeconds
                    if (totalSecs != null && totalSecs > 0) {
                        val m = totalSecs / 60
                        val s = totalSecs % 60
                        "%02d:%02d".format(m, s)
                    } else null
                }
            }

            MenuRowButton(
                iconRes = R.drawable.ic_sleep_timer,
                timerText = sleepTimerText,
                isActive = sleepTimerText != null,
                vibrantColor = Color(state.vibrantColor),
                onClick = onNavigateToSleepTimer,
                modifier = Modifier.weight(1f)
            )
        }

        if (updateState is UpdateState.SoftUpdate) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .yumaCombinedClickable {
                        uriHandler.openUri(updateState.updateUrl)
                    }
                    .yumaGlassCard(
                        shape = RoundedCornerShape(SettingsDimensions.SegmentedCornerLarge),
                        backgroundColor = Color(0xFFB33A3A).copy(alpha = 0.8f),
                        borderColor = Color.White.copy(alpha = 0.2f),
                        strokeWidth = SettingsDimensions.GlassBorderThickness
                    )
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(id = R.drawable.download),
                        contentDescription = stringResource(R.string.update_button),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        val formattedVer = if (updateState.versionName.startsWith("v", ignoreCase = true)) updateState.versionName else "v${updateState.versionName}"
                        Text(text = stringResource(R.string.update_available_format, formattedVer), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = LocalArchiveTuneFontFamily.current)
                        Text(text = stringResource(R.string.update_download_prompt), color = Color.White.copy(alpha = SettingsDimensions.YumaRowSubtitleAlpha), fontSize = 12.sp, fontFamily = LocalArchiveTuneFontFamily.current)
                    }
                }
            }
        }

        val castAction = rememberCastPlayerMenuAction()
        val hasCast = castAction != null
        val showCreditsAndComments =
            songId.isNotBlank() && !songId.startsWith("local:") && !songId.startsWith("radio:")

        val totalRowCount = 12 +
            (if (hasCast) 1 else 0) +
            (if (showCreditsAndComments) 2 else 0) +
            (if (hasArtistId) 1 else 0) +
            (if (hasAlbumId) 1 else 0) +
            (if (hasDislikeRow) 1 else 0) +
            (if (hasMarkAiRow) 1 else 0)
        var currentRow = 0

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.interface_and_visuals),
            subtitle = stringResource(R.string.interface_and_visuals_desc),
            iconResId = R.drawable.ic_palette,
            onClick = onNavigateToCustomization,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.start_radio_title),
            subtitle = stringResource(R.string.start_radio_desc),
            iconResId = R.drawable.radio,
            onClick = { onAction(PlayerAction.StartRadio) },
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.add_to_playlist_title),
            subtitle = stringResource(R.string.add_to_playlist_desc),
            iconResId = R.drawable.playlist_add,
            onClick = onOpenAddToPlaylist,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        if (castAction != null) {
            CompactMenuRow(
                title = castAction.text,
                subtitle = stringResource(R.string.stream_to_chromecast),
                leadingContent = castAction.icon,
                onClick = castAction.onClick,
                showArrow = true,
                index = currentRow++,
                count = totalRowCount,
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))
        }

        CompactMenuRow(
            title = stringResource(R.string.download),
            subtitle = stringResource(R.string.save_track_offline),
            iconResId = R.drawable.download,
            onClick = onNavigateToDownload,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.track_details),
            subtitle = stringResource(R.string.track_details_desc),
            iconResId = R.drawable.ic_about,
            onClick = onNavigateToDetails,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        if (showCreditsAndComments) {
            CompactMenuRow(
                title = stringResource(R.string.song_credits),
                subtitle = stringResource(R.string.song_credits_subtitle),
                iconResId = R.drawable.person,
                onClick = onNavigateToCredits,
                showArrow = true,
                index = currentRow++,
                count = totalRowCount,
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

            CompactMenuRow(
                title = stringResource(R.string.song_comments),
                subtitle = stringResource(R.string.song_comments_subtitle),
                iconResId = R.drawable.ic_lyrics,
                onClick = onNavigateToComments,
                showArrow = true,
                index = currentRow++,
                count = totalRowCount,
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))
        }

        if (hasArtistId) {
            CompactMenuRow(
                title = stringResource(R.string.view_artist),
                subtitle = state.artist,
                iconResId = R.drawable.artist,
                onClick = {
                    onDismissRequest()
                    onAction(PlayerAction.OpenArtist)
                },
                showArrow = true,
                index = currentRow++,
                count = totalRowCount,
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))
        }

        if (hasAlbumId) {
            CompactMenuRow(
                title = stringResource(R.string.view_album),
                subtitle = state.album.orEmpty(),
                iconResId = R.drawable.album,
                onClick = {
                    onDismissRequest()
                    onAction(PlayerAction.OpenAlbum)
                },
                showArrow = true,
                index = currentRow++,
                count = totalRowCount,
            )

            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))
        }

        CompactMenuRow(
            title = stringResource(R.string.versions_remixes_title),
            subtitle = stringResource(R.string.versions_remixes_desc),
            iconResId = R.drawable.music_note,
            onClick = onOpenOtherVersions,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.audio_effects_remix_title),
            subtitle = stringResource(R.string.audio_effects_remix_desc),
            iconResId = R.drawable.graphic_eq,
            onClick = onOpenRemixSheet,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.equalizer),
            subtitle = stringResource(R.string.system_audio_effects),
            iconResId = R.drawable.equalizer,
            onClick = onOpenEqualizer,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.signal_path),
            subtitle = stringResource(R.string.signal_path_desc),
            iconResId = R.drawable.waves,
            onClick = onOpenSignalPath,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.copy_log),
            subtitle = stringResource(R.string.copy_log_desc),
            iconResId = R.drawable.copy,
            onClick = onCopyLog,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = stringResource(R.string.playback_speed_label),
            subtitle = stringResource(R.string.playback_speed_desc),
            iconResId = R.drawable.speed,
            onClick = onOpenPlaybackSpeed,
            showArrow = true,
            index = currentRow++,
            count = totalRowCount,
        )

        Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

        CompactMenuRow(
            title = if (isPinned) stringResource(R.string.unpin_track) else stringResource(R.string.pin_track),
            subtitle = if (isPinned) stringResource(R.string.remove_from_speed_dial_title) else stringResource(R.string.pin_to_speed_dial_title),
            iconResId = if (isPinned) R.drawable.bookmark_filled else R.drawable.bookmark,
            isActive = isPinned,
            activeIconTint = Color(state.vibrantColor),
            onClick = {
                val updated = toggleSpeedDialPin(speedDialPins, songPin)
                onSpeedDialSongIdsChange(serializeSpeedDialPins(updated))
            },
            index = currentRow++,
            count = totalRowCount,
        )

        if (hasDislikeRow) {
            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

            CompactMenuRow(
                title = stringResource(if (isDisliked) R.string.remove_dislike else R.string.dislike),
                subtitle = state.title,
                leadingContent = {
                    Icon(
                        imageVector = if (isDisliked) Icons.Rounded.ThumbDown else Icons.Outlined.ThumbDown,
                        contentDescription = null,
                        tint = if (isDisliked) vibrantColor else Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(22.dp),
                    )
                },
                isActive = isDisliked,
                activeIconTint = vibrantColor,
                onClick = {
                    val targetDisliked = !isDisliked
                    playerConnection.setDislike(songId, targetDisliked)
                    onDismissRequest()
                    if (targetDisliked) {
                        showDislikeUndoSnackbar(
                            scope = snackbarScope,
                            snackbarHostState = snackbarHostState,
                            message = dislikedTrackText,
                            undoLabel = undoText,
                            onUndo = { playerConnection.setDislike(songId, false) },
                        )
                    }
                },
                index = currentRow++,
                count = totalRowCount,
            )
        }

        if (playerConnection != null && primaryArtist != null) {
            Spacer(modifier = Modifier.height(SettingsDimensions.SegmentedItemGap))

            CompactMenuRow(
                title = stringResource(if (isMarkedAi) R.string.ai_content_filter_unmark_artist else R.string.ai_content_filter_mark_artist),
                subtitle = primaryArtist.second,
                iconResId = if (isMarkedAi) R.drawable.block else R.drawable.auto_awesome,
                isActive = isMarkedAi,
                activeIconTint = vibrantColor,
                onClick = {
                    val targetMarked = !isMarkedAi
                    if (targetMarked) {
                        playerConnection.markArtistAsAi(primaryArtist.first, primaryArtist.second)
                    } else {
                        playerConnection.unmarkArtistAsAi(primaryArtist.first, primaryArtist.second)
                    }
                    onDismissRequest()
                    if (targetMarked) {
                        showDislikeUndoSnackbar(
                            scope = snackbarScope,
                            snackbarHostState = snackbarHostState,
                            message = markedArtistText,
                            undoLabel = undoText,
                            onUndo = {
                                playerConnection.unmarkArtistAsAi(primaryArtist.first, primaryArtist.second)
                            },
                        )
                    }
                },
                index = currentRow++,
                count = totalRowCount,
            )
        }
    }
}

