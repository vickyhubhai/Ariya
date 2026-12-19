/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.screens.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.constants.*
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.discord.DiscordConnectionState
import moe.rukamori.archivetune.discord.DiscordConnectionStatus
import moe.rukamori.archivetune.discord.DiscordIpcPresenceClient
import moe.rukamori.archivetune.discord.DiscordRpcEngine
import moe.rukamori.archivetune.discord.DiscordRpcStatus
import moe.rukamori.archivetune.discord.DiscordRpcTemplate
import moe.rukamori.archivetune.discord.DiscordRpcTrack
import moe.rukamori.archivetune.discord.DiscordTransportKind
import moe.rukamori.archivetune.discord.DiscordRpcCustomization
import moe.rukamori.archivetune.discord.resetDiscordRpcCustomization
import moe.rukamori.archivetune.ui.component.EditTextPreference
import moe.rukamori.archivetune.ui.component.EnumListPreference
import moe.rukamori.archivetune.ui.component.ListPreference
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.utils.discordAlbumMusicUrl
import moe.rukamori.archivetune.utils.isLocalMediaId
import moe.rukamori.archivetune.utils.makeTimeString
import moe.rukamori.archivetune.utils.rememberEnumPreference
import moe.rukamori.archivetune.utils.rememberPreference
import timber.log.Timber
import com.ariya.music.R

private val DiscordIntervalOptions = listOf("15", "30", "45", "60", "90", "120", "180", "300")
private val DiscordFallbackOptions = listOf("appicon", "artist", "none")
private val DiscordRefreshModeOptions = listOf("events", "interval")
private val DiscordImageOptions = listOf("thumbnail", "artist", "appicon", "custom")
private val DiscordSmallImageOptions = listOf("thumbnail", "artist", "appicon", "custom", "dontshow")
private val DiscordActivityStatusOptions = listOf("online", "dnd", "idle", "streaming")
private val DiscordPlatformOptions = listOf("android", "desktop", "xbox", "samsung", "ios", "embedded", "ps4", "ps5")
private val DiscordActivityTypeOptions = listOf("LISTENING", "PLAYING", "STREAMING", "WATCHING", "COMPETING")
private val DiscordBlurple = Color(0xFF5865F2)
private val DiscordBlurpleSoft = Color(0xFF949CF7)

