/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.diagnostics

import android.content.Context
import android.os.Process
import java.io.File
import java.util.concurrent.Executors

/**
 * Tracks whether the previous app session shut down cleanly or was killed mid-flight.
 */
object SessionMarker {

    private const val FILE_NAME = "session.state"
    private const val RUNNING = "running"
    private const val CLEAN = "clean"

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    @Volatile private var playing = false
    @Volatile private var trackLoaded = false
    @Volatile private var uiVisible = false
    @Volatile private var lastState = RUNNING

    private val stateLock = Any()
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "ariya-session-marker").apply { isDaemon = true }
    }

    private fun formatPayload(state: String): String {
        val activity = if (state == RUNNING) {
            " playing=$playing trackLoaded=$trackLoaded uiVisible=$uiVisible"
        } else {
            ""
        }
        return "$state pid=${Process.myPid()} at=${System.currentTimeMillis()}$activity"
    }

    fun consumePreviousUncleanExit(context: Context): String? {
        val f = file(context)
        val content = runCatching { if (f.isFile) f.readText() else null }.getOrNull() ?: return null
        return if (content.startsWith(RUNNING)) content else null
    }

    fun markRunning(context: Context) {
        val payload = synchronized(stateLock) {
            lastState = RUNNING
            formatPayload(RUNNING)
        }
        runCatching { file(context).writeText(payload) }
    }

    fun noteActivity(
        context: Context,
        playing: Boolean = this.playing,
        trackLoaded: Boolean = this.trackLoaded,
        uiVisible: Boolean = this.uiVisible,
    ) {
        synchronized(stateLock) {
            if (playing == this.playing && trackLoaded == this.trackLoaded && uiVisible == this.uiVisible) return
            this.playing = playing
            this.trackLoaded = trackLoaded
            this.uiVisible = uiVisible
            if (lastState != RUNNING) return
            val appContext = context.applicationContext ?: context
            val payload = formatPayload(RUNNING)
            runCatching { ioExecutor.execute { runCatching { file(appContext).writeText(payload) } } }
        }
    }

    fun markClean(context: Context) {
        synchronized(stateLock) {
            lastState = CLEAN
            val appContext = context.applicationContext ?: context
            val payload = formatPayload(CLEAN)
            runCatching { ioExecutor.execute { runCatching { file(appContext).writeText(payload) } } }
        }
    }
}
