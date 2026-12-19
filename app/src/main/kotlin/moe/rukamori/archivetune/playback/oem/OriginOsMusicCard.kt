/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.oem

import android.os.Build
import android.os.Bundle
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * OriginOS (vivo / iQOO) lock-screen card & Origin Island bridge (`com.vivo.musicwidgetmix`).
 */
internal object OriginOsMusicCard {
    const val PACKAGE = "com.vivo.musicwidgetmix"
    const val SERVICE_ACTION = "com.vivo.musicwidgetmix.support.service"

    const val KEY_SUPPORT_EVENT = "vivomusicmix.media.metadata.support_event"
    private const val EVENT_PLAY_CONTROL = 1L
    private const val EVENT_MUSIC_INFO = 1L shl 1
    private const val EVENT_MUSIC_IMAGE = 1L shl 2
    private const val EVENT_LYRICS = 1L shl 3
    private const val EVENT_SEEK_POSITION = 1L shl 4
    private const val EVENT_FAVORITE = 1L shl 6
    private const val EVENT_LOOP_MODE = 1L shl 7
    private const val EVENT_LIST_CURRENT = 1L shl 8
    private const val EVENT_LIST_FAVORITE = 1L shl 9
    private const val EVENT_LIST_LOCAL = 1L shl 10

    const val SUPPORTED_EVENTS = EVENT_PLAY_CONTROL or EVENT_MUSIC_INFO or EVENT_MUSIC_IMAGE or
        EVENT_LYRICS or EVENT_SEEK_POSITION or EVENT_FAVORITE or EVENT_LOOP_MODE or
        EVENT_LIST_CURRENT or EVENT_LIST_FAVORITE or EVENT_LIST_LOCAL

    const val EXTRA_KEY_ACTION = "vivomusicmix.meida.extra.key.action"
    const val ACTION_LRC_CHANGE = "vivomusicmix.extra.lrc_change"
    const val EXTRA_KEY_LYRIC = "vivomusicmix.extra.key.lyric"
    const val EXTRA_KEY_MEDIA_ID = "vivomusicmix.extra.key.meidia_id"

    const val KEY_LOOP_MODE = "vivomusicmix.media.metadata.LOOP_MODE"
    const val LOOP_MODE_LIST = 1
    const val LOOP_MODE_SINGLE = 2
    const val LOOP_MODE_RANDOM = 3
    const val ACTION_PLAY_MODE = "vivomusicmix.media.action.PLAY_MODE"

    data class TimedLyricLine(val timeMs: Long, val text: String)
    data class PlayerLyrics(val trackId: String, val lines: List<TimedLyricLine>)

    private val _playerLyrics = MutableStateFlow<PlayerLyrics?>(null)
    val playerLyrics: StateFlow<PlayerLyrics?> = _playerLyrics

    fun publishPlayerLyrics(trackId: String, lines: List<TimedLyricLine>) {
        _playerLyrics.value = PlayerLyrics(trackId, lines)
    }

    fun isSupportedDevice(manufacturer: String = Build.MANUFACTURER): Boolean {
        val m = manufacturer.lowercase(Locale.ROOT)
        return m.contains("vivo") || m.contains("iqoo")
    }

    fun lrcOf(lines: List<TimedLyricLine>): String? {
        val timed = lines.filter { it.timeMs >= 0 && it.text.isNotBlank() }.sortedBy { it.timeMs }
        if (timed.isEmpty() || timed.all { it.timeMs == 0L }) return null
        return timed.joinToString("\n") { line ->
            val totalCs = line.timeMs / 10
            val minutes = totalCs / 6000
            val seconds = (totalCs / 100) % 60
            val centis = totalCs % 100
            "[%02d:%02d.%02d]%s".format(Locale.ROOT, minutes, seconds, centis, line.text.replace('\n', ' '))
        }
    }

    fun sessionExtras(
        mediaId: String?,
        lrc: String?,
        shuffleEnabled: Boolean,
        repeatMode: Int,
    ): Bundle = Bundle().apply {
        putLong(KEY_SUPPORT_EVENT, SUPPORTED_EVENTS)
        putInt(KEY_LOOP_MODE, loopModeOf(shuffleEnabled, repeatMode))
        if (!mediaId.isNullOrBlank() && !lrc.isNullOrBlank()) {
            putString(EXTRA_KEY_ACTION, ACTION_LRC_CHANGE)
            putString(EXTRA_KEY_LYRIC, lrc)
            putString(EXTRA_KEY_MEDIA_ID, mediaId)
        }
    }

    fun loopModeOf(shuffleEnabled: Boolean, repeatMode: Int): Int = when {
        shuffleEnabled -> LOOP_MODE_RANDOM
        repeatMode == Player.REPEAT_MODE_ONE -> LOOP_MODE_SINGLE
        else -> LOOP_MODE_LIST
    }
}
