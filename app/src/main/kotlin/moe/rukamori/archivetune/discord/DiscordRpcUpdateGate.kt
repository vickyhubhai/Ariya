/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.discord

/**
 * Dedupes presence updates by semantic activity, allows immediate updates on track/pause/seek
 * changes and throttles repeated identical pushes to the configured Discord-safe interval.
 */
class DiscordRpcUpdateGate {
    private var lastSignature: String? = null
    private var lastPositionMs: Long = 0L
    private var lastPaused: Boolean = false
    private var lastSentAtMs: Long = Long.MIN_VALUE

    fun shouldSend(
        signature: String,
        positionMs: Long,
        isPaused: Boolean,
        force: Boolean,
        nowElapsedMs: Long,
        minIntervalMs: Long,
    ): Boolean {
        if (force) return true
        val previousSignature = lastSignature ?: return true
        val seeked =
            !isPaused &&
                lastSignature == signature &&
                kotlin.math.abs(positionMs.coerceAtLeast(0L) - lastPositionMs) >
                DiscordRpcEngine.SEEK_TOLERANCE_MS
        if (signature != previousSignature || isPaused != lastPaused || seeked) return true
        return nowElapsedMs - lastSentAtMs >= minIntervalMs.coerceAtLeast(0L)
    }

    fun markSent(
        signature: String,
        positionMs: Long,
        isPaused: Boolean,
        nowElapsedMs: Long,
    ) {
        lastSignature = signature
        lastPositionMs = positionMs.coerceAtLeast(0L)
        lastPaused = isPaused
        lastSentAtMs = nowElapsedMs
    }

    fun reset() {
        lastSignature = null
        lastPositionMs = 0L
        lastPaused = false
        lastSentAtMs = Long.MIN_VALUE
    }
}
