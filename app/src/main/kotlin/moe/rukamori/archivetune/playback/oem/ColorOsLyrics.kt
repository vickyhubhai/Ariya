/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.oem

import android.os.Build
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import moe.rukamori.archivetune.models.MediaMetadata
import java.util.Locale

/**
 * ColorOS / OxygenOS / Realme UI launcher & lockscreen lyrics JSON payload (`lyricInfo`).
 */
internal class ColorOsLyrics {
    companion object {
        const val KEY = "lyricInfo"

        fun isSupportedDevice(manufacturer: String = Build.MANUFACTURER): Boolean =
            manufacturer.lowercase(Locale.ROOT).let {
                it.contains("oppo") || it.contains("oneplus") || it.contains("realme")
            }

        fun lrcOf(lines: List<OriginOsMusicCard.TimedLyricLine>): String? = OriginOsMusicCard.lrcOf(lines)
    }

    data class Token(val key: String, val generation: Long)

    private var token: Token? = null
    private var generation = 0L
    private var lrc: String? = null

    fun select(track: MediaMetadata?): Token? {
        val key = track?.id?.takeIf { it.isNotBlank() }
            ?: track?.let { "${it.title}|${it.artists.joinToString { a -> a.name }}|${it.duration}" }
        if (key != token?.key) {
            generation++
            token = key?.let { Token(it, generation) }
            lrc = null
        }
        return token
    }

    fun accept(expected: Token, value: String?): Boolean {
        if (expected != token) return false
        lrc = value?.takeIf { it.length <= 120_000 }
        return true
    }

    fun payload(track: MediaMetadata?, provider: String = "Ariya"): String? {
        val current = token ?: return null
        track ?: return null
        val artistName = track.artists.joinToString { it.name }.ifBlank { "Unknown" }
        return buildJsonObject {
            put("songName", track.title)
            put("artist", artistName)
            put("songId", track.id)
            put("trackKey", current.key)
            put("sessionGeneration", current.generation)
            put("provider", provider)
            put("lyricType", 0)
            put("lyric", lrc.orEmpty())
            put("noLyric", lrc == null)
        }.toString()
    }
}
