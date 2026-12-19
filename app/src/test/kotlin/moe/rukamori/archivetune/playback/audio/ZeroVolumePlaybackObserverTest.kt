/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeroVolumePlaybackObserverTest {

    @Test
    fun `pauses when volume drops to zero and resumes when restored`() {
        var playing = true
        var pauses = 0
        var resumes = 0
        val observer = ZeroVolumePlaybackObserver(
            isPauseOnZeroVolumeEnabled = { true },
            isPlaying = { playing },
            onPausePlayback = {
                playing = false
                pauses++
            },
            onResumePlayback = {
                playing = true
                resumes++
            },
            initialVolume = 8,
        )

        observer.onVolumeChanged(currentVolume = 0, isMuted = false)
        assertEquals(1, pauses)
        assertTrue(observer.pausedByZeroVolume)

        observer.onVolumeChanged(currentVolume = 5, isMuted = false)
        assertEquals(1, resumes)
        assertFalse(observer.pausedByZeroVolume)
    }

    @Test
    fun `blocks manual play while muted and paused on zero volume enabled`() {
        val observer = ZeroVolumePlaybackObserver(
            isPauseOnZeroVolumeEnabled = { true },
            isPlaying = { false },
            onPausePlayback = {},
            onResumePlayback = {},
            initialVolume = 0,
        )

        assertTrue(observer.shouldBlockPlayAction())
    }
}
