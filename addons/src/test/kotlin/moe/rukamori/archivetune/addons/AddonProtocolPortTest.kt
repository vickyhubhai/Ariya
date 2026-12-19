package moe.rukamori.archivetune.addons

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import moe.rukamori.archivetune.flaccore.model.TrackQuery
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the OpenTune BitChord-protocol behaviors ported into Ariya:
 * manifest permission flags (allowDownloads / checkValidLossless), stream
 * transport + codec validation, track artwork, and the manager output gate.
 */
class AddonProtocolPortTest {

    private val detector = AddonUrlDetector()

    private fun manifestWithFlags(extra: String) = """
        {
            "id": "flagged.addon",
            "name": "Flagged",
            "version": "1.0",
            "resources": ["search", "stream"]
            $extra
        }
    """.trimIndent()

    @Test
    fun detect_parsesManifestPermissionFlags() {
        val manifest = manifestWithFlags(
            """,
            "allowDownloads": false,
            "checkValidLossless": true
            """,
        )
        val result = detector.detect(manifest, "https://example.com/addon/manifest.json")
        assertTrue(result.isSuccess)
        val http = result.getOrThrow() as DetectedAddonSource.HttpAddon
        assertFalse(http.descriptor.allowDownloads)
        assertTrue(http.descriptor.outputRequired)
    }

    @Test
    fun detect_permissionFlagsDefaultWhenAbsent() {
        val result = detector.detect(manifestWithFlags(""), "https://example.com/addon/manifest.json")
        val http = result.getOrThrow() as DetectedAddonSource.HttpAddon
        assertTrue(http.descriptor.allowDownloads)
        assertFalse(http.descriptor.outputRequired)
    }

    @Test
    fun detect_parsesStringAndNumericFlagValues() {
        val manifest = manifestWithFlags(
            """,
            "allowDownloads": "false",
            "checkValidLossless": 1
            """,
        )
        val http = detector.detect(manifest, "https://example.com/addon/manifest.json")
            .getOrThrow() as DetectedAddonSource.HttpAddon
        assertFalse(http.descriptor.allowDownloads)
        assertTrue(http.descriptor.outputRequired)
    }

    @Test
    fun parseTracks_readsArtworkKeys() {
        val body = """
            {"tracks": [{
                "id": "t1", "title": "Song", "artist": "Artist",
                "duration": 200.5,
                "artworkURL": "https://img.example.com/cover.jpg"
            }]}
        """.trimIndent()
        val tracks = AddonResponseParser.parseTracks(body)
        assertEquals(1, tracks.size)
        assertEquals("https://img.example.com/cover.jpg", tracks[0].artworkUrl)
    }

    @Test
    fun parseStream_detectsHlsTransportFromManifestKind() {
        val body = """
            {
                "url": "https://cdn.example.com/master.m3u8",
                "manifest": "hls",
                "codec": "aac"
            }
        """.trimIndent()
        val stream = AddonResponseParser.parseStream(body, "addon.test")
        assertNotNull(stream)
        assertEquals("hls", stream?.transport)
    }

    @Test
    fun parseStream_detectsDashTransportFromExtension() {
        val body = """
            {
                "url": "https://cdn.example.com/manifest.mpd",
                "codec": "flac"
            }
        """.trimIndent()
        val stream = AddonResponseParser.parseStream(body, "addon.test")
        assertNotNull(stream)
        assertEquals("dash", stream?.transport)
        assertTrue(stream!!.isLossless)
    }

    @Test
    fun parseStream_rejectsExplicitUnsupportedCodec() {
        val body = """
            {
                "url": "https://cdn.example.com/file.wma",
                "codec": "wma"
            }
        """.trimIndent()
        assertNull(AddonResponseParser.parseStream(body, "addon.test"))
    }

    @Test
    fun parseStream_clampsOutOfRangeMetadata() {
        val body = """
            {
                "url": "https://cdn.example.com/file.flac",
                "codec": "flac",
                "bitDepth": 99,
                "sampleRate": 900000
            }
        """.trimIndent()
        val stream = AddonResponseParser.parseStream(body, "addon.test")
        assertNotNull(stream)
        assertNull(stream?.bitsPerSample)
        assertNull(stream?.sampleRateHz)
    }

