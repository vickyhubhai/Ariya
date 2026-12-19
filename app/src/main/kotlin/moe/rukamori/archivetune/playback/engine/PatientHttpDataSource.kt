/*
 * Ariya (2026) | by Vicky
 * OpenTune (GPL-3.0) HTTP 429 patient retry adaptation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.engine

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import java.io.InterruptedIOException

@UnstableApi
internal class PatientHttpDataSource(
    private val upstream: DataSource,
    private val sleepFn: (Long) -> Unit = Thread::sleep,
) : DataSource by upstream {

    class Factory(
        private val upstreamFactory: DataSource.Factory,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = PatientHttpDataSource(upstreamFactory.createDataSource())
    }

    override fun open(dataSpec: DataSpec): Long {
        var waits = 0
        while (true) {
            try {
                return upstream.open(dataSpec)
            } catch (e: HttpDataSource.HttpDataSourceException) {
                if (e is HttpDataSource.CleartextNotPermittedException || e.cause is InterruptedIOException) {
                    throw e
                }
                val retryDelayMs = computeRetryAfterWaitMs(e, waits) ?: throw e
                runCatching { upstream.close() }
                try {
                    sleepFn(retryDelayMs)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw e
                }
                waits++
            }
        }
    }

    internal companion object {
        const val MAX_BUSY_RETRIES = 2
        const val DEFAULT_BUSY_WAIT_MS = 1_500L
        const val MAX_BUSY_WAIT_MS = 8_000L

        fun computeRetryAfterWaitMs(
            error: HttpDataSource.HttpDataSourceException,
            attemptIndex: Int,
        ): Long? {
            if (attemptIndex >= MAX_BUSY_RETRIES) return null
            val invalidResponse = error as? HttpDataSource.InvalidResponseCodeException ?: return null
            if (invalidResponse.responseCode != 429) return null

            val headerWaitMs =
                invalidResponse.headerFields.entries
                    .firstOrNull { it.key.equals("Retry-After", ignoreCase = true) }
                    ?.value
                    ?.firstOrNull()
                    ?.trim()
                    ?.toLongOrNull()
                    ?.takeIf { it >= 0L }
                    ?.times(1_000L)

            val candidateWait = headerWaitMs ?: (DEFAULT_BUSY_WAIT_MS shl attemptIndex)
            return candidateWait.takeIf { it <= MAX_BUSY_WAIT_MS }
        }
    }
}
