/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.utils

import android.content.Context
import android.os.SystemClock
import com.ariya.music.BuildConfig
import com.ariya.music.R
import moe.rukamori.archivetune.constants.DiscordActivityButton1CustomUrlKey
import moe.rukamori.archivetune.constants.DiscordActivityButton1EnabledKey
import moe.rukamori.archivetune.constants.DiscordActivityButton1LabelKey
import moe.rukamori.archivetune.constants.DiscordActivityButton1UrlSourceKey
import moe.rukamori.archivetune.constants.DiscordActivityButton2CustomUrlKey
import moe.rukamori.archivetune.constants.DiscordActivityButton2EnabledKey
import moe.rukamori.archivetune.constants.DiscordActivityButton2LabelKey
import moe.rukamori.archivetune.constants.DiscordActivityButton2UrlSourceKey
import moe.rukamori.archivetune.constants.EnableTranslatorKey
import moe.rukamori.archivetune.constants.TranslatorContextsKey
import moe.rukamori.archivetune.constants.TranslatorTargetLangKey
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.discord.DiscordActivityPlatform
import moe.rukamori.archivetune.discord.DiscordActivityType
import moe.rukamori.archivetune.discord.DiscordOnlineStatus
import moe.rukamori.archivetune.discord.DiscordPresenceActivity
import moe.rukamori.archivetune.discord.DiscordPresenceAssets
import moe.rukamori.archivetune.discord.DiscordPresenceButton
import moe.rukamori.archivetune.discord.DiscordRpcEngine
import moe.rukamori.archivetune.discord.DiscordRpcTrack
import moe.rukamori.archivetune.discord.DiscordRpcUpdateGate
import moe.rukamori.archivetune.discord.DiscordSocialPresenceClient
import moe.rukamori.archivetune.discord.DiscordStatusDisplayType
import moe.rukamori.archivetune.discord.discordRpcCustomization
import moe.rukamori.archivetune.lyrics.language.LyricsTranslator
import timber.log.Timber