    @Test
    fun validatedMediaUrl_rules() {
        assertNotNull(BitChordHttpAddonClient.validatedMediaUrl("https://cdn.example.com/a.flac"))
        assertNotNull(BitChordHttpAddonClient.validatedMediaUrl("http://127.0.0.1:8787/a.flac"))
        assertNotNull(BitChordHttpAddonClient.validatedMediaUrl("http://localhost:8787/a.flac"))
        assertNull(BitChordHttpAddonClient.validatedMediaUrl("http://192.168.1.20/a.flac"))
        assertNull(BitChordHttpAddonClient.validatedMediaUrl("https://user:pass@cdn.example.com/a.flac"))
        assertNull(BitChordHttpAddonClient.validatedMediaUrl("https://cdn.example.com/a.flac#frag"))
        assertNull(BitChordHttpAddonClient.validatedMediaUrl("not a url"))
    }

    @Test
    fun redirectAllowed_blocksPublicToLoopback() {
        val pub = "https://addons.example.com/x".toHttpUrl()
        val loop = "http://127.0.0.1:8787/x".toHttpUrl()
        assertFalse(BitChordHttpAddonClient.redirectAllowed(pub, loop))
        assertTrue(BitChordHttpAddonClient.redirectAllowed(loop, loop))
        assertTrue(BitChordHttpAddonClient.redirectAllowed(pub, pub))
    }

    private class InMemoryConfigStore : AddonConfigStore {
        private var repos = mutableListOf<AddonRepository>()
        override suspend fun getRepositories(): List<AddonRepository> = repos
        override suspend fun saveRepositories(repositories: List<AddonRepository>) {
            repos = repositories.toMutableList()
        }
    }

    private suspend fun managerWithHttpAddon(descriptor: AddonDescriptor): Pair<AddonManager, InMemoryConfigStore> {
        val configStore = InMemoryConfigStore()
        configStore.saveRepositories(
            listOf(
                AddonRepository(
                    id = descriptor.repositoryUrl,
                    name = "repo",
                    url = descriptor.repositoryUrl,
                    format = AddonFormat.BITCHORD_HTTP,
                    enabled = true,
                ),
            ),
        )
        val detector = mockk<AddonUrlDetector>()
        coEvery { detector.identify(any()) } returns
            Result.success(DetectedAddonSource.HttpAddon(descriptor.repositoryUrl, descriptor))
        val httpClient = mockk<BitChordHttpAddonClient>(relaxed = true)
        coEvery { httpClient.manifest(any()) } returns null
        val manager = AddonManager(
            configStore = configStore,
            urlDetector = detector,
            httpAddonClient = httpClient,
        )
        return manager to configStore
    }

    @Test
    fun manager_outputRequiredGateSkipsResolve() = runTest {
        val descriptor = AddonDescriptor(
            id = "wired.addon",
            name = "Wired Only",
            downloadUrl = "https://addons.example.com/wired",
            repositoryUrl = "https://addons.example.com/wired",
            format = AddonFormat.BITCHORD_HTTP,
            outputRequired = true,
        )
        val (manager, _) = managerWithHttpAddon(descriptor)
        manager.syncRepositories()
        manager.outputAllowed = { false }
        val resolved = manager.resolveTrack("wired.addon", TrackQuery(title = "Song", artist = "Artist"), 3)
        assertNull(resolved)
    }

    @Test
    fun manager_allowsDownloadsHonorsManifestFlag() = runTest {
        val descriptor = AddonDescriptor(
            id = "nodl.addon",
            name = "No Downloads",
            downloadUrl = "https://addons.example.com/nodl",
            repositoryUrl = "https://addons.example.com/nodl",
            format = AddonFormat.BITCHORD_HTTP,
            allowDownloads = false,
        )
        val (manager, _) = managerWithHttpAddon(descriptor)
        manager.syncRepositories()
        assertFalse(manager.allowsDownloads("nodl.addon"))
        assertTrue(manager.allowsDownloads("qbdlx"))
        assertTrue(manager.allowsDownloads("unknown.origin"))
    }
}
