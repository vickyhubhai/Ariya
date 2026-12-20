/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.flaccore.streaming

import kotlinx.coroutines.test.runTest
import moe.rukamori.archivetune.flaccore.FlacKvStore
import moe.rukamori.archivetune.flaccore.monochrome.MonoHttpClient
import moe.rukamori.archivetune.flaccore.monochrome.MonoHttpResponse
import moe.rukamori.archivetune.flaccore.monochrome.MonochromeConfig
import moe.rukamori.archivetune.flaccore.monochrome.MonochromeResolveResult
import moe.rukamori.archivetune.flaccore.monochrome.MonochromeServers
import moe.rukamori.archivetune.flaccore.monochrome.MonochromeSource
import moe.rukamori.archivetune.flaccore.model.TrackQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quality ints as defined by [moe.rukamori.archivetune.constants.FlacQuality]: CD=6, HI_RES=7, MAX=27. */
private const val QUALITY_CD = 6
private const val QUALITY_HI_RES = 7
private const val QUALITY_MAX = 27

class MonochromeStreamResolverTest {

    private class InMemoryKvStore : FlacKvStore {
        private val map = mutableMapOf<String, String>()
        override suspend fun get(key: String): String? = map[key]
        override suspend fun put(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    private class EnabledConfig : MonochromeConfig {
        override suspend fun monochromeEnabled(): Boolean = true
        override suspend fun customServers(): List<String> = emptyList()
        override suspend fun providerOrder(): List<String> = listOf("monochrome", "qbdlx")
    }

    private class DisabledConfig : MonochromeConfig {
        override suspend fun monochromeEnabled(): Boolean = false
        override suspend fun customServers(): List<String> = emptyList()
        override suspend fun providerOrder(): List<String> = listOf("monochrome", "qbdlx")
    }

    private val query = TrackQuery(artist = "The Weeknd", title = "Starboy")

    private fun trackJson(trackId: String): String = """
        {
            "tracks": [
                {
                    "trackId": "$trackId",
                    "title": "Starboy",
                    "artistNames": ["The Weeknd", "Daft Punk"],
                    "albumTitle": "Starboy",
                    "duration": 230000,
                    "isrc": "USUG11601000",
                    "playable": true
                }
            ]
        }
    """.trimIndent()

    private fun flacHeaderBytes(bitsPerSample: Int, sampleRate: Int): ByteArray {
        val data = ByteArray(42)
        val magic = "fLaC".toByteArray()
        System.arraycopy(magic, 0, data, 0, 4)
        data[4] = 0 // last-block flag (0) + block type (0 = STREAMINFO)
        data[7] = 34 // block length = 34
        data[18] = ((sampleRate shr 12) and 0xff).toByte()
        data[19] = ((sampleRate shr 4) and 0xff).toByte()
        val bpsIdx = bitsPerSample - 1
        val channelsIdx = 1 // 2 channels - 1
        data[20] = (((sampleRate and 0x0f) shl 4) or (channelsIdx shl 1) or ((bpsIdx shr 4) and 0x01)).toByte()
        data[21] = (((bpsIdx and 0x0f) shl 4)).toByte()
        return data
    }

    private fun makeResolver(
        bitsPerSample: Int = 16,
        sampleRate: Int = 44_100,
        monochromeEnabled: Boolean = true,
    ): MonochromeStreamResolver {
        val kv = InMemoryKvStore()
        val servers = MonochromeServers(kv)
        val client: MonoHttpClient = { url, _ ->
            if (url.contains("/search")) {
                MonoHttpResponse(200, trackJson("track_123"))
            } else if (url.contains("/track/")) {
                MonoHttpResponse(200, "", bytes = flacHeaderBytes(bitsPerSample, sampleRate))
            } else {
                MonoHttpResponse(404, "")
            }
        }
        val source = MonochromeSource(servers, client)
        val config = if (monochromeEnabled) EnabledConfig() else DisabledConfig()
        return MonochromeStreamResolver(source, config)
    }

    @Test
    fun `cd quality resolves with actual 16-bit 44_1kHz metadata`() = runTest {
        val resolver = makeResolver(bitsPerSample = 16, sampleRate = 44_100)

        val result = resolver.resolve(query, QUALITY_CD)!!

        assertEquals("FLAC", result.codec)
        assertEquals(16, result.bitsPerSample)
        assertEquals(44_100, result.sampleRateHz)
        assertEquals("monochrome", result.origin)
    }

    @Test
    fun `hi-res quality resolves with actual 24-bit 96kHz metadata`() = runTest {
        val resolver = makeResolver(bitsPerSample = 24, sampleRate = 96_000)

        val result = resolver.resolve(query, QUALITY_HI_RES)!!

        assertEquals("FLAC", result.codec)
        assertEquals(24, result.bitsPerSample)
        assertEquals(96_000, result.sampleRateHz)
        assertEquals("monochrome", result.origin)
    }

    @Test
    fun `max quality resolves with actual metadata from stream header`() = runTest {
        val resolver = makeResolver(bitsPerSample = 24, sampleRate = 96_000)

        val result = resolver.resolve(query, QUALITY_MAX)!!

        assertEquals("FLAC", result.codec)
        assertEquals(24, result.bitsPerSample)
        assertEquals(96_000, result.sampleRateHz)
        assertEquals("monochrome", result.origin)
    }

    @Test
    fun `all requested qualities return the same stream monochrome actually has`() = runTest {
        val resolver = makeResolver(bitsPerSample = 16, sampleRate = 44_100)

        val cd = resolver.resolve(query, QUALITY_CD)!!
        val hiRes = resolver.resolve(query, QUALITY_HI_RES)!!
        val max = resolver.resolve(query, QUALITY_MAX)!!

        // Monochrome has no quality selection: all qualities resolve to the same actual stream
        assertEquals(cd.bitsPerSample, hiRes.bitsPerSample)
        assertEquals(cd.bitsPerSample, max.bitsPerSample)
        assertEquals(cd.sampleRateHz, hiRes.sampleRateHz)
        assertEquals(cd.sampleRateHz, max.sampleRateHz)
        assertEquals(cd.url, hiRes.url)
        assertEquals(cd.url, max.url)
    }

    @Test
    fun `monochrome disabled returns null regardless of quality`() = runTest {
        val resolver = makeResolver(monochromeEnabled = false)

        assertNull(resolver.resolve(query, QUALITY_CD))
        assertNull(resolver.resolve(query, QUALITY_HI_RES))
        assertNull(resolver.resolve(query, QUALITY_MAX))
    }

    @Test
    fun `not found returns null`() = runTest {
        val kv = InMemoryKvStore()
        val servers = MonochromeServers(kv)
        val client: MonoHttpClient = { _, _ ->
            MonoHttpResponse(200, """{"tracks":[]}""")
        }
        val source = MonochromeSource(servers, client)
        val resolver = MonochromeStreamResolver(source, EnabledConfig())

        val result = resolver.resolve(query, QUALITY_MAX)

        assertNull(result)
    }

    @Test
    fun `rate limited 429 returns null`() = runTest {
        val kv = InMemoryKvStore()
        val servers = MonochromeServers(kv)
        val client: MonoHttpClient = { _, _ ->
            MonoHttpResponse(429, "")
        }
        val source = MonochromeSource(servers, client)
        val resolver = MonochromeStreamResolver(source, EnabledConfig())

        val result = resolver.resolve(query, QUALITY_CD)

        assertNull(result)
    }

    @Test
    fun `monochrome does not fabricate quality it does not have`() = runTest {
        // Monochrome returns a 16-bit/44.1kHz stream even when Max (24-bit/192kHz) is requested.
        // The resolver reports the actual metadata, not the requested quality.
        val resolver = makeResolver(bitsPerSample = 16, sampleRate = 44_100)

        val result = resolver.resolve(query, QUALITY_MAX)!!

        assertEquals(16, result.bitsPerSample) // actual, not 24
        assertEquals(44_100, result.sampleRateHz) // actual, not 192000
        assertEquals("FLAC", result.codec)
    }

    @Test
    fun `search failure returns null`() = runTest {
        val kv = InMemoryKvStore()
        val servers = MonochromeServers(kv)
        val client: MonoHttpClient = { _, _ ->
            MonoHttpResponse(500, "")
        }
        val source = MonochromeSource(servers, client)
        val resolver = MonochromeStreamResolver(source, EnabledConfig())

        val result = resolver.resolve(query, QUALITY_CD)

        assertNull(result)
    }
}