class DiscordRPC(
    private val context: Context,
    private val accessToken: String,
) {
    companion object {
        private const val TAG = "DiscordRPC"
    }

    private val translationCache: MutableMap<String, String> = mutableMapOf()
    private val updateGate = DiscordRpcUpdateGate()
    private var lastSongId: String? = null

    fun isRpcRunning(): Boolean = DiscordSocialPresenceClient.isStarted

    suspend fun stopActivity() {
        updateGate.reset()
        DiscordSocialPresenceClient.clearPresence(accessToken).getOrElse {
            Timber.tag(TAG).v(it, "clearPresence failed")
        }
    }

    suspend fun closeRPC() {
        updateGate.reset()
        DiscordSocialPresenceClient.close().getOrElse {
            Timber.tag(TAG).v(it, "close failed")
        }
    }

    suspend fun updateSong(
        song: Song,
        currentPlaybackTimeMillis: Long,
        isPaused: Boolean = false,
        playlistTitle: String = "",
        isMusicVideo: Boolean = false,
        force: Boolean = false,
    ) = runCatching {
        if (lastSongId != song.song.id) {
            translationCache.clear()
            DiscordImageResolver.clearCache()
            updateGate.reset()
            lastSongId = song.song.id
        }

        val appContext = context.applicationContext ?: context
        val customization = appContext.discordRpcCustomization()
        val translatedMap = translateSongFields(song)
        val appName = appContext.getString(R.string.app_name)
        val songTitle = translatedMap["{song}"] ?: song.song.title
        val artistName =
            translatedMap["{artist}"]
                ?: song.artists.joinToString { it.name }.ifBlank { appName }
        val albumName =
            translatedMap["{album}"]
                ?: song.song.albumName
                ?: song.album?.title
                ?: ""

        val track =
            DiscordRpcTrack(
                title = songTitle,
                artist = artistName,
                album = albumName,
                durationSeconds = song.song.duration,
                playlist = playlistTitle,
                appName = appName,
            )
        val fields =
            DiscordRpcEngine.resolveTextFields(
                customization = customization,
                track = track,
                isPaused = isPaused,
                pausedLabel = appContext.getString(R.string.discord_paused),
            )

        val resolvedImages = DiscordImageResolver.resolveImagesForSong(appContext, song, isMusicVideo)
        val thumbnailUrl =
            resolvedImages.thumbnailResolvedId
                ?: resolvedImages.thumbnailOriginalUrl
                ?: song.song.thumbnailUrl
        val artistUrl =
            resolvedImages.artistResolvedId
                ?: resolvedImages.artistOriginalUrl
                ?: song.artists.firstOrNull()?.thumbnailUrl
        val appIconUrl = DiscordRpcEngine.APP_ICON_URL

        val largeImage =
            DiscordRpcEngine.resolveImageSource(
                imageType = customization.largeImageType,
                customUrl = customization.largeImageCustomUrl,
                customAssetId = customization.largeImageAssetId,
                thumbnailUrl = thumbnailUrl,
                artistUrl = artistUrl,
                fallback = customization.artworkFallback,
                appIconUrl = appIconUrl,
            )
        val smallImageTypeLower = customization.smallImageType.lowercase()
        val smallImage =
            if (isPaused && smallImageTypeLower !in setOf("dontshow", "none")) {
                appIconUrl
            } else {
                DiscordRpcEngine.resolveImageSource(
                    imageType = customization.smallImageType,
                    customUrl = customization.smallImageCustomUrl,
                    customAssetId = customization.smallImageAssetId,
                    thumbnailUrl = thumbnailUrl,
                    artistUrl = artistUrl,
                    fallback = customization.artworkFallback,
                    appIconUrl = appIconUrl,
                )
            }

        val baseSongUrl = song.youtubeMusicUrl()
        val buttons = resolveButtons(song)
        val activityType = DiscordActivityType.fromPreference(customization.activityType)
        val platform = DiscordActivityPlatform.fromPreference(customization.platform)
        val status = DiscordOnlineStatus.fromPreference(customization.presenceStatus)
        val applicationId =
            DiscordRpcEngine.resolveApplicationId(
                raw = customization.customApplicationId,
                defaultId = BuildConfig.DISCORD_APPLICATION_ID_LONG,
            )
        val timestamps =
            DiscordRpcEngine.buildTimestamps(
                customization = customization,
                durationSeconds = song.song.duration,
                positionMs = currentPlaybackTimeMillis,
                nowMs = System.currentTimeMillis(),
                isPaused = isPaused,
            )

        val activity =
            DiscordPresenceActivity(
                applicationId = applicationId,
                name = fields.name,
                type = activityType,
                details = fields.details,
                state = fields.state,
                detailsUrl = baseSongUrl.toDiscordUrl(),
                assets =
                    DiscordPresenceAssets(
                        largeImage = largeImage.toDiscordImageRef(),
                        largeText = fields.largeText,
                        largeUrl = largeImage.toDiscordUrl(),
                        smallImage = smallImage.toDiscordImageRef(),
                        smallText = fields.smallText,
                        smallUrl = baseSongUrl.toDiscordUrl(),
                    ),
                buttons = buttons,
                timestamps = timestamps,
                statusDisplayType = DiscordStatusDisplayType.State,
                supportedPlatforms = platform,
                onlineStatus = status,
            )

        val signature = DiscordRpcEngine.activitySignature(activity, includeTimestamps = false)
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val minIntervalMs = customization.updateIntervalSeconds * 1000L
        if (
            !updateGate.shouldSend(
                signature = signature,
                positionMs = currentPlaybackTimeMillis,
                isPaused = isPaused,
                force = force,
                nowElapsedMs = nowElapsedMs,
                minIntervalMs = minIntervalMs,
            )
        ) {
            Timber.tag(TAG).d("Skipped unchanged Discord presence songId=%s", song.song.id)
            return@runCatching
        }

        DiscordSocialPresenceClient
            .updatePresence(
                context = appContext,
                accessToken = accessToken,
                activity = activity,
                refreshMode = customization.refreshMode,
                updateIntervalSeconds = customization.updateIntervalSeconds,
                force = force,
            ).getOrThrow()

        updateGate.markSent(
            signature = signature,
            positionMs = currentPlaybackTimeMillis,
            isPaused = isPaused,
            nowElapsedMs = SystemClock.elapsedRealtime(),
        )

        Timber.tag(TAG).i(
            "Updated Discord presence via id=%d name=%s details=%s state=%s paused=%s",
            applicationId,
            fields.name,
            fields.details,
            fields.state,
            isPaused,
        )
    }

    suspend fun updateIdle(
        playlistTitle: String = "",
        force: Boolean = false,
    ) = runCatching {
        val appContext = context.applicationContext ?: context
        val customization = appContext.discordRpcCustomization()
        val appName = appContext.getString(R.string.app_name)
        val fields =
            DiscordRpcEngine.resolveIdleFields(
                customization = customization,
                appName = appName,
                playlist = if (customization.showPlaylist) playlistTitle else "",
            )
        val applicationId =
            DiscordRpcEngine.resolveApplicationId(
                raw = customization.customApplicationId,
                defaultId = BuildConfig.DISCORD_APPLICATION_ID_LONG,
            )
        val largeImage =
            if (customization.artworkFallback.equals("none", ignoreCase = true)) {
                null
            } else {
                DiscordRpcEngine.APP_ICON_URL
            }
        val activity =
            DiscordPresenceActivity(
                applicationId = applicationId,
                name = fields.name,
                type = DiscordActivityType.fromPreference(customization.activityType),
                details = fields.details,
                state = fields.state,
                assets =
                    DiscordPresenceAssets(
                        largeImage = largeImage.toDiscordImageRef(),
                        largeText = fields.largeText,
                        largeUrl = largeImage.toDiscordUrl(),
                    ),
                timestamps = moe.rukamori.archivetune.discord.DiscordPresenceTimestamps(),
                statusDisplayType = DiscordStatusDisplayType.State,
                supportedPlatforms = DiscordActivityPlatform.fromPreference(customization.platform),
                onlineStatus = DiscordOnlineStatus.fromPreference(customization.presenceStatus),
            )
        val signature = DiscordRpcEngine.activitySignature(activity, includeTimestamps = false)
        val nowElapsedMs = SystemClock.elapsedRealtime()
        if (
            !updateGate.shouldSend(
                signature = signature,
                positionMs = 0L,
                isPaused = true,
                force = force,
                nowElapsedMs = nowElapsedMs,
                minIntervalMs = customization.updateIntervalSeconds * 1000L,
            )
        ) {
            Timber.tag(TAG).d("Skipped unchanged idle Discord presence")
            return@runCatching
        }
        DiscordSocialPresenceClient
            .updatePresence(
                context = appContext,
                accessToken = accessToken,
                activity = activity,
                refreshMode = customization.refreshMode,
                updateIntervalSeconds = customization.updateIntervalSeconds,
                force = force,
            ).getOrThrow()
        updateGate.markSent(
            signature = signature,
            positionMs = 0L,
            isPaused = true,
            nowElapsedMs = SystemClock.elapsedRealtime(),
        )
        Timber.tag(TAG).i("Updated idle Discord presence details=%s state=%s", fields.details, fields.state)
    }

    suspend fun refreshActivity(
        song: Song,
        currentPlaybackTimeMillis: Long,
        isPaused: Boolean = false,
        playlistTitle: String = "",
        isMusicVideo: Boolean = false,
    ) = runCatching {
        updateSong(
            song = song,
            currentPlaybackTimeMillis = currentPlaybackTimeMillis,
            isPaused = isPaused,
            playlistTitle = playlistTitle,
            isMusicVideo = isMusicVideo,
            force = true,
        ).getOrThrow()
    }

    private suspend fun translateSongFields(song: Song): Map<String, String> {
        val translatorEnabled = context.dataStore[EnableTranslatorKey] ?: false
        if (!translatorEnabled) return emptyMap()

        val contextList =
            (context.dataStore[TranslatorContextsKey] ?: "{song}")
                .split(",")
                .map { it.trim() }
        val targetLang = context.dataStore[TranslatorTargetLangKey] ?: "ENGLISH"
        val rawMap =
            mapOf(
                "{song}" to song.song.title,
                "{artist}" to song.artists.joinToString { it.name },
                "{album}" to (song.song.albumName ?: song.album?.title ?: ""),
            )
        val translatedMap = mutableMapOf<String, String>()

        runCatching {
            contextList.forEach { key ->
                val value = rawMap[key]?.takeIf { it.isNotBlank() } ?: return@forEach
                val cacheKey = "${song.song.id}:$key:$targetLang"
                val cached = translationCache[cacheKey]
                if (cached != null) {
                    translatedMap[key] = cached
                } else {
                    val translated =
                        runCatching {
                            LyricsTranslator.translateText(value, targetLang)
                        }.getOrElse {
                            Timber.tag(TAG).e(it, "Translation failed for %s", key)
                            value
                        }
                    translationCache[cacheKey] = translated
                    translatedMap[key] = translated
                }
            }
        }.onFailure {
            Timber.tag(TAG).e(it, "Translator init failed")
        }

        return translatedMap
    }

    private suspend fun resolveButtons(song: Song): List<DiscordPresenceButton> {
        val button1Label = context.dataStore[DiscordActivityButton1LabelKey] ?: "Listen on YouTube Music"
        val button1Enabled = context.dataStore[DiscordActivityButton1EnabledKey] ?: true
        val button2Label = context.dataStore[DiscordActivityButton2LabelKey] ?: "Go to Ariya"
        val button2Enabled = context.dataStore[DiscordActivityButton2EnabledKey] ?: true
        val button1UrlSource = context.dataStore[DiscordActivityButton1UrlSourceKey] ?: "songurl"
        val button1CustomUrl = context.dataStore[DiscordActivityButton1CustomUrlKey] ?: ""
        val button2UrlSource = context.dataStore[DiscordActivityButton2UrlSourceKey] ?: "custom"
        val button2CustomUrl =
            context.dataStore[DiscordActivityButton2CustomUrlKey]
                ?: "https://github.com/vickyhubhai/Ariya"

        return buildList {
            if (button1Enabled) {
                val url = resolveUrl(button1UrlSource, song, button1CustomUrl)
                if (button1Label.isNotBlank() && !url.isNullOrBlank()) {
                    add(DiscordPresenceButton(button1Label.toButtonLabel(), url))
                }
            }

            if (button2Enabled) {
                val url = resolveUrl(button2UrlSource, song, button2CustomUrl)
                if (button2Label.isNotBlank() && !url.isNullOrBlank()) {
                    add(DiscordPresenceButton(button2Label.toButtonLabel(), url))
                }
            }
        }.take(2)
    }

    private fun resolveUrl(
        source: String,
        song: Song,
        custom: String,
    ): String? =
        when (source.lowercase()) {
            "songurl" -> {
                song.youtubeMusicUrl()
            }

            "artisturl" -> {
                song.discordArtistMusicUrl()
            }

            "albumurl" -> {
                song.discordAlbumMusicUrl()
            }

            "custom" -> {
                custom.normalizeUrl()
            }

            else -> {
                null
            }
        }?.toDiscordUrl()

    private fun String.normalizeUrl(): String? {
        val trimmed = trim()
        if (trimmed.isBlank()) return null
        return if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun String?.toDiscordUrl(): String? = this?.normalizeUrl()?.take(256)

    // Raw Discord asset IDs (snowflakes / custom asset keys) must pass through unchanged;
    // only real web URLs are asset-registered by DiscordAssetRegistrar.
    private fun String?.toDiscordImageRef(): String? =
        this?.trim()?.takeIf { it.isNotEmpty() }?.take(256)

    private fun String.toButtonLabel(): String = trim().take(32).ifBlank { context.getString(R.string.app_name) }

    private fun Song.youtubeMusicUrl(): String? =
        song.id
            .takeUnless { song.isLocal || it.isLocalMediaId() }
            ?.let { "https://music.youtube.com/watch?v=$it" }

    private fun Song.discordArtistMusicUrl(): String? {
        if (song.isLocal || song.id.isLocalMediaId()) return null

        return artists.firstNotNullOfOrNull { artist ->
            (artist.channelId ?: artist.id)
                .takeUnless { it.isBlank() || it.isLocalArtistId() || it.isLocalMediaId() }
                ?.let { "https://music.youtube.com/channel/$it" }
        }
    }

    private fun String.isLocalArtistId(): Boolean =
        startsWith("LOCAL_ARTIST_") ||
            startsWith("LA") ||
            contains("privately_owned_artist", ignoreCase = true)
}
