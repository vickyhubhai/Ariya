/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.flaccore.streaming

import moe.rukamori.archivetune.flaccore.FlacLogger
import moe.rukamori.archivetune.flaccore.model.TrackQuery
import moe.rukamori.archivetune.flaccore.monochrome.MonochromeConfig
import moe.rukamori.archivetune.flaccore.monochrome.MonochromeResolveResult
import moe.rukamori.archivetune.flaccore.monochrome.MonochromeSource

class MonochromeStreamResolver(
    private val source: MonochromeSource,
    private val config: MonochromeConfig,
) {
    private val logger = FlacLogger(TAG)

    suspend fun resolve(query: TrackQuery, requestedQuality: Int): FlacStreamUrl? {
        if (!config.monochromeEnabled()) {
            logger.d("monochrome disabled in config")
            return null
        }
        // Monochrome's API has no quality-selection parameter: /track/$id and /search/tracks
        // accept no format or quality argument. The requestedQuality is logged for diagnostics
        // but never sent to the provider. Whatever quality the track actually has is what is
        // returned, with real metadata parsed from the FLAC header.
        logger.d("resolve title='${query.title}' requestedQuality=$requestedQuality provider=$ORIGIN (no provider-level quality selection supported)")
        val result = source.resolve(query)
        return when (result) {
            is MonochromeResolveResult.Found -> {
                val now = System.currentTimeMillis()
                val expiresAtMs = now + DEFAULT_TTL_MS
                logger.d("resolved origin=$ORIGIN expiresInSec=${DEFAULT_TTL_MS / 1000} requestedQuality=$requestedQuality actualBitsPerSample=${result.flacInfo.bitsPerSample} actualSampleRateHz=${result.flacInfo.sampleRateHz}")
                FlacStreamUrl(
                    url = result.url,
                    expiresAtMs = expiresAtMs,
                    codec = "FLAC",
                    bitsPerSample = result.flacInfo.bitsPerSample,
                    sampleRateHz = result.flacInfo.sampleRateHz,
                    bitrateKbps = null,
                    coverArtUrl = null,
                    origin = ORIGIN,
                    requestHeaders = result.requestHeaders,
                )
            }
            is MonochromeResolveResult.NotFound -> {
                logger.d("not found: ${result.reason}")
                null
            }
            is MonochromeResolveResult.Unavailable -> {
                logger.w("unavailable: ${result.reason}")
                null
            }
        }
    }

    companion object {
        const val ORIGIN = "monochrome"
        private const val TAG = "MonochromeResolver"
        private const val DEFAULT_TTL_MS = 30L * 60 * 1000
    }
}
