package moe.rukamori.archivetune.playback.resolvers

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import moe.rukamori.archivetune.addons.AddonManager
import moe.rukamori.archivetune.constants.FlacQuality
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.flaccore.streaming.FlacStreamRegistry
import moe.rukamori.archivetune.flaccore.streaming.FlacStreamUrl
import moe.rukamori.archivetune.flaccore.model.TrackQuery
import moe.rukamori.archivetune.lossless.FlacCoreLosslessStreamResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class FlacCoreLosslessStreamResolverTest {

    @Test
    fun `adapter maps Song to TrackQuery correctly`() = runBlocking {
        val registry = mockk<FlacStreamRegistry>()
        val resolver = FlacCoreLosslessStreamResolver(registry, mockk<AddonManager>(relaxed = true))

        val song = Song(
            song = SongEntity(
                id = "1",
                title = "Test Title",
                duration = 120, // 120 seconds
                explicit = true
            ),
            artists = listOf(ArtistEntity(id = "a1", name = "Test Artist"))
        )
        val quality = FlacQuality.HI_RES

        val expectedQuery = TrackQuery(
            artist = "Test Artist",
            title = "Test Title",
            album = null,
            isrc = null,
            durationMs = 120_000L,
            explicit = true
        )

        val flacUrl = FlacStreamUrl(
            url = "http://test.url",
            expiresAtMs = 1000L,
            codec = "flac",
            bitsPerSample = 24,
            sampleRateHz = 96000,
            bitrateKbps = 1000,
            coverArtUrl = "http://cover.url",
            origin = "qbdlx"
        )

        coEvery { registry.resolve(expectedQuery, quality.streamQuality) } returns flacUrl

        val result = resolver.resolve(song, quality)

        assertEquals("http://test.url", result?.url)
        assertEquals(1000L, result?.expiresAtMs)
        assertEquals("flac", result?.codec)
        assertEquals(24, result?.bitsPerSample)
        assertEquals(96000, result?.sampleRateHz)
        assertEquals(1000, result?.bitrateKbps)
        assertEquals("http://cover.url", result?.coverArtUrl)
        assertEquals("qbdlx", result?.origin)
    }

    @Test
    fun `candidates for download drop segmented and no-download addon streams`() = runBlocking {
        val registry = mockk<FlacStreamRegistry>()
        val addonManager = mockk<AddonManager>(relaxed = true)
        val resolver = FlacCoreLosslessStreamResolver(registry, addonManager)

        val song = Song(
            song = SongEntity(id = "1", title = "Test Title", duration = 120),
            artists = listOf(ArtistEntity(id = "a1", name = "Test Artist")),
        )
        val quality = FlacQuality.HI_RES

        fun url(origin: String, transport: String? = null) = FlacStreamUrl(
            url = "https://cdn.example.com/$origin",
            expiresAtMs = 0L,
            codec = "flac",
            origin = origin,
            transport = transport,
        )

        coEvery { registry.resolveAll(any(), quality.streamQuality, any()) } returns listOf(
            url("qbdlx"),
            url("hls.addon", transport = "hls"),
            url("nodl.addon"),
        )
        coEvery { addonManager.allowsDownloads("qbdlx") } returns true
        coEvery { addonManager.allowsDownloads("nodl.addon") } returns false

        val candidates = resolver.resolveCandidates(song, quality)

        assertEquals(listOf("https://cdn.example.com/qbdlx"), candidates.map { it.url })
    }
}
