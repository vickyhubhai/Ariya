package moe.rukamori.archivetune.wear.sync

import kotlinx.serialization.Serializable

@Serializable
data class WearPlaybackState(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val trackId: String? = null,
    val trackTitle: String? = null,
    val trackArtist: String? = null,
    val trackAlbum: String? = null,
    val trackArtworkUrl: String? = null,
    val connectionStatus: String = "disconnected",
    val timestampMs: Long = System.currentTimeMillis()
)
