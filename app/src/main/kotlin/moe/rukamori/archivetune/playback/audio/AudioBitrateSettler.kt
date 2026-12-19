/*
 * Ariya (2026) | Ported modularly from OpenTune MeasuredBitrate
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

/**
 * Computes a stable, compressed-audio-only bitrate (kbps) from decoded input frames.
 * Tracks compressed frame payload bytes over presentation span so container headers
 * and embedded album art are excluded.
 */
class AudioBitrateSettler {
    private var bytes = 0L
    private var pending = 0
    private var firstUs = Long.MIN_VALUE
    private var lastUs = Long.MIN_VALUE
    private var toldUs = Long.MIN_VALUE
    private val recent = ArrayDeque<Int>()

    var settled: Int? = null
        private set

    fun reset() {
        settled = null
        restartCount()
    }

    fun seeked() {
        if (settled == null) {
            restartCount()
        }
    }

    private fun restartCount() {
        bytes = 0L
        pending = 0
        firstUs = Long.MIN_VALUE
        lastUs = Long.MIN_VALUE
        toldUs = Long.MIN_VALUE
        recent.clear()
    }

    fun frame(
        size: Int,
        timeUs: Long,
    ): Int? {
        if (settled != null || size <= 0) return null
        if (firstUs == Long.MIN_VALUE) {
            firstUs = timeUs
            toldUs = timeUs
        }
        if (timeUs < firstUs) return null
        if (timeUs > lastUs) {
            bytes += pending
            pending = size
            lastUs = timeUs
        } else {
            pending += size
        }
        if (lastUs - toldUs < 1_000_000L) return null
        toldUs = lastUs
        val span = lastUs - firstUs
        val now = kbpsOf(bytes, span) ?: return null
        recent.addLast(now)
        if (recent.size > 3) recent.removeFirst()
        val steady = span >= STEADY_AFTER_US && recent.size == 3 && (recent.max() - recent.min()) <= recent.max() * 0.02
        if (steady || span >= SETTLE_BY_US) {
            settled = recent.average().toInt()
        }
        return settled
    }

    fun ended(): Int? {
        if (settled != null) return null
        if (firstUs == Long.MIN_VALUE) return null
        settled = kbpsOf(bytes, lastUs - firstUs)
        return settled
    }

    companion object {
        const val MIN_SPAN_US = 2_000_000L
        const val STEADY_AFTER_US = 4_000_000L
        const val SETTLE_BY_US = 12_000_000L

        fun kbpsOf(
            bytes: Long,
            spanUs: Long,
        ): Int? =
            if (spanUs < MIN_SPAN_US || bytes <= 0L) {
                null
            } else {
                (bytes * 8_000L / spanUs).toInt()
            }
    }
}
