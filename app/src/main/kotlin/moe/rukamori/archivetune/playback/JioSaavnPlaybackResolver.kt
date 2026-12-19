/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback

import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import moe.rukamori.archivetune.constants.AudioQuality
import moe.rukamori.archivetune.constants.JioSaavnFallbackKey
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.response.PlayerResponse
import moe.rukamori.archivetune.jiosaavn.JioSaavnService
import moe.rukamori.archivetune.playback.resolvers.loaderBlocking
import moe.rukamori.archivetune.playback.resolvers.persistPlaybackFormat
import moe.rukamori.archivetune.utils.YTPlayerUtils
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get
import timber.log.Timber

/**
 * Opt-in JioSaavn resolve. It never replaces YouTube metadata or the queue; it
 * only supplies a real CDN URL when the user asks for it.
 */
internal fun MusicService.resolveJioSaavnPlaybackDataSpec(
    dataSpec: DataSpec,
    mediaId: String,
    networkCacheKey: String,
    knownContentLength: Long?,
    isMeteredConnection: Boolean,
    requireRequestedBitrate: Boolean = false,
): DataSpec? {
    val enabled = loaderBlocking { runCatching { dataStore.get(JioSaavnFallbackKey, false) }.getOrDefault(false) }
    if (!enabled) return null

    val song =
        currentSong.value?.takeIf { it.song.id == mediaId }
            ?: loaderBlocking(Dispatchers.IO) { database.song(mediaId).firstOrNull() }
            ?: return null
    val artists = song.artists.map { it.name }.filter { it.isNotBlank() }.joinToString(", ")
    if (song.song.title.isBlank() || artists.isBlank()) return null

    val targetKbps = jioSaavnTargetKbps(audioQuality, isMeteredConnection)
    val stream =
        loaderBlocking(Dispatchers.IO) {
            JioSaavnService.resolve(
                title = song.song.title,
                artist = artists,
                album = song.song.albumName,
                durationSeconds = song.song.duration,
                targetKbps = targetKbps,
            )
        } ?: return null

    if (requireRequestedBitrate && (stream.kbps ?: 0) < targetKbps) {
        Timber.tag("JioSaavn").i(
            "Skipping %s for Ultra/Maximum: only %s kbps available",
            mediaId,
            stream.kbps ?: "unknown",
        )
        return null
    }

    val format =
        PlayerResponse.StreamingData.Format(
            // Not 0: itag 0 is treated as a local FLAC marker by the format
            // store. 140 is the AAC-LC tag this stream is actually delivered as.
            itag = 140,
            url = stream.url,
            mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
            bitrate = stream.kbps?.times(1000) ?: 0,
            width = null,
            height = null,
            contentLength = null,
            quality = "medium",
            fps = null,
            qualityLabel = null,
            averageBitrate = stream.kbps?.times(1000),
            audioQuality = "AUDIO_QUALITY_HIGH",
            approxDurationMs = song.song.duration.takeIf { it > 0 }?.times(1000)?.toString(),
            audioSampleRate = 44_100,
            audioChannels = 2,
            loudnessDb = null,
            lastModified = null,
            signatureCipher = null,
            cipher = null,
        )

    val playbackData =
        YTPlayerUtils.PlaybackData(
            audioConfig = null,
            videoDetails = null,
            playbackTracking = null,
            format = format,
            streamUrl = stream.url,
            streamExpiresInSeconds = stream.expiresInSeconds,
            authFingerprint = YouTube.currentPlaybackAuthState().fingerprint,
        )

    Timber.tag("JioSaavn").i(
        "Resolved %s via JioSaavn at %s kbps (%s)",
        mediaId,
        stream.kbps ?: "unknown",
        stream.url.substringBefore('?'),
    )
    return persistPlaybackFormat(
        dataSpec = dataSpec,
        mediaId = mediaId,
        networkCacheKey = networkCacheKey,
        knownContentLength = knownContentLength,
        playbackData = playbackData,
    )
}

internal fun shouldPreferJioSaavn(
    audioQuality: AudioQuality,
    isMeteredConnection: Boolean,
    shouldBypassFlac: Boolean,
): Boolean {
    if (shouldBypassFlac) return false
    return when (audioQuality) {
        AudioQuality.ULTRA_HIGH, AudioQuality.HIGHEST -> true
        AudioQuality.AUTO -> !isMeteredConnection
        AudioQuality.HIGH, AudioQuality.LOW -> false
    }
}

private fun jioSaavnTargetKbps(
    audioQuality: AudioQuality,
    isMeteredConnection: Boolean,
): Int =
    when (audioQuality) {
        AudioQuality.LOW -> 48
        AudioQuality.HIGH -> 128
        AudioQuality.HIGHEST -> 256
        AudioQuality.ULTRA_HIGH -> 320
        AudioQuality.AUTO -> if (isMeteredConnection) 128 else 320
    }
