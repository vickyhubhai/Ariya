/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.discord

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import moe.rukamori.archivetune.constants.*
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get

private interface PrefReader {
    fun <T> get(key: Preferences.Key<T>, default: T): T
}

fun Context.discordRpcCustomization(): DiscordRpcCustomization {
    val prefs = dataStore
    return buildCustomization(
        object : PrefReader {
            override fun <T> get(key: Preferences.Key<T>, default: T): T = prefs.get(key, default)
        },
    )
}

fun Preferences.toDiscordRpcCustomization(): DiscordRpcCustomization =
    buildCustomization(
        object : PrefReader {
            override fun <T> get(key: Preferences.Key<T>, default: T): T =
                this@toDiscordRpcCustomization[key] ?: default
        },
    )

private fun buildCustomization(reader: PrefReader): DiscordRpcCustomization =
    with(reader) {
        DiscordRpcCustomization(
            template =
                DiscordRpcTemplate.fromKey(
                    get(DiscordRpcTemplateKey, DiscordRpcTemplate.DEFAULT.key),
                ).key,
            showWhenPaused = get(DiscordShowWhenPausedKey, false),
            showTitle = get(DiscordRpcShowTitleKey, true),
            showArtist = get(DiscordRpcShowArtistKey, true),
            showAlbum = get(DiscordRpcShowAlbumKey, true),
            showPlaylist = get(DiscordRpcShowPlaylistKey, true),
            showTimestamp = get(DiscordRpcShowTimestampKey, true),
            showDuration = get(DiscordRpcShowDurationKey, true),
            customTitleTemplate = get(DiscordRpcCustomTitleKey, ""),
            customDetailsTemplate = get(DiscordRpcCustomDetailsKey, ""),
            customStateTemplate = get(DiscordRpcCustomStateKey, ""),
            customLargeTextTemplate = get(DiscordRpcCustomLargeTextKey, ""),
            customSmallTextTemplate = get(DiscordRpcCustomSmallTextKey, ""),
            aestheticTitleTemplate =
                get(DiscordRpcAestheticTitleKey, DiscordRpcEngine.DEFAULT_AESTHETIC_TITLE),
            aestheticStateTemplate =
                get(DiscordRpcAestheticStateKey, DiscordRpcEngine.DEFAULT_AESTHETIC_STATE),
            pausedDetailsTemplate = get(DiscordRpcPausedDetailsKey, ""),
            pausedStateTemplate = get(DiscordRpcPausedStateKey, ""),
            pausedSmallTextTemplate = get(DiscordRpcPausedTextKey, ""),
            idleDetailsTemplate =
                get(DiscordRpcIdleDetailsKey, DiscordRpcEngine.DEFAULT_IDLE_DETAILS),
            idleStateTemplate =
                get(DiscordRpcIdleStateKey, DiscordRpcEngine.DEFAULT_IDLE_STATE),
            hideWhenIdle = get(DiscordRpcHideWhenIdleKey, true),
            refreshMode =
                DiscordRpcRefreshMode.fromKey(
                    get(DiscordRpcRefreshModeKey, DiscordRpcRefreshMode.EVENT_DRIVEN.key),
                ).key,
            updateIntervalSeconds =
                DiscordRpcEngine.resolveUpdateIntervalSeconds(
                    get(
                        DiscordRpcUpdateIntervalKey,
                        DiscordRpcEngine.MIN_UPDATE_INTERVAL_SECONDS.toString(),
                    ),
                ),
            artworkFallback =
                DiscordArtworkFallback.fromKey(
                    get(DiscordRpcArtworkFallbackKey, DiscordArtworkFallback.APP_ICON.key),
                ).key,
            largeImageType = get(DiscordLargeImageTypeKey, "thumbnail"),
            largeImageCustomUrl = get(DiscordLargeImageCustomUrlKey, ""),
            largeImageAssetId = get(DiscordRpcLargeImageAssetIdKey, ""),
            smallImageType = get(DiscordSmallImageTypeKey, "artist"),
            smallImageCustomUrl = get(DiscordSmallImageCustomUrlKey, ""),
            smallImageAssetId = get(DiscordRpcSmallImageAssetIdKey, ""),
            largeTextSource = get(DiscordLargeTextSourceKey, "album"),
            largeTextCustom = get(DiscordLargeTextCustomKey, ""),
            nameSource = get(DiscordActivityNameKey, "APP"),
            detailsSource = get(DiscordActivityDetailsKey, "SONG"),
            stateSource = get(DiscordActivityStateKey, "ARTIST"),
            activityType = get(DiscordActivityTypeKey, "LISTENING"),
            platform = get(DiscordActivityPlatformKey, "android"),
            presenceStatus = get(DiscordPresenceStatusKey, "online"),
            customApplicationId = get(DiscordRpcCustomApplicationIdKey, ""),
            autoConnectOnLaunch = get(DiscordRpcAutoConnectOnLaunchKey, true),
            autoConnectOnMusicStart = get(DiscordRpcAutoConnectOnMusicStartKey, true),
            disconnectOnStop = get(DiscordRpcDisconnectOnStopKey, true),
        )
    }

