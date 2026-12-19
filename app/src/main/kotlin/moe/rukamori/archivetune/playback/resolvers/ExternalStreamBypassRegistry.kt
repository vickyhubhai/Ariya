/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.resolvers

import android.net.Uri
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks direct HTTP/HTTPS stream URLs (Live Radio, Subsonic/Navidrome, Podcast RSS,
 * LibriVox Audiobooks) so ExoPlayer plays them directly via OkHttp without YouTube resolution,
 * chunked range requests, or cache corruption.
 */
object ExternalStreamBypassRegistry {
    private val directUrls = ConcurrentHashMap.newKeySet<String>()

    fun register(url: String) {
        if (url.isNotBlank()) directUrls.add(url)
    }

    fun isRegistered(uri: Uri): Boolean = directUrls.contains(uri.toString())

    fun isBypassMediaKey(key: String?): Boolean {
        if (key.isNullOrBlank()) return false
        return key.startsWith("radio:") ||
            key.startsWith("subsonic:") ||
            key.startsWith("pod:") ||
            key.startsWith("book:")
    }
}
