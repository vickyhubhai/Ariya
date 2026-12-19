/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.lossless

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.flaccore.monochrome.MonoHttpClient
import moe.rukamori.archivetune.flaccore.monochrome.MonoHttpResponse
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class MonoHttpClientImpl(
    private val client: OkHttpClient,
) : MonoHttpClient {

    override suspend fun get(url: String, headers: Map<String, String>): MonoHttpResponse =
        withContext(Dispatchers.IO) {
            val reqBuilder = Request.Builder().url(url)
            var isRangeProbe = false
            for ((k, v) in headers) {
                if (k.equals("Range", ignoreCase = true)) {
                    isRangeProbe = true
                }
                reqBuilder.addHeader(k, v)
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                val code = response.code
                val responseHeaders = buildMap {
                    for (i in 0 until response.headers.size) {
                        put(response.headers.name(i), response.headers.value(i))
                    }
                }
                // Guard against servers ignoring Range headers and streaming full 50MB+ FLACs into RAM.
                val bytes =
                    if (isRangeProbe) {
                        readBoundedProbe(response.body)
                    } else {
                        response.body?.bytes()
                    }
                val body = if (isRangeProbe) "" else bytes?.decodeToString().orEmpty()
                MonoHttpResponse(
                    code = code,
                    body = body,
                    headers = responseHeaders,
                    bytes = bytes,
                )
            }
        }

    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
        contentType: String,
    ): MonoHttpResponse =
        withContext(Dispatchers.IO) {
            val mediaType = runCatching { contentType.toMediaType() }
                .getOrDefault("application/octet-stream".toMediaType())
            val reqBuilder = Request.Builder().url(url).post(body.toRequestBody(mediaType))
            for ((k, v) in headers) {
                reqBuilder.addHeader(k, v)
            }
            client.newCall(reqBuilder.build()).execute().use { response ->
                val bytes = response.body?.bytes() ?: ByteArray(0)
                MonoHttpResponse(
                    code = response.code,
                    body = bytes.decodeToString(),
                    headers = buildMap {
                        for (i in 0 until response.headers.size) {
                            put(response.headers.name(i), response.headers.value(i))
                        }
                    },
                    bytes = bytes,
                )
            }
        }

    private fun readBoundedProbe(body: okhttp3.ResponseBody?): ByteArray? {
        val source = body?.source() ?: return null
        val buffer = okio.Buffer()
        var total = 0L
        while (total < MAX_PROBE_BYTES) {
            val read = source.read(buffer, MAX_PROBE_BYTES - total)
            if (read <= 0L) break
            total += read
        }
        return buffer.readByteArray()
    }

    private companion object {
        const val MAX_PROBE_BYTES = 64L * 1024L
    }
}
