package moe.rukamori.archivetune.flaccore.streaming

data class FlacStreamUrl(
    val url: String,
    val expiresAtMs: Long,
    val codec: String? = null,
    val bitsPerSample: Int? = null,
    val sampleRateHz: Int? = null,
    val bitrateKbps: Int? = null,
    val coverArtUrl: String? = null,
    val origin: String,
    val requestHeaders: Map<String, String> = emptyMap(),
    // Segmented-delivery kind ("hls"/"dash") when the source serves a manifest
    // instead of a direct file; null for direct-file streams.
    val transport: String? = null,
)
