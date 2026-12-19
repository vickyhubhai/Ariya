package moe.rukamori.archivetune.lossless

import moe.rukamori.archivetune.addons.AddonManager
import moe.rukamori.archivetune.constants.FlacQuality
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.flaccore.model.TrackQuery
import moe.rukamori.archivetune.flaccore.streaming.FlacStreamRegistry
import moe.rukamori.archivetune.flaccore.streaming.FlacStreamUrl
import moe.rukamori.archivetune.playback.resolvers.LosslessStreamResolver
import moe.rukamori.archivetune.playback.resolvers.StreamUrl
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FlacCoreLosslessStreamResolver @Inject constructor(
    private val registry: FlacStreamRegistry,
    private val addonManager: AddonManager,
) : LosslessStreamResolver {
    override suspend fun resolve(song: Song, quality: FlacQuality): StreamUrl? {
        val flacUrl = registry.resolve(buildQuery(song), quality.streamQuality) ?: return null
        return flacUrl.toStreamUrl()
    }

    override suspend fun resolveCandidates(
        song: Song,
        quality: FlacQuality,
        timeoutMs: Long,
    ): List<StreamUrl> =
        registry
            .resolveAll(buildQuery(song), quality.streamQuality, timeoutMs = timeoutMs)
            // Downloads need a direct file the add-on permits saving: segmented
            // (HLS/DASH) candidates and add-ons declaring allowDownloads=false drop out.
            .filter { it.transport == null && addonManager.allowsDownloads(it.origin) }
            .map { it.toStreamUrl() }

    private fun buildQuery(song: Song): TrackQuery {
        val artistName = song.artists.mapNotNull { it.name.takeIf(String::isNotBlank) }.joinToString(", ")
        return TrackQuery(
            artist = artistName,
            title = song.title,
            album = song.album?.title,
            isrc = song.song.isrc?.takeIf { it.isNotBlank() },
            durationMs = song.song.duration.takeIf { it > 0 }?.times(1000L) ?: 0L,
            explicit = song.song.explicit,
        )
    }

    private fun FlacStreamUrl.toStreamUrl(): StreamUrl =
        StreamUrl(
            url = url,
            expiresAtMs = expiresAtMs,
            codec = codec,
            bitsPerSample = bitsPerSample,
            sampleRateHz = sampleRateHz,
            bitrateKbps = bitrateKbps,
            coverArtUrl = coverArtUrl,
            origin = origin,
            requestHeaders = requestHeaders,
        )
}