@Composable
internal fun DiscordRpcCustomizationContent(
    song: Song?,
    positionMs: Long,
    isPlaying: Boolean,
    playlistTitle: String,
    canTestRpc: Boolean,
    onTestRpc: suspend () -> Boolean,
    onOpenExperimental: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val appName = stringResource(R.string.app_name)
    val defaultButton1Label = stringResource(R.string.discord_button_default_listen_youtube_music)
    val defaultButton2Label = stringResource(R.string.discord_button_default_go_to_ariya)

    var template by rememberPreference(DiscordRpcTemplateKey, DiscordRpcTemplate.DEFAULT.key)
    var previewTemplate by rememberSaveable { mutableStateOf<String?>(null) }
    val activeTemplate = previewTemplate ?: template

    var showTitle by rememberPreference(DiscordRpcShowTitleKey, true)
    var showArtist by rememberPreference(DiscordRpcShowArtistKey, true)
    var showAlbum by rememberPreference(DiscordRpcShowAlbumKey, true)
    var showPlaylist by rememberPreference(DiscordRpcShowPlaylistKey, true)
    var showTimestamp by rememberPreference(DiscordRpcShowTimestampKey, true)
    var showDuration by rememberPreference(DiscordRpcShowDurationKey, true)

    var customTitle by rememberPreference(DiscordRpcCustomTitleKey, "")
    var customDetails by rememberPreference(DiscordRpcCustomDetailsKey, "")
    var customState by rememberPreference(DiscordRpcCustomStateKey, "")
    var customLargeText by rememberPreference(DiscordRpcCustomLargeTextKey, "")
    var customSmallText by rememberPreference(DiscordRpcCustomSmallTextKey, "")

    var aestheticTitle by rememberPreference(
        DiscordRpcAestheticTitleKey,
        DiscordRpcEngine.DEFAULT_AESTHETIC_TITLE,
    )
    var aestheticState by rememberPreference(
        DiscordRpcAestheticStateKey,
        DiscordRpcEngine.DEFAULT_AESTHETIC_STATE,
    )

    var pausedDetails by rememberPreference(DiscordRpcPausedDetailsKey, "")
    var pausedState by rememberPreference(DiscordRpcPausedStateKey, "")
    var pausedSmallText by rememberPreference(DiscordRpcPausedTextKey, "")
    var idleDetails by rememberPreference(
        DiscordRpcIdleDetailsKey,
        DiscordRpcEngine.DEFAULT_IDLE_DETAILS,
    )
    var idleState by rememberPreference(
        DiscordRpcIdleStateKey,
        DiscordRpcEngine.DEFAULT_IDLE_STATE,
    )
    var hideWhenIdle by rememberPreference(DiscordRpcHideWhenIdleKey, true)

    var refreshMode by rememberPreference(DiscordRpcRefreshModeKey, "events")
    var updateInterval by rememberPreference(
        DiscordRpcUpdateIntervalKey,
        DiscordRpcEngine.MIN_UPDATE_INTERVAL_SECONDS.toString(),
    )
    var artworkFallback by rememberPreference(DiscordRpcArtworkFallbackKey, "appicon")

    var largeImageType by rememberPreference(DiscordLargeImageTypeKey, "thumbnail")
    var largeImageCustomUrl by rememberPreference(DiscordLargeImageCustomUrlKey, "")
    var largeImageAssetId by rememberPreference(DiscordRpcLargeImageAssetIdKey, "")
    var smallImageType by rememberPreference(DiscordSmallImageTypeKey, "artist")
    var smallImageCustomUrl by rememberPreference(DiscordSmallImageCustomUrlKey, "")
    var smallImageAssetId by rememberPreference(DiscordRpcSmallImageAssetIdKey, "")
    var largeTextSource by rememberPreference(DiscordLargeTextSourceKey, "album")
    var largeTextCustom by rememberPreference(DiscordLargeTextCustomKey, "")
    var nameSourceEnum by rememberEnumPreference(DiscordActivityNameKey, ActivitySource.APP)
    var detailsSourceEnum by rememberEnumPreference(DiscordActivityDetailsKey, ActivitySource.SONG)
    var stateSourceEnum by rememberEnumPreference(DiscordActivityStateKey, ActivitySource.ARTIST)
    var activityType by rememberPreference(DiscordActivityTypeKey, "LISTENING")
    var platform by rememberPreference(DiscordActivityPlatformKey, "android")
    var presenceStatus by rememberPreference(DiscordPresenceStatusKey, "online")
    var showWhenPaused by rememberPreference(DiscordShowWhenPausedKey, false)

    var button1Label by rememberPreference(DiscordActivityButton1LabelKey, defaultButton1Label)
    var button1Enabled by rememberPreference(DiscordActivityButton1EnabledKey, true)
    var button1UrlSource by rememberPreference(DiscordActivityButton1UrlSourceKey, "songurl")
    var button1CustomUrl by rememberPreference(DiscordActivityButton1CustomUrlKey, "")
    var button2Label by rememberPreference(DiscordActivityButton2LabelKey, defaultButton2Label)
    var button2Enabled by rememberPreference(DiscordActivityButton2EnabledKey, true)
    var button2UrlSource by rememberPreference(DiscordActivityButton2UrlSourceKey, "custom")
    var button2CustomUrl by rememberPreference(
        DiscordActivityButton2CustomUrlKey,
        "https://github.com/vickyhubhai/Ariya",
    )

    var customApplicationId by rememberPreference(DiscordRpcCustomApplicationIdKey, "")
    var autoConnectOnLaunch by rememberPreference(DiscordRpcAutoConnectOnLaunchKey, true)
    var autoConnectOnMusicStart by rememberPreference(DiscordRpcAutoConnectOnMusicStartKey, true)
    var disconnectOnStop by rememberPreference(DiscordRpcDisconnectOnStopKey, true)

    var testingRpc by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    var showResetConfirm by rememberSaveable { mutableStateOf(false) }

    val customization =
        DiscordRpcCustomization(
            template = activeTemplate,
            showWhenPaused = showWhenPaused,
            showTitle = showTitle,
            showArtist = showArtist,
            showAlbum = showAlbum,
            showPlaylist = showPlaylist,
            showTimestamp = showTimestamp,
            showDuration = showDuration,
            customTitleTemplate = customTitle,
            customDetailsTemplate = customDetails,
            customStateTemplate = customState,
            customLargeTextTemplate = customLargeText,
            customSmallTextTemplate = customSmallText,
            aestheticTitleTemplate = aestheticTitle,
            aestheticStateTemplate = aestheticState,
            pausedDetailsTemplate = pausedDetails,
            pausedStateTemplate = pausedState,
            pausedSmallTextTemplate = pausedSmallText,
            idleDetailsTemplate = idleDetails,
            idleStateTemplate = idleState,
            hideWhenIdle = hideWhenIdle,
            refreshMode = refreshMode,
            updateIntervalSeconds = DiscordRpcEngine.resolveUpdateIntervalSeconds(updateInterval),
            artworkFallback = artworkFallback,
            largeImageType = largeImageType,
            largeImageCustomUrl = largeImageCustomUrl,
            largeImageAssetId = largeImageAssetId,
            smallImageType = smallImageType,
            smallImageCustomUrl = smallImageCustomUrl,
            smallImageAssetId = smallImageAssetId,
            largeTextSource = largeTextSource,
            largeTextCustom = largeTextCustom,
            nameSource = nameSourceEnum.name,
            detailsSource = detailsSourceEnum.name,
            stateSource = stateSourceEnum.name,
            activityType = activityType,
            platform = platform,
            presenceStatus = presenceStatus,
            customApplicationId = customApplicationId,
            autoConnectOnLaunch = autoConnectOnLaunch,
            autoConnectOnMusicStart = autoConnectOnMusicStart,
            disconnectOnStop = disconnectOnStop,
        )

    val connectionStatus by DiscordRpcStatus.status.collectAsStateWithLifecycle()
    val discordRpcEnabled by rememberPreference(EnableDiscordRPCKey, true)
    val discordToken by rememberPreference(DiscordTokenKey, "")
    val localIpcAvailable = remember(context) { DiscordIpcPresenceClient.isAvailable(context) }

    val currentActivityText =
        when {
            song == null -> stringResource(R.string.discord_rpc_no_active_track)
            isPlaying -> "${song.song.title} — ${song.artists.joinToString { it.name }}"
            else -> "${stringResource(R.string.discord_paused)} — ${song.song.title}"
        }

    // ---- Connection status + Quick actions ----
    PreferenceGroup(title = stringResource(R.string.discord_rpc_status_title)) {
        item {
            val statusColor =
                when (connectionStatus.state) {
                    DiscordConnectionState.CONNECTED -> Color(0xFF23A55A)
                    DiscordConnectionState.CONNECTING -> Color(0xFFF0B232)
                    DiscordConnectionState.ERROR -> MaterialTheme.colorScheme.error
                    DiscordConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.outline
                }
            val statusSubtitle =
                buildString {
                    append(connectionStatusText(connectionStatus))
                    connectionStatus.message?.takeIf { it.isNotBlank() && connectionStatus.state == DiscordConnectionState.ERROR }?.let {
                        append(" (").append(it).append(')')
                    }
                    append(" · ")
                    append(currentActivityText)
                }
            PreferenceEntry(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier =
                                Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(statusColor),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.discord_rpc_status_title))
                    }
                },
                description = statusSubtitle,
                icon = { Icon(painterResource(R.drawable.discord), null) },
            )
        }

        item {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    enabled = !testingRpc && discordRpcEnabled && (discordToken.isNotBlank() || localIpcAvailable),
                    onClick = {
                        if (testingRpc) return@Button
                        if (!canTestRpc) {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.discord_rpc_service_unavailable),
                                )
                            }
                            return@Button
                        }
                        testingRpc = true
                        scope.launch {
                            val success = runCatching { onTestRpc() }.getOrDefault(false)
                            testingRpc = false
                            snackbarHostState.showSnackbar(
                                context.getString(
                                    if (success) R.string.discord_refresh_success else R.string.discord_refresh_failed,
                                ),
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    if (testingRpc) {
                        CircularWavyProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.sync),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = stringResource(R.string.discord_rpc_test_rpc),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    enabled = !resetting,
                    onClick = { showResetConfirm = true },
                    modifier = Modifier.weight(1f),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    if (resetting) {
                        CircularWavyProgressIndicator(modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.replay),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = stringResource(R.string.discord_rpc_reset_customization),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    // ---- Live Discord-inspired Rich Presence preview ----
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
    ) {
        DiscordRpcLivePreview(
            customization = customization,
            activeTemplate = activeTemplate,
            song = song,
            appName = appName,
            playlistTitle = playlistTitle,
            previewPositionMs = positionMs,
            isPlaying = isPlaying,
            button1Label = button1Label,
            button1Enabled = button1Enabled,
            button1Url = resolvePreviewButtonUrl(button1UrlSource, song, button1CustomUrl),
            button2Label = button2Label,
            button2Enabled = button2Enabled,
            button2Url = resolvePreviewButtonUrl(button2UrlSource, song, button2CustomUrl),
            connectionStatus = connectionStatus,
            onOpenButtonUrl = { url ->
                runCatching {
                    val intent =
                        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            addCategory(Intent.CATEGORY_BROWSABLE)
                            if (context !is Activity) {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        }
                    context.startActivity(intent)
                }.onFailure { err ->
                    Timber.tag("DiscordPreview").w(err, "Unable to open preview button URL")
                }
            },
        )
    }

    // ---- Template cards ----
    PreferenceGroup(title = stringResource(R.string.discord_rpc_templates)) {
        item {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.style),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.discord_rpc_templates),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.discord_rpc_templates_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                ) {
                    items(DiscordRpcTemplate.entries.toList(), key = { it.key }) { candidate ->
                        DiscordTemplateCard(
                            template = candidate,
                            selected = activeTemplate == candidate.key,
                            applied = template == candidate.key,
                            onClick = {
                                previewTemplate =
                                    if (candidate.key == template) null else candidate.key
                            },
                        )
                    }
                }
                AnimatedVisibility(
                    visible = previewTemplate != null && previewTemplate != template,
                ) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.discord_rpc_preview_before_apply),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                previewTemplate?.let { template = it }
                                previewTemplate = null
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(stringResource(R.string.discord_rpc_apply_template))
                        }
                    }
                }
            }
        }
    }

    // ---- Activity & Status (consolidated, single non-duplicated location) ----
    PreferenceGroup(title = stringResource(R.string.discord_rpc_behavior_group)) {
        item {
            ListPreference(
                title = { Text(stringResource(R.string.discord_activity_type)) },
                icon = { Icon(painterResource(R.drawable.discord), null) },
                selectedValue = activityType,
                values = DiscordActivityTypeOptions,
                valueText = { discordActivityTypeLabel(it) },
                onValueSelected = { activityType = it },
            )
        }
        item {
            ListPreference(
                title = { Text(stringResource(R.string.activity_status)) },
                icon = { Icon(painterResource(R.drawable.status), null) },
                selectedValue = presenceStatus,
                values = DiscordActivityStatusOptions,
                valueText = { discordPresenceStatusLabel(it) },
                onValueSelected = { presenceStatus = it },
            )
        }
        item {
            ListPreference(
                title = { Text(stringResource(R.string.platform_status)) },
                icon = { Icon(painterResource(R.drawable.desktop_windows), null) },
                selectedValue = platform,
                values = DiscordPlatformOptions,
                valueText = { discordPlatformLabel(it) },
                onValueSelected = { platform = it },
            )
        }
        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.discord_experimental_card_title)) },
                description = stringResource(R.string.discord_experimental_card_desc),
                icon = { Icon(painterResource(R.drawable.experiment), null) },
                onClick = onOpenExperimental,
                showChevron = true,
            )
        }
    }

    // ---- Display toggles ----
    PreferenceGroup(title = stringResource(R.string.discord_rpc_display)) {
        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.discord_rpc_display)) },
                description = stringResource(R.string.discord_rpc_display_desc),
                icon = { Icon(painterResource(R.drawable.visibility_off), null) },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_show_title)) },
                icon = { Icon(painterResource(R.drawable.text_fields), null) },
                checked = showTitle,
                onCheckedChange = { showTitle = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_show_artist)) },
                icon = { Icon(painterResource(R.drawable.text_fields), null) },
                checked = showArtist,
                onCheckedChange = { showArtist = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_show_album)) },
                icon = { Icon(painterResource(R.drawable.text_fields), null) },
                checked = showAlbum,
                onCheckedChange = { showAlbum = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_show_playlist)) },
                description = stringResource(R.string.discord_rpc_show_playlist_desc),
                icon = { Icon(painterResource(R.drawable.queue_music), null) },
                checked = showPlaylist,
                onCheckedChange = { showPlaylist = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_show_timestamp)) },
                icon = { Icon(painterResource(R.drawable.timer), null) },
                checked = showTimestamp,
                onCheckedChange = { showTimestamp = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_show_duration)) },
                icon = { Icon(painterResource(R.drawable.speed), null) },
                checked = showDuration,
                onCheckedChange = { showDuration = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_show_when_paused)) },
                description = stringResource(R.string.discord_show_when_paused_desc),
                icon = { Icon(painterResource(R.drawable.ic_pause_white), null) },
                checked = showWhenPaused,
                onCheckedChange = { showWhenPaused = it },
            )
        }
    }

    // ---- Custom template fields + fallbacks ----
    if (activeTemplate == DiscordRpcTemplate.CUSTOM.key) {
        PreferenceGroup(title = stringResource(R.string.discord_rpc_custom_fields)) {
            item {
                Text(
                    text = stringResource(R.string.discord_rpc_placeholders_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            item {
                EditTextPreference(
                    title = { Text(stringResource(R.string.discord_rpc_custom_title)) },
                    icon = { Icon(painterResource(R.drawable.text_fields), null) },
                    value = customTitle,
                    onValueChange = { customTitle = it },
                )
            }
            item {
                EditTextPreference(
                    title = { Text(stringResource(R.string.discord_rpc_custom_details)) },
                    icon = { Icon(painterResource(R.drawable.text_fields), null) },
                    value = customDetails,
                    onValueChange = { customDetails = it },
                )
            }
            item {
                EditTextPreference(
                    title = { Text(stringResource(R.string.discord_rpc_custom_state)) },
                    icon = { Icon(painterResource(R.drawable.text_fields), null) },
                    value = customState,
                    onValueChange = { customState = it },
                )
            }
            item {
                EditTextPreference(
                    title = { Text(stringResource(R.string.discord_rpc_custom_large_text)) },
                    icon = { Icon(painterResource(R.drawable.text_fields), null) },
                    value = customLargeText,
                    onValueChange = { customLargeText = it },
                )
            }
            item {
                EditTextPreference(
                    title = { Text(stringResource(R.string.discord_rpc_custom_small_text)) },
                    icon = { Icon(painterResource(R.drawable.text_fields), null) },
                    value = customSmallText,
                    onValueChange = { customSmallText = it },
                )
            }
            item {
                PreferenceEntry(
                    title = { Text(stringResource(R.string.discord_rpc_custom_fallback_title)) },
                    description = stringResource(R.string.discord_rpc_custom_fallback_desc),
                    icon = { Icon(painterResource(R.drawable.tune), null) },
                )
            }
            item {
                EnumListPreference(
                    title = { Text(stringResource(R.string.discord_activity_name)) },
                    selectedValue = nameSourceEnum,
                    onValueSelected = { nameSourceEnum = it },
                    valueText = { activitySourceLabel(it) },
                    icon = { Icon(painterResource(R.drawable.text_fields), null) },
                )
            }
            item {
                EnumListPreference(
                    title = { Text(stringResource(R.string.discord_activity_details)) },
                    selectedValue = detailsSourceEnum,
                    onValueSelected = { detailsSourceEnum = it },
                    valueText = { activitySourceLabel(it) },
                    icon = { Icon(painterResource(R.drawable.text_fields), null) },
                )
            }
            item {
                EnumListPreference(
                    title = { Text(stringResource(R.string.discord_activity_state)) },
                    selectedValue = stateSourceEnum,
                    onValueSelected = { stateSourceEnum = it },
                    valueText = { activitySourceLabel(it) },
                    icon = { Icon(painterResource(R.drawable.text_fields), null) },
                )
            }
        }
    }

    // ---- Aesthetic template fields ----
    if (activeTemplate == DiscordRpcTemplate.AESTHETIC.key) {
        PreferenceGroup(title = stringResource(R.string.discord_rpc_aesthetic_fields)) {
            item {
                Text(
                    text = stringResource(R.string.discord_rpc_placeholders_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            item {
                EditTextPreference(
                    title = { Text(stringResource(R.string.discord_rpc_aesthetic_title)) },
                    icon = { Icon(painterResource(R.drawable.auto_awesome), null) },
                    value = aestheticTitle,
                    onValueChange = { aestheticTitle = it },
                )
            }
            item {
                EditTextPreference(
                    title = { Text(stringResource(R.string.discord_rpc_aesthetic_state)) },
                    icon = { Icon(painterResource(R.drawable.auto_awesome), null) },
                    value = aestheticState,
                    onValueChange = { aestheticState = it },
                )
            }
        }
    }

    // ---- Paused & idle overrides ----
    PreferenceGroup(title = stringResource(R.string.discord_rpc_paused_idle)) {
        item {
            EditTextPreference(
                title = { Text(stringResource(R.string.discord_rpc_paused_details)) },
                icon = { Icon(painterResource(R.drawable.ic_pause_white), null) },
                value = pausedDetails,
                onValueChange = { pausedDetails = it },
            )
        }
        item {
            EditTextPreference(
                title = { Text(stringResource(R.string.discord_rpc_paused_state)) },
                icon = { Icon(painterResource(R.drawable.ic_pause_white), null) },
                value = pausedState,
                onValueChange = { pausedState = it },
            )
        }
        item {
            EditTextPreference(
                title = { Text(stringResource(R.string.discord_rpc_paused_small_text)) },
                icon = { Icon(painterResource(R.drawable.ic_pause_white), null) },
                value = pausedSmallText,
                onValueChange = { pausedSmallText = it },
            )
        }
        item {
            EditTextPreference(
                title = { Text(stringResource(R.string.discord_rpc_idle_details)) },
                icon = { Icon(painterResource(R.drawable.timer), null) },
                value = idleDetails,
                onValueChange = { idleDetails = it },
            )
        }
        item {
            EditTextPreference(
                title = { Text(stringResource(R.string.discord_rpc_idle_state)) },
                icon = { Icon(painterResource(R.drawable.timer), null) },
                value = idleState,
                onValueChange = { idleState = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_hide_when_idle)) },
                description = stringResource(R.string.discord_rpc_hide_when_idle_desc),
                icon = { Icon(painterResource(R.drawable.visibility_off), null) },
                checked = hideWhenIdle,
                onCheckedChange = { hideWhenIdle = it },
            )
        }
    }

    // ---- Advanced settings ----
    PreferenceGroup(title = stringResource(R.string.discord_rpc_advanced)) {
        item {
            ListPreference(
                title = { Text(stringResource(R.string.discord_rpc_refresh_mode)) },
                description = stringResource(R.string.discord_rpc_advanced_sync_desc),
                icon = { Icon(painterResource(R.drawable.sync), null) },
                selectedValue = refreshMode,
                values = DiscordRefreshModeOptions,
                valueText = { refreshModeLabel(it) },
                onValueSelected = { refreshMode = it },
            )
        }
        item(visible = refreshMode == "interval") {
            ListPreference(
                title = { Text(stringResource(R.string.discord_rpc_update_interval)) },
                description = stringResource(R.string.discord_rpc_update_interval_desc),
                icon = { Icon(painterResource(R.drawable.timer), null) },
                selectedValue = DiscordRpcEngine.resolveUpdateIntervalSeconds(updateInterval).toString(),
                values = DiscordIntervalOptions,
                valueText = { stringResource(R.string.discord_rpc_seconds, it) },
                onValueSelected = { updateInterval = it },
            )
        }
        item {
            ListPreference(
                title = { Text(stringResource(R.string.discord_rpc_artwork_fallback)) },
                icon = { Icon(painterResource(R.drawable.image), null) },
                selectedValue = artworkFallback,
                values = DiscordFallbackOptions,
                valueText = { artworkFallbackLabel(it) },
                onValueSelected = { artworkFallback = it },
            )
        }
        item {
            ListPreference(
                title = { Text(stringResource(R.string.large_image)) },
                icon = { Icon(painterResource(R.drawable.image), null) },
                selectedValue = largeImageType,
                values = DiscordImageOptions,
                valueText = { discordImageTypeLabel(it) },
                onValueSelected = { largeImageType = it },
            )
        }
        item(visible = largeImageType == "custom") {
            EditTextPreference(
                title = { Text(stringResource(R.string.large_image_custom_url)) },
                icon = { Icon(painterResource(R.drawable.link), null) },
                value = largeImageCustomUrl,
                onValueChange = { largeImageCustomUrl = it },
            )
        }
        item {
            EditTextPreference(
                title = { Text(stringResource(R.string.discord_rpc_large_asset_id)) },
                icon = { Icon(painterResource(R.drawable.image), null) },
                value = largeImageAssetId,
                onValueChange = { largeImageAssetId = it },
            )
        }
        item {
            ListPreference(
                title = { Text(stringResource(R.string.small_image)) },
                icon = { Icon(painterResource(R.drawable.image), null) },
                selectedValue = smallImageType,
                values = DiscordSmallImageOptions,
                valueText = { discordImageTypeLabel(it) },
                onValueSelected = { smallImageType = it },
            )
        }
        item(visible = smallImageType == "custom") {
            EditTextPreference(
                title = { Text(stringResource(R.string.small_image_custom_url)) },
                icon = { Icon(painterResource(R.drawable.link), null) },
                value = smallImageCustomUrl,
                onValueChange = { smallImageCustomUrl = it },
            )
        }
        item {
            EditTextPreference(
                title = { Text(stringResource(R.string.discord_rpc_small_asset_id)) },
                icon = { Icon(painterResource(R.drawable.image), null) },
                value = smallImageAssetId,
                onValueChange = { smallImageAssetId = it },
            )
        }
        item {
            ListPreference(
                title = { Text(stringResource(R.string.large_text)) },
                icon = { Icon(painterResource(R.drawable.text_fields), null) },
                selectedValue = largeTextSource,
                values = DiscordLargeTextOptions,
                valueText = { discordLargeTextSourceLabel(it) },
                onValueSelected = { largeTextSource = it },
            )
        }
        item(visible = largeTextSource == "custom") {
            EditTextPreference(
                title = { Text(stringResource(R.string.custom_large_text)) },
                icon = { Icon(painterResource(R.drawable.text_fields), null) },
                value = largeTextCustom,
                onValueChange = { largeTextCustom = it },
            )
        }
        item {
            EditTextPreference(
                title = { Text(stringResource(R.string.discord_rpc_custom_app_id)) },
                icon = { Icon(painterResource(R.drawable.tune), null) },
                value = customApplicationId,
                onValueChange = { customApplicationId = it },
                isInputValid = { raw ->
                    raw.isBlank() || (raw.trim().toLongOrNull()?.let { it > 0L } ?: false)
                },
            )
        }
        item(visible = customApplicationId.isNotBlank()) {
            PreferenceEntry(
                title = { Text(stringResource(R.string.discord_rpc_reset_app_id)) },
                description = stringResource(R.string.discord_rpc_custom_app_id_desc),
                icon = { Icon(painterResource(R.drawable.replay), null) },
                onClick = { customApplicationId = "" },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_auto_connect_launch)) },
                icon = { Icon(painterResource(R.drawable.discord), null) },
                checked = autoConnectOnLaunch,
                onCheckedChange = { autoConnectOnLaunch = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_auto_connect_music)) },
                icon = { Icon(painterResource(R.drawable.play), null) },
                checked = autoConnectOnMusicStart,
                onCheckedChange = { autoConnectOnMusicStart = it },
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_rpc_disconnect_stop)) },
                icon = { Icon(painterResource(R.drawable.ic_pause_white), null) },
                checked = disconnectOnStop,
                onCheckedChange = { disconnectOnStop = it },
            )
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.discord_reset_confirm_title)) },
            text = { Text(stringResource(R.string.discord_reset_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        if (!resetting) {
                            resetting = true
                            scope.launch {
                                runCatching { context.resetDiscordRpcCustomization() }
                                previewTemplate = null
                                resetting = false
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.discord_rpc_reset_done),
                                )
                            }
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.discord_rpc_reset_customization))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetConfirm = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun DiscordTemplateCard(
    template: DiscordRpcTemplate,
    selected: Boolean,
    applied: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val borderColor by animateColorAsState(
        targetValue =
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(220),
        label = "templateBorder",
    )
    val backgroundColor by animateColorAsState(
        targetValue =
            if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        animationSpec = tween(220),
        label = "templateBackground",
    )
    val iconRes =
        when (template) {
            DiscordRpcTemplate.DEFAULT -> R.drawable.text_fields
            DiscordRpcTemplate.MINIMAL -> R.drawable.style
            DiscordRpcTemplate.DETAILED -> R.drawable.list
            DiscordRpcTemplate.AESTHETIC -> R.drawable.auto_awesome
            DiscordRpcTemplate.CUSTOM -> R.drawable.tune
        }

    val titleColor =
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val descColor =
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    val iconTint =
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary

    Column(
        modifier =
            Modifier
                .width(142.dp)
                .clip(shape)
                .background(backgroundColor)
                .border(1.5.dp, borderColor, shape)
                .clickable(onClick = onClick)
                .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.weight(1f))
            if (applied) {
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = templateLabel(template.key),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = templateDescription(template.key),
            style = MaterialTheme.typography.bodySmall,
            color = descColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DiscordRpcLivePreview(
    customization: DiscordRpcCustomization,
    activeTemplate: String,
    song: Song?,
    appName: String,
    playlistTitle: String,
    previewPositionMs: Long,
    isPlaying: Boolean,
    button1Label: String,
    button1Enabled: Boolean,
    button1Url: String?,
    button2Label: String,
    button2Enabled: Boolean,
    button2Url: String?,
    connectionStatus: DiscordConnectionStatus,
    onOpenButtonUrl: (String) -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardShape = RoundedCornerShape(20.dp)
    val cardBackground =
        if (isDark) Color(0xFF1E1F22) else MaterialTheme.colorScheme.surfaceContainerHigh
    val cardContentPrimary =
        if (isDark) Color(0xFFF2F3F5) else MaterialTheme.colorScheme.onSurface
    val cardContentSecondary =
        if (isDark) Color(0xFFB5BAC1) else MaterialTheme.colorScheme.onSurfaceVariant
    val buttonSurface =
        if (isDark) Color(0xFF2B2D31) else MaterialTheme.colorScheme.surfaceContainerHighest
    val accentColor = if (isDark) DiscordBlurpleSoft else DiscordBlurple
    val sampleTitle = stringResource(R.string.discord_rpc_sample_title)
    val sampleArtist = stringResource(R.string.discord_rpc_sample_artist)
    val sampleAlbum = stringResource(R.string.discord_rpc_sample_album)
    val samplePlaylist = stringResource(R.string.discord_rpc_sample_playlist)

    val hasSong = song != null
    val trackTitle = song?.song?.title?.takeIf { it.isNotBlank() } ?: sampleTitle
    val trackArtist =
        song?.artists?.joinToString { it.name }?.takeIf { it.isNotBlank() } ?: sampleArtist
    val trackAlbum =
        (song?.song?.albumName ?: song?.album?.title)?.takeIf { it.isNotBlank() } ?: sampleAlbum
    val trackPlaylist = playlistTitle.takeIf { it.isNotBlank() } ?: samplePlaylist
    val trackDurationSeconds = song?.song?.duration?.takeIf { it > 0 } ?: 215
    val durationMs = trackDurationSeconds * 1000L
    val previewPaused = hasSong && !isPlaying

    var displayedPositionMs by remember { mutableLongStateOf(if (hasSong) previewPositionMs else 62_000L) }
    LaunchedEffect(song?.song?.id, isPlaying, previewPositionMs, durationMs) {
        displayedPositionMs = (if (hasSong) previewPositionMs else 62_000L).coerceIn(0L, durationMs)
        if (hasSong && isPlaying) {
            while (isActive) {
                delay(500L)
                displayedPositionMs = (displayedPositionMs + 500L).coerceAtMost(durationMs)
            }
        }
    }

    val track =
        DiscordRpcTrack(
            title = trackTitle,
            artist = trackArtist,
            album = trackAlbum,
            durationSeconds = trackDurationSeconds,
            playlist = trackPlaylist,
            appName = appName,
        )
    val pausedLabel = stringResource(R.string.discord_paused)
    val fields =
        DiscordRpcEngine.resolveTextFields(
            customization = customization,
            track = track,
            isPaused = previewPaused,
            pausedLabel = pausedLabel,
        )
    val idleFields =
        DiscordRpcEngine.resolveIdleFields(
            customization = customization,
            appName = appName,
            playlist = trackPlaylist,
        )

    val appIconUrl = DiscordRpcEngine.APP_ICON_URL
    val thumbnailUrl = song?.song?.thumbnailUrl
    val artistUrl = song?.artists?.firstOrNull()?.thumbnailUrl ?: thumbnailUrl
    val resolvedLarge =
        DiscordRpcEngine.resolveImageSource(
            imageType = customization.largeImageType,
            customUrl = customization.largeImageCustomUrl,
            customAssetId = customization.largeImageAssetId,
            thumbnailUrl = thumbnailUrl,
            artistUrl = artistUrl,
            fallback = customization.artworkFallback,
            appIconUrl = appIconUrl,
        )
    val largePreviewModel = resolvedLarge.asPreviewModel() ?: appIconUrl
    val smallImageType = customization.smallImageType.lowercase()
    val smallPreviewModel =
        when {
            smallImageType in setOf("dontshow", "none") -> null
            previewPaused -> appIconUrl
            else -> {
                val resolvedSmall =
                    DiscordRpcEngine.resolveImageSource(
                        imageType = customization.smallImageType,
                        customUrl = customization.smallImageCustomUrl,
                        customAssetId = customization.smallImageAssetId,
                        thumbnailUrl = thumbnailUrl,
                        artistUrl = artistUrl,
                        fallback = customization.artworkFallback,
                        appIconUrl = appIconUrl,
                    )
                resolvedSmall.asPreviewModel() ?: appIconUrl
            }
        }

    val activityTypeLabel = discordActivityTypeLabel(customization.activityType)
    val statusColor =
        when (connectionStatus.state) {
            DiscordConnectionState.CONNECTED -> Color(0xFF23A55A)
            DiscordConnectionState.CONNECTING -> Color(0xFFF0B232)
            DiscordConnectionState.ERROR -> Color(0xFFF23F43)
            DiscordConnectionState.DISCONNECTED -> Color(0xFF80848E)
        }
    val cardBorderColor =
        when (connectionStatus.state) {
            DiscordConnectionState.CONNECTED -> Color(0xFF23A55A).copy(alpha = 0.45f)
            DiscordConnectionState.ERROR -> Color(0xFFF23F43).copy(alpha = 0.45f)
            else -> DiscordBlurple.copy(alpha = 0.35f)
        }
    val previewButtons =
        buildList {
            if (button1Enabled && button1Label.isNotBlank()) add(button1Label to button1Url)
            if (button2Enabled && button2Label.isNotBlank()) add(button2Label to button2Url)
        }
    val progress = if (durationMs > 0L) displayedPositionMs.toFloat() / durationMs else 0f

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(cardBackground)
                .border(1.dp, cardBorderColor, cardShape)
                .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(DiscordBlurple)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.discord_rpc_preview_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.discord_rpc_live_preview),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = cardContentPrimary,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier =
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = connectionStatusShort(connectionStatus),
                style = MaterialTheme.typography.labelSmall,
                color = cardContentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.discord_rpc_preview_template_title, templateLabel(activeTemplate)),
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(R.string.discord_rpc_preview_note),
            style = MaterialTheme.typography.bodySmall,
            color = cardContentSecondary,
        )

        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.Top) {
            Box(modifier = Modifier.size(92.dp)) {
                AsyncImage(
                    model = largePreviewModel,
                    contentDescription = null,
                    modifier =
                        Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .align(Alignment.TopStart),
                )
                if (previewPaused && smallImageType !in setOf("dontshow", "none")) {
                    Box(
                        modifier =
                            Modifier
                                .size(34.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(cardBackground)
                                .padding(2.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Color(0xFFF0B232)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_pause_white),
                                contentDescription = pausedLabel,
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else if (smallPreviewModel != null) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(cardBackground)
                                .padding(2.dp),
                    ) {
                        AsyncImage(
                            model = smallPreviewModel,
                            contentDescription = null,
                            error = painterResource(R.drawable.ariya_logo_monochrome),
                            placeholder = painterResource(R.drawable.ariya_logo_monochrome),
                            modifier = Modifier.size(30.dp).clip(CircleShape),
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$activityTypeLabel · ${fields.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = fields.details.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cardContentPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                fields.state?.let {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cardContentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (previewPaused) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = pausedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFF0B232),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        fields.largeText?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.discord_rpc_preview_large_text, it),
                style = MaterialTheme.typography.bodySmall,
                color = cardContentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        fields.smallText?.let {
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.discord_rpc_preview_small_text, it),
                style = MaterialTheme.typography.bodySmall,
                color = cardContentSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (customization.showTimestamp) {
            Spacer(Modifier.height(12.dp))
            if (previewPaused) {
                Text(
                    text = pausedLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = cardContentSecondary,
                )
            } else {
                LinearWavyProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = accentColor,
                    trackColor = buttonSurface,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = makeTimeString(displayedPositionMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = cardContentSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (customization.showDuration) {
                        Text(
                            text =
                                stringResource(
                                    R.string.discord_rpc_preview_elapsed,
                                    makeTimeString(displayedPositionMs),
                                    makeTimeString(durationMs),
                                ),
                            style = MaterialTheme.typography.labelSmall,
                            color = cardContentSecondary,
                        )
                    }
                }
            }
        }

        if (previewButtons.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                previewButtons.forEach { (label, url) ->
                    val enabled = !url.isNullOrBlank()
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = buttonSurface,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = enabled) {
                                    url?.let(onOpenButtonUrl)
                                },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = if (enabled) cardContentPrimary else cardContentSecondary.copy(alpha = 0.55f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (!customization.hideWhenIdle) {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = cardContentSecondary.copy(alpha = 0.2f))
            Spacer(Modifier.height(8.dp))
            val idleLine =
                buildString {
                    append(stringResource(R.string.discord_rpc_idle_preview))
                    append(": ")
                    append(idleFields.details)
                    idleFields.state?.let {
                        append(" · ")
                        append(it)
                    }
                }
            Text(
                text = idleLine,
                style = MaterialTheme.typography.bodySmall,
                color = cardContentSecondary,
            )
        }
    }
}

private fun resolvePreviewButtonUrl(
    source: String,
    song: Song?,
    custom: String,
): String? =
    when (source.lowercase()) {
        "songurl" -> {
            song?.song?.id
                ?.takeUnless { song.song.isLocal || it.isLocalMediaId() }
                ?.let { "https://music.youtube.com/watch?v=$it" }
        }

        "artisturl" -> {
            song?.artists?.firstNotNullOfOrNull { artist ->
                (artist.channelId ?: artist.id)
                    .takeUnless {
                        it.isBlank() ||
                            song.song.isLocal ||
                            song.song.id.isLocalMediaId() ||
                            it.startsWith("LOCAL_ARTIST_") ||
                            it.startsWith("LA")
                    }?.let { "https://music.youtube.com/channel/$it" }
            }
        }

        "albumurl" -> song?.discordAlbumMusicUrl()
        "custom" -> {
            val trimmed = custom.trim()
            when {
                trimmed.isBlank() -> null
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.contains('.') -> "https://$trimmed"
                else -> null
            }
        }

        else -> null
    }

@Composable
private fun connectionStatusText(status: DiscordConnectionStatus): String =
    when (status.state) {
        DiscordConnectionState.CONNECTED ->
            when (status.transport) {
                DiscordTransportKind.LOCAL_IPC -> stringResource(R.string.discord_rpc_connected_via_ipc)
                else -> stringResource(R.string.discord_rpc_connected_via_gateway)
            }

        DiscordConnectionState.CONNECTING -> stringResource(R.string.discord_rpc_connecting)
        DiscordConnectionState.ERROR -> stringResource(R.string.discord_rpc_connection_error)
        DiscordConnectionState.DISCONNECTED -> stringResource(R.string.discord_rpc_disconnected)
    }

@Composable
private fun connectionStatusShort(status: DiscordConnectionStatus): String =
    when (status.state) {
        DiscordConnectionState.CONNECTED ->
            when (status.transport) {
                DiscordTransportKind.LOCAL_IPC -> stringResource(R.string.discord_rpc_connected_via_ipc)
                else -> stringResource(R.string.discord_rpc_connected_via_gateway)
            }

        DiscordConnectionState.CONNECTING -> stringResource(R.string.discord_rpc_connecting)
        DiscordConnectionState.ERROR -> stringResource(R.string.discord_rpc_connection_error)
        DiscordConnectionState.DISCONNECTED -> stringResource(R.string.discord_rpc_disconnected)
    }

@Composable
private fun refreshModeLabel(value: String): String =
    when (value) {
        "interval" -> stringResource(R.string.discord_rpc_refresh_interval)
        else -> stringResource(R.string.discord_rpc_refresh_events)
    }

@Composable
private fun artworkFallbackLabel(value: String): String =
    when (value) {
        "artist" -> stringResource(R.string.discord_rpc_fallback_artist)
        "none" -> stringResource(R.string.discord_rpc_fallback_none)
        else -> stringResource(R.string.discord_rpc_fallback_appicon)
    }

@Composable
private fun templateLabel(key: String): String =
    when (DiscordRpcTemplate.fromKey(key)) {
        DiscordRpcTemplate.DEFAULT -> stringResource(R.string.discord_rpc_template_default)
        DiscordRpcTemplate.MINIMAL -> stringResource(R.string.discord_rpc_template_minimal)
        DiscordRpcTemplate.DETAILED -> stringResource(R.string.discord_rpc_template_detailed)
        DiscordRpcTemplate.AESTHETIC -> stringResource(R.string.discord_rpc_template_aesthetic)
        DiscordRpcTemplate.CUSTOM -> stringResource(R.string.discord_rpc_template_custom)
    }

@Composable
private fun templateDescription(key: String): String =
    when (DiscordRpcTemplate.fromKey(key)) {
        DiscordRpcTemplate.DEFAULT -> stringResource(R.string.discord_rpc_template_default_desc)
        DiscordRpcTemplate.MINIMAL -> stringResource(R.string.discord_rpc_template_minimal_desc)
        DiscordRpcTemplate.DETAILED -> stringResource(R.string.discord_rpc_template_detailed_desc)
        DiscordRpcTemplate.AESTHETIC -> stringResource(R.string.discord_rpc_template_aesthetic_desc)
        DiscordRpcTemplate.CUSTOM -> stringResource(R.string.discord_rpc_template_custom_desc)
    }

private fun String?.asPreviewModel(): String? {
    val trimmed = this?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return if (
        trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true) ||
        trimmed.startsWith("mp:", ignoreCase = true)
    ) {
        trimmed
    } else {
        null
    }
}