suspend fun Context.resetDiscordRpcCustomization() {
    dataStore.edit { prefs ->
        prefs.remove(DiscordActivityNameKey)
        prefs.remove(DiscordActivityDetailsKey)
        prefs.remove(DiscordActivityStateKey)
        prefs.remove(DiscordActivityButton1LabelKey)
        prefs.remove(DiscordActivityButton1UrlSourceKey)
        prefs.remove(DiscordActivityButton1CustomUrlKey)
        prefs.remove(DiscordActivityButton2LabelKey)
        prefs.remove(DiscordActivityButton2UrlSourceKey)
        prefs.remove(DiscordActivityButton2CustomUrlKey)
        prefs.remove(DiscordActivityButton1EnabledKey)
        prefs.remove(DiscordActivityButton2EnabledKey)
        prefs.remove(DiscordShowWhenPausedKey)
        prefs.remove(DiscordActivityTypeKey)
        prefs.remove(DiscordPresenceStatusKey)
        prefs.remove(DiscordLargeImageTypeKey)
        prefs.remove(DiscordLargeTextSourceKey)
        prefs.remove(DiscordLargeTextCustomKey)
        prefs.remove(DiscordLargeImageCustomUrlKey)
        prefs.remove(DiscordSmallImageTypeKey)
        prefs.remove(DiscordSmallImageCustomUrlKey)
        prefs.remove(DiscordActivityPlatformKey)
        prefs.remove(DiscordRpcTemplateKey)
        prefs.remove(DiscordRpcShowTitleKey)
        prefs.remove(DiscordRpcShowArtistKey)
        prefs.remove(DiscordRpcShowAlbumKey)
        prefs.remove(DiscordRpcShowPlaylistKey)
        prefs.remove(DiscordRpcShowTimestampKey)
        prefs.remove(DiscordRpcShowDurationKey)
        prefs.remove(DiscordRpcCustomTitleKey)
        prefs.remove(DiscordRpcCustomDetailsKey)
        prefs.remove(DiscordRpcCustomStateKey)
        prefs.remove(DiscordRpcCustomLargeTextKey)
        prefs.remove(DiscordRpcCustomSmallTextKey)
        prefs.remove(DiscordRpcAestheticTitleKey)
        prefs.remove(DiscordRpcAestheticStateKey)
        prefs.remove(DiscordRpcPausedDetailsKey)
        prefs.remove(DiscordRpcPausedStateKey)
        prefs.remove(DiscordRpcPausedTextKey)
        prefs.remove(DiscordRpcIdleDetailsKey)
        prefs.remove(DiscordRpcIdleStateKey)
        prefs.remove(DiscordRpcHideWhenIdleKey)
        prefs.remove(DiscordRpcRefreshModeKey)
        prefs.remove(DiscordRpcUpdateIntervalKey)
        prefs.remove(DiscordRpcArtworkFallbackKey)
        prefs.remove(DiscordRpcLargeImageAssetIdKey)
        prefs.remove(DiscordRpcSmallImageAssetIdKey)
        prefs.remove(DiscordRpcCustomApplicationIdKey)
        prefs.remove(DiscordRpcAutoConnectOnLaunchKey)
        prefs.remove(DiscordRpcAutoConnectOnMusicStartKey)
        prefs.remove(DiscordRpcDisconnectOnStopKey)
    }
}
