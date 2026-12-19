package moe.rukamori.archivetune.addons

import kotlinx.serialization.Serializable

enum class AddonFormat {
    BITCHORD_INDEX,
    BITCHORD_HTTP,
    ARCHIVETUNE_ARCH,
}

@Serializable
data class AddonQualityOption(
    val value: String,
    val label: String,
)

@Serializable
data class AddonDescriptor(
    val id: String,
    val name: String,
    val author: String = "",
    val version: String = "",
    val code: Int = 0,
    val type: String = "MODULE",
    val description: String = "",
    val tags: List<String> = emptyList(),
    val downloadUrl: String = "",
    val icon: String? = null,
    val lastUpdated: String = "",
    val format: AddonFormat = AddonFormat.BITCHORD_INDEX,
    val qualityOptions: List<AddonQualityOption> = emptyList(),
    val defaultSettings: Map<String, String> = emptyMap(),
    val repositoryUrl: String = "",
    // BitChord manifest flags (OpenTune protocol port): an HTTP add-on may forbid downloads
    // (allowDownloads=false) or require a wired/USB/HDMI output (checkValidLossless=true).
    val allowDownloads: Boolean = true,
    val outputRequired: Boolean = false,
)

@Serializable
data class AddonRepository(
    val id: String,
    val name: String,
    val url: String,
    val format: AddonFormat = AddonFormat.BITCHORD_INDEX,
    val enabled: Boolean = true,
    val lastSyncedAtMs: Long = 0L,
    val pickedQuality: String? = null,
)

@Serializable
data class AddonTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val isrc: String? = null,
    val streamUrl: String? = null,
    val artworkUrl: String? = null,
)

@Serializable
data class AddonStream(
    val url: String,
    val expiresAtMs: Long = 0L,
    val codec: String? = null,
    val bitsPerSample: Int? = null,
    val sampleRateHz: Int? = null,
    val bitrateKbps: Int? = null,
    val coverArtUrl: String? = null,
    val origin: String = "",
    val headers: Map<String, String> = emptyMap(),
    // Segmented-delivery kind reported by the add-on ("hls"/"dash"), null for a direct file.
    val transport: String? = null,
) {
    val isLossless: Boolean get() = codec?.lowercase() in LOSSLESS_CODECS

    companion object {
        val LOSSLESS_CODECS = setOf("flac", "alac", "pcm", "wav")
    }
}

@Serializable
data class AddonCheckResult(
    val ok: Boolean,
    val latencyMs: Long,
    val tracksFound: Int,
    val message: String,
)

class AddonFormatException(message: String) : IllegalArgumentException(message)

interface AddonConfigStore {
    suspend fun getRepositories(): List<AddonRepository>
    suspend fun saveRepositories(repositories: List<AddonRepository>)
}
