/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputStallWatchTest {

    @Test
    fun `detects stalled clock when written frames stop advancing`() {
        val watch = OutputStallWatch(limitMs = 2_500L)

        assertFalse(watch.stalled(positionUs = 1_000_000L, nowMs = 100L))
        assertFalse(watch.stalled(positionUs = 1_000_000L, nowMs = 2_599L))
        assertTrue(watch.stalled(positionUs = 1_000_000L, nowMs = 2_600L))
    }

    @Test
    fun `resets deadline whenever playback position advances`() {
        val watch = OutputStallWatch(limitMs = 2_500L)

        assertFalse(watch.stalled(positionUs = 1_000_000L, nowMs = 100L))
        assertFalse(watch.stalled(positionUs = 1_000_000L, nowMs = 2_000L))
        assertFalse(watch.stalled(positionUs = 1_050_000L, nowMs = 2_100L))
        assertFalse(watch.stalled(positionUs = 1_050_000L, nowMs = 4_599L))
        assertTrue(watch.stalled(positionUs = 1_050_000L, nowMs = 4_600L))

        watch.reset()
        assertFalse(watch.stalled(positionUs = 1_050_000L, nowMs = 4_601L))
    }
}
