package moe.rukamori.archivetune.playback.resolvers

import moe.rukamori.archivetune.constants.FlacQuality
import moe.rukamori.archivetune.db.entities.Song

data class StreamUrl(
    val url: String,
    val expiresAtMs: Long,
    val codec: String? = null,
    val bitsPerSample: Int? = null,
    val sampleRateHz: Int? = null,
    val bitrateKbps: Int? = null,
    val coverArtUrl: String? = null,
    val origin: String,
    val requestHeaders: Map<String, String> = emptyMap(),
)

interface LosslessStreamResolver {
    suspend fun resolve(song: Song, quality: FlacQuality): StreamUrl?

    suspend fun resolveCandidates(
        song: Song,
        quality: FlacQuality,
        timeoutMs: Long = DEFAULT_DOWNLOAD_RESOLVE_TIMEOUT_MS,
    ): List<StreamUrl> = listOfNotNull(resolve(song, quality))

    companion object {
        const val DEFAULT_DOWNLOAD_RESOLVE_TIMEOUT_MS = 25_000L
    }
}

