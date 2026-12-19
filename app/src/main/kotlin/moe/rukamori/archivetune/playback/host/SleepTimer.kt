package moe.rukamori.archivetune.playback.host

import moe.rukamori.archivetune.playback.MusicService

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AdvancedSleepTimer(
    private val scope: CoroutineScope,
    private val player: Player,
    private val onWindDownFactorChanged: (Float) -> Unit = {},
) : Player.Listener {

    private var timerJob: Job? = null

    private val _remainingSeconds = MutableStateFlow(0L)
    val remainingSeconds = _remainingSeconds.asStateFlow()

    private val _pauseWhenSongEnd = MutableStateFlow(false)
    val pauseWhenSongEnd = _pauseWhenSongEnd.asStateFlow()

    fun start(minutes: Int) {
        stop()
        if (minutes == -1) {
            _pauseWhenSongEnd.value = true
            player.addListener(this)
        } else {
            val totalSeconds = minutes.coerceAtLeast(1) * 60L
            _remainingSeconds.value = totalSeconds
            timerJob = scope.launch {
                val windDownSec = WIND_DOWN_SECONDS.coerceAtMost(totalSeconds)
                while (_remainingSeconds.value > windDownSec) {
                    delay(1_000L)
                    _remainingSeconds.value -= 1L
                }
                val windDownMs = windDownSec * 1_000L
                if (windDownMs > 0L) {
                    val steps = (windDownMs / WIND_DOWN_STEP_MS).toInt().coerceAtLeast(1)
                    val totalWaitMs = windDownMs
                    var elapsedMs = 0L
                    for (step in 1..steps) {
                        delay(WIND_DOWN_STEP_MS)
                        elapsedMs += WIND_DOWN_STEP_MS
                        val progress = (elapsedMs.toFloat() / totalWaitMs.toFloat()).coerceIn(0f, 1f)
                        val remainingGain = 1f - progress
                        onWindDownFactorChanged(remainingGain * remainingGain)
                        _remainingSeconds.value = ((totalWaitMs - elapsedMs + 999L) / 1_000L).coerceAtLeast(0L)
                    }
                }
                player.pause()
                stop()
            }
        }
    }

    fun stop() {
        timerJob?.cancel()
        timerJob = null
        _remainingSeconds.value = 0L
        _pauseWhenSongEnd.value = false
        onWindDownFactorChanged(1f)
        player.removeListener(this)
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (_pauseWhenSongEnd.value) {
            player.pause()
            stop()
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED && _pauseWhenSongEnd.value) {
            player.pause()
            stop()
        }
    }

    private companion object {
        const val WIND_DOWN_SECONDS = 4L
        const val WIND_DOWN_STEP_MS = 200L
    }
}
