/*
 * Ariya (2026) | by Vicky
 * YumaPlayer (2026) | Parallel FlacStreamRegistry adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.flaccore.streaming

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import moe.rukamori.archivetune.flaccore.FlacLogger
import moe.rukamori.archivetune.flaccore.model.TrackQuery

/**
 * Resolves the track across all configured lossless providers in parallel with a shared timeout,
 * selecting the highest-priority non-null result according to [providerOrder].
 */
class FlacStreamRegistry(
    private val qbdlx: suspend (TrackQuery, Int) -> FlacStreamUrl?,
    private val monochrome: (suspend (TrackQuery, Int) -> FlacStreamUrl?)? = null,
    private val providerOrder: suspend () -> List<String> = { listOf("monochrome", "qbdlx") },
    private val dynamicResolvers: suspend () -> Map<String, suspend (TrackQuery, Int) -> FlacStreamUrl?> = { emptyMap() },
    private val onDiagnostics: ((String) -> Unit)? = null,
) {
    private val logger = FlacLogger(TAG)
    var timeoutMs = 12_000L

    private fun logInfo(message: String) {
        logger.i(message)
        onDiagnostics?.invoke(message)
    }

    private fun logWarn(message: String) {
        logger.w(message)
        onDiagnostics?.invoke(message)
    }

    suspend fun resolve(
        query: TrackQuery,
        requestedQuality: Int,
        timeoutMs: Long = this.timeoutMs,
    ): FlacStreamUrl? {
        val resolvers = orderedResolvers()
        if (resolvers.isEmpty()) return null

        logInfo("parallel resolve for '${query.title}': [${resolvers.joinToString(",") { it.first }}] timeout=${timeoutMs}ms")

        val results = arrayOfNulls<FlacStreamUrl?>(resolvers.size)
        val resolveStartNs = System.nanoTime()

        val winner = withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                val jobs = resolvers.mapIndexed { index, (name, fn) ->
                    async {
                        runProviderResolve(index, name, fn, query, requestedQuality, results)
                    }
                }

                for ((index, job) in jobs.withIndex()) {
                    val res = job.await()
                    if (res != null) {
                        jobs.forEachIndexed { j, other -> if (j != index) other.cancel() }
                        return@coroutineScope res
                    }
                }
                null
            }
        }

        if (winner != null) return winner

        val totalMs = (System.nanoTime() - resolveStartNs) / 1_000_000L
        for (i in resolvers.indices) {
            results[i]?.let { fallbackWinner ->
                logInfo("${resolvers[i].first} won '${query.title}' after shared timeout (${totalMs}ms)")
                return fallbackWinner
            }
        }

        logWarn("all providers failed or timed out for '${query.title}' after ${totalMs}ms")
        return null
    }

    /**
     * Resolves all usable providers in parallel (without cancelling siblings on the first hit)
     * so download workers can immediately fall back across candidates if a CDN URL expires or
     * fails validation.
     */
    suspend fun resolveAll(
        query: TrackQuery,
        requestedQuality: Int,
        timeoutMs: Long = DEFAULT_DOWNLOAD_TIMEOUT_MS,
    ): List<FlacStreamUrl> {
        val resolvers = orderedResolvers()
        if (resolvers.isEmpty()) return emptyList()

        logInfo("parallel resolveAll for '${query.title}': [${resolvers.joinToString(",") { it.first }}] timeout=${timeoutMs}ms")
        val results = arrayOfNulls<FlacStreamUrl?>(resolvers.size)
        withTimeoutOrNull(timeoutMs) {
            coroutineScope {
                val jobs = resolvers.mapIndexed { index, (name, fn) ->
                    async {
                        runProviderResolve(index, name, fn, query, requestedQuality, results)
                    }
                }
                jobs.forEach { it.await() }
            }
        }
        return results.filterNotNull().distinctBy { it.url }
    }

    private suspend fun orderedResolvers(): List<Pair<String, suspend (TrackQuery, Int) -> FlacStreamUrl?>> {
        val dynamic = dynamicResolvers()
        val available = buildMap<String, suspend (TrackQuery, Int) -> FlacStreamUrl?> {
            put("qbdlx", qbdlx)
            monochrome?.let { put("monochrome", it) }
            putAll(dynamic)
        }

        val order = providerOrder()
        val orderedKeys = (order.filter { it in available } + available.keys).distinct()
        return orderedKeys.mapNotNull { name -> available[name]?.let { fn -> name to fn } }
    }

    private suspend fun runProviderResolve(
        index: Int,
        name: String,
        fn: suspend (TrackQuery, Int) -> FlacStreamUrl?,
        query: TrackQuery,
        requestedQuality: Int,
        results: Array<FlacStreamUrl?>,
    ): FlacStreamUrl? {
        val startNs = System.nanoTime()
        return try {
            val res = fn(query, requestedQuality)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            if (res != null) {
                results[index] = res
                logInfo("$name resolved '${query.title}' in ${elapsedMs}ms")
            } else {
                logInfo("$name returned null for '${query.title}' in ${elapsedMs}ms")
            }
            res
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            logWarn("$name failed for '${query.title}' in ${elapsedMs}ms: ${e::class.simpleName}: ${e.message}")
            null
        }
    }

    private companion object {
        private const val TAG = "FlacPipeline"
        private const val DEFAULT_DOWNLOAD_TIMEOUT_MS = 25_000L
    }
}
