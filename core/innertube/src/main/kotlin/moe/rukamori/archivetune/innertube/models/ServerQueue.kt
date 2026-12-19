/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.innertube.models

data class ServerQueue(
    val tracks: List<SongItem>,
    val currentIndex: Int,
    val watchedAtEpochSeconds: Long?,
)
