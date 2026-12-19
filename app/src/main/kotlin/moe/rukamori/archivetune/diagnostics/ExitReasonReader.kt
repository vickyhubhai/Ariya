/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import moe.rukamori.archivetune.utils.GlobalLog

/**
 * Inspects Android 11+ `ApplicationExitInfo` records on launch and logs abnormal exits
 * (native crashes decoded via [TombstoneSummary], ANRs, low-memory kills) into [GlobalLog].
 */
object ExitReasonReader {
    private const val PREFS_NAME = "diagnostics"
    private const val KEY_LAST_EXIT_MILLIS = "last_exit_timestamp"
    private const val MAX_HISTORY = 10

    fun recordHistoricalExits(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val handledUpTo = prefs.getLong(KEY_LAST_EXIT_MILLIS, 0L)

        val history = runCatching {
            manager.getHistoricalProcessExitReasons(context.packageName, 0, MAX_HISTORY)
        }.getOrNull() ?: return

        val newest = history.maxOfOrNull { it.timestamp } ?: 0L
        history.asSequence()
            .filter { it.timestamp > handledUpTo }
            .filter { isAbnormalExit(it.reason) }
            .sortedBy { it.timestamp }
            .forEach { exit ->
                GlobalLog.append(Log.WARN, "ExitReason", describe(exit))
            }

        if (newest > handledUpTo) {
            prefs.edit().putLong(KEY_LAST_EXIT_MILLIS, newest).apply()
        }
    }

    private fun isAbnormalExit(reason: Int): Boolean = when (reason) {
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_LOW_MEMORY,
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
        ApplicationExitInfo.REASON_ANR,
        ApplicationExitInfo.REASON_CRASH,
        -> true
        else -> false
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE_CRASH"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        ApplicationExitInfo.REASON_CRASH -> "JAVA_CRASH"
        else -> "OTHER($reason)"
    }

    private fun describe(exit: ApplicationExitInfo): String = buildString {
        appendLine("ExitReason=${reasonName(exit.reason)} pid=${exit.pid} status=${exit.status} pss=${exit.pss / (1024 * 1024)}MB")
        exit.description?.takeIf { it.isNotBlank() }?.let { appendLine("Description: $it") }
        val trace = readSystemTrace(exit)
        if (!trace.isNullOrBlank()) append(trace)
    }.trimEnd()

    private fun readSystemTrace(exit: ApplicationExitInfo): String? = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@runCatching null
        if (exit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) {
            val bytes = exit.traceInputStream?.use { it.readBytes() } ?: return@runCatching null
            TombstoneSummary.format(bytes) ?: "(binary tombstone ${bytes.size} bytes)"
        } else {
            exit.traceInputStream?.bufferedReader()?.use { it.readText().take(8_000) }
        }
    }.getOrNull()
}
