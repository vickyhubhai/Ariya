/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

/**
 * Flags an output whose clock stopped moving while it refuses more audio: the
 * device stopped consuming (rerouted when Android Auto / USB DAC unplugged)
 * without reporting itself dead. Feed on refused writes; reset when a write
 * lands or when playback pauses.
 */
class OutputStallWatch(private val limitMs: Long) {
    private var lastPositionUs = Long.MIN_VALUE
    private var sinceMs = -1L

    fun stalled(positionUs: Long, nowMs: Long): Boolean {
        if (sinceMs < 0L || positionUs != lastPositionUs) {
            lastPositionUs = positionUs
            sinceMs = nowMs
            return false
        }
        return nowMs - sinceMs >= limitMs
    }

    fun reset() {
        sinceMs = -1L
    }
}
