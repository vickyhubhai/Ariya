/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

import android.content.Context
import android.content.pm.ApplicationInfo
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Process-wide playback audio diagnostics.
 *
 * Bounded in-memory event ring recording stream opens, restarts, route rebuilds,
 * fallbacks, stalls, and haptic decisions without disk overhead.
 */
object PlaybackDiagnostics {
    private const val TAG = "AriyaAudio"
    private const val MAX_EVENTS = 400
    private const val MAX_MESSAGE_LENGTH = 220

    val streamOpens = AtomicLong()
    val streamRestarts = AtomicLong()
    val routeRebuilds = AtomicLong()
    val nativeFallbacks = AtomicLong()
    val underrunFallbacks = AtomicLong()
    val gaplessReuses = AtomicLong()

    private class Event(val atWallMs: Long, val source: String, val message: String)

    private val lock = Any()
    private val events = ArrayDeque<Event>(MAX_EVENTS)

    @Volatile
    private var debuggable: Boolean? = null

    fun install(context: Context) {
        debuggable = runCatching {
            (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        }.getOrDefault(false)
    }

    fun event(source: String, message: String) {
        val truncated = if (message.length <= MAX_MESSAGE_LENGTH) {
            message
        } else {
            message.substring(0, MAX_MESSAGE_LENGTH) + "..."
        }
        synchronized(lock) {
            if (events.size >= MAX_EVENTS) events.pollFirst()
            events.addLast(Event(System.currentTimeMillis(), source, truncated))
        }
        if (debuggable == true) {
            Timber.tag(TAG).d("[%s] %s", source, truncated)
        }
    }

    fun counter(counter: AtomicLong, source: String, message: String) {
        counter.incrementAndGet()
        event(source, message)
    }

    fun snapshot(): List<String> {
        val copy = synchronized(lock) { events.toList() }
        val time = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
        return copy.map { "${time.format(Date(it.atWallMs))} [${it.source}] ${it.message}" }
    }

    fun clear() = synchronized(lock) { events.clear() }
}
