/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.diagnostics

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Watches for main-thread stalls long enough to trigger ANRs and captures the main-thread stack.
 */
class AnrWatchdog(
    private val thresholdMillis: Long = DEFAULT_THRESHOLD_MILLIS,
    private val pollMillis: Long = DEFAULT_POLL_MILLIS,
    private val onStall: (stalledMillis: Long, mainThreadStack: Array<StackTraceElement>) -> Unit,
) {
    companion object {
        const val DEFAULT_THRESHOLD_MILLIS = 5_000L
        private const val DEFAULT_POLL_MILLIS = 1_000L
        private const val CHECK_GRANULARITY_MILLIS = 50L
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var responded = true
    @Volatile private var running = false
    private var worker: Thread? = null

    fun start() {
        if (running) return
        running = true
        worker = Thread({ watch() }, "ariya-anr-watchdog").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        running = false
        worker?.interrupt()
        worker = null
    }

    private fun watch() {
        while (running) {
            responded = false
            val postedAt = SystemClock.uptimeMillis()
            mainHandler.post { responded = true }

            val deadline = postedAt + thresholdMillis
            while (running && !responded && SystemClock.uptimeMillis() < deadline) {
                try {
                    Thread.sleep(CHECK_GRANULARITY_MILLIS)
                } catch (_: InterruptedException) {
                    return
                }
            }

            if (running && !responded) {
                runCatching {
                    onStall(
                        SystemClock.uptimeMillis() - postedAt,
                        Looper.getMainLooper().thread.stackTrace,
                    )
                }
                while (running && !responded) {
                    try {
                        Thread.sleep(CHECK_GRANULARITY_MILLIS)
                    } catch (_: InterruptedException) {
                        return
                    }
                }
            }

            try {
                Thread.sleep(pollMillis)
            } catch (_: InterruptedException) {
                return
            }
        }
    }
}
