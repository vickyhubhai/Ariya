package moe.rukamori.archivetune.download

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import moe.rukamori.archivetune.lossless.FlacStreamInfoProbe
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class FlacTransferEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var engine: FlacTransferEngine

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        engine = FlacTransferEngine(
            baseHttpClient = OkHttpClient(),
            chunkSizeBytes = 128L * 1024L,
            maxParallelChunks = 3,
            minMultiChunkBytes = 256L * 1024L,
        )
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    @Test
    fun singleTrackFlacDownloadViaRangeAndTaggingSucceeds() = runTest {
        val payload = buildSyntheticFlac(bitsPerSample = 24, sampleRateHz = 96_000, channels = 2, totalSize = 180 * 1024)
        val recordedHeaders = CopyOnWriteArrayList<Map<String, String>>()
        installRangeDispatcher(payload) { request ->
            recordedHeaders += mapOf(
                "User-Agent" to (request.getHeader("User-Agent") ?: ""),
                "Referer" to (request.getHeader("Referer") ?: ""),
            )
        }

        val dest = File(tempFolder.root, "single.flac")
        val progressEvents = CopyOnWriteArrayList<FlacTransferProgress>()
        val result = engine.downloadFlac(
            url = server.url("/track.flac").toString(),
            headers = mapOf("User-Agent" to "AriyaTest/1.0", "Referer" to "https://monochrome.example/"),
            destinationFile = dest,
            onProgress = { progressEvents += it },
        )

        assertTrue(dest.isFile)
        assertArrayEquals(payload, dest.readBytes())
        assertEquals(24, result.streamInfo.bitsPerSample)
        assertEquals(96_000, result.streamInfo.sampleRateHz)
        assertFalse(result.remuxedFromMp4)
        assertTrue(progressEvents.isNotEmpty())
        assertEquals(payload.size.toLong(), progressEvents.last().bytesDownloaded)
        assertTrue(recordedHeaders.all { it["User-Agent"] == "AriyaTest/1.0" && it["Referer"] == "https://monochrome.example/" })

        // Verify metadata embedding preserves valid FLAC header
        val writer = AudioTagWriter(OkHttpClient())
        val tagged = writer.embedMetadata(
            audioFile = dest,
            title = "Lossless Song",
            artist = "Ariya Artist",
            album = "Master Album",
            year = "2026",
            trackNumber = 2,
            discNumber = 1,
            requireFlac = true,
        )
        assertTrue(tagged)
        val verified = FileInputStream(dest).use { FlacStreamInfoProbe.probe(it) }
        assertNotNull(verified)
        assertEquals(24, verified!!.bitsPerSample)
        assertEquals(96_000, verified.sampleRateHz)
    }

    @Test
    fun largeFileDownloadsInParallelChunksAndRetriesFailedChunk() = runTest {
        val payload = buildSyntheticFlac(bitsPerSample = 16, sampleRateHz = 44_100, channels = 2, totalSize = 620 * 1024)
        val failedChunkOnce = AtomicInteger(0)
        val seenRanges = CopyOnWriteArrayList<String>()

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val rangeHeader = request.getHeader("Range") ?: ""
                seenRanges += rangeHeader
                if (rangeHeader.startsWith("bytes=196608-") && failedChunkOnce.getAndIncrement() == 0) {
                    return MockResponse().setResponseCode(503).setBody("Temporary edge busy")
                }
                return serveRange(payload, rangeHeader)
            }
        }

        val dest = File(tempFolder.root, "large_parallel.flac")
        val result = engine.downloadFlac(
            url = server.url("/large.flac").toString(),
            destinationFile = dest,
        )

        assertArrayEquals(payload, dest.readBytes())
        assertEquals(16, result.streamInfo.bitsPerSample)
        assertEquals(44_100, result.streamInfo.sampleRateHz)
        assertTrue("Expected >= 4 range requests for parallel multi-chunk", seenRanges.size >= 4)
        assertTrue("Expected failed chunk retry", failedChunkOnce.get() >= 1)
    }

    @Test
    fun resumesInterruptedPartialDownloadWithoutRedownloadingCompletedSlices() = runTest {
        val payload = buildSyntheticFlac(bitsPerSample = 24, sampleRateHz = 48_000, channels = 2, totalSize = 512 * 1024)
        val seenRanges = CopyOnWriteArrayList<String>()
        installRangeDispatcher(payload) { request ->
            seenRanges += request.getHeader("Range") ?: ""
        }

        val url = server.url("/resume.flac").toString()
        val dest = File(tempFolder.root, "resumed.flac")
        val partFile = File(tempFolder.root, "resumed.flac.part")
        val idxFile = File(tempFolder.root, "resumed.flac.part.idx")

        // Pre-populate full size part file with probe bytes (0..65535) + slice 0 (65536..196607) written
        val preWrittenEnd = 65536 + 131072
        partFile.writeBytes(payload.copyOfRange(0, payload.size))
        // Corrupt remaining bytes on purpose to prove remaining slices actually get rewritten from server
        java.io.RandomAccessFile(partFile, "rw").use { raf ->
            raf.seek(preWrittenEnd.toLong())
            raf.write(ByteArray(payload.size - preWrittenEnd) { 0x5A })
        }
        idxFile.writeText("${payload.size}\n$url\n0")

        val result = engine.downloadFlac(
            url = url,
            destinationFile = dest,
            partFile = partFile,
        )

        assertArrayEquals(payload, dest.readBytes())
        assertEquals(payload.size.toLong(), result.totalBytes)
        // Slice 0 started at 65536 and should NOT have been re-requested
        assertFalse(seenRanges.any { it.startsWith("bytes=65536-") })
        assertTrue(seenRanges.any { it.startsWith("bytes=196608-") })
        assertFalse(idxFile.exists())
        assertFalse(partFile.exists())
    }

    @Test
    fun streamsNonRangeServerSinglePassWithoutDuplicateRequest() = runTest {
        val payload = buildSyntheticFlac(bitsPerSample = 16, sampleRateHz = 44_100, channels = 2, totalSize = 150 * 1024)
        val requestCount = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requestCount.incrementAndGet()
                return MockResponse()
                    .setResponseCode(200)
                    .setHeader("Content-Type", "audio/flac")
                    .setBody(Buffer().write(payload))
            }
        }

        val dest = File(tempFolder.root, "non_range.flac")
        val result = engine.downloadFlac(
            url = server.url("/stream.flac").toString(),
            destinationFile = dest,
        )

        assertArrayEquals(payload, dest.readBytes())
        assertEquals(1, requestCount.get())
        assertEquals(payload.size.toLong(), result.totalBytes)
    }

    @Test
    fun concurrentMultiTrackDownloadsCompleteIndependently() = runTest {
        val tracks = listOf(
            "/t1.flac" to buildSyntheticFlac(16, 44_100, 2, 120 * 1024),
            "/t2.flac" to buildSyntheticFlac(24, 48_000, 2, 300 * 1024),
            "/t3.flac" to buildSyntheticFlac(24, 96_000, 2, 180 * 1024),
        )
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val match = tracks.firstOrNull { request.path == it.first }
                    ?: return MockResponse().setResponseCode(404)
                return serveRange(match.second, request.getHeader("Range") ?: "")
            }
        }

        val results = tracks.mapIndexed { idx, (path, _) ->
            async {
                val out = File(tempFolder.root, "concurrent_$idx.flac")
                engine.downloadFlac(server.url(path).toString(), destinationFile = out)
            }
        }.awaitAll()

        tracks.forEachIndexed { idx, (_, expectedBytes) ->
            assertArrayEquals(expectedBytes, results[idx].file.readBytes())
        }
    }

    @Test
    fun rejectsHtmlErrorPagesAndInvalidPayloadsImmediately() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html")
                .setBody("<html><body>Access Denied</body></html>"),
        )
        val htmlDest = File(tempFolder.root, "bad_html.flac")
        val htmlError = runCatching {
            engine.downloadFlac(server.url("/html").toString(), destinationFile = htmlDest)
        }.exceptionOrNull() as? FlacTransferException
        assertNotNull(htmlError)
        assertEquals(FlacTransferFailureKind.INVALID_PAYLOAD, htmlError!!.kind)
        assertFalse(htmlDest.exists())

        // Even with audio/flac Content-Type, fake MP3/non-FLAC bytes must be rejected
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "audio/flac")
                .setBody(Buffer().write(ByteArray(4096) { 0xFF.toByte() })),
        )
        val rawDest = File(tempFolder.root, "bad_bytes.flac")
        val rawError = runCatching {
            engine.downloadFlac(server.url("/raw").toString(), destinationFile = rawDest)
        }.exceptionOrNull() as? FlacTransferException
        assertNotNull(rawError)
        assertEquals(FlacTransferFailureKind.INVALID_PAYLOAD, rawError!!.kind)
        assertFalse(rawDest.exists())
    }

    @Test
    fun classifiesExpiredUrlAndAuthFailureAccurately() = runTest {
        server.enqueue(MockResponse().setResponseCode(403))
        val expiredError = runCatching {
            engine.downloadFlac(server.url("/expired").toString(), destinationFile = File(tempFolder.root, "e.flac"))
        }.exceptionOrNull() as? FlacTransferException
        assertNotNull(expiredError)
        assertEquals(FlacTransferFailureKind.URL_EXPIRED, expiredError!!.kind)
        assertEquals(403, expiredError.httpCode)

        server.enqueue(MockResponse().setResponseCode(401))
        val authError = runCatching {
            engine.downloadFlac(server.url("/auth").toString(), destinationFile = File(tempFolder.root, "a.flac"))
        }.exceptionOrNull() as? FlacTransferException
        assertNotNull(authError)
        assertEquals(FlacTransferFailureKind.AUTH_FAILED, authError!!.kind)
        assertEquals(401, authError.httpCode)
    }

    private fun installRangeDispatcher(
        payload: ByteArray,
        onRequest: (RecordedRequest) -> Unit = {},
    ) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                onRequest(request)
                return serveRange(payload, request.getHeader("Range") ?: "")
            }
        }
    }

    private fun serveRange(payload: ByteArray, rangeHeader: String): MockResponse {
        val match = Regex("""bytes=(\d+)-(\d*)""").find(rangeHeader)
            ?: return MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "audio/flac")
                .setBody(Buffer().write(payload))

        val start = match.groupValues[1].toInt().coerceIn(0, payload.lastIndex)
        val requestedEnd = match.groupValues[2].toIntOrNull() ?: payload.lastIndex
        val end = requestedEnd.coerceIn(start, payload.lastIndex)
        val slice = payload.copyOfRange(start, end + 1)
        return MockResponse()
            .setResponseCode(206)
            .setHeader("Content-Type", "audio/flac")
            .setHeader("Content-Range", "bytes $start-$end/${payload.size}")
            .setBody(Buffer().write(slice))
    }

    private fun buildSyntheticFlac(
        bitsPerSample: Int,
        sampleRateHz: Int,
        channels: Int,
        totalSize: Int,
    ): ByteArray {
        val data = ByteArray(totalSize) { idx -> ((idx * 31 + 7) and 0x7F).toByte() }
        // fLaC magic
        data[0] = 'f'.code.toByte()
        data[1] = 'L'.code.toByte()
        data[2] = 'a'.code.toByte()
        data[3] = 'C'.code.toByte()
        // STREAMINFO block header (isLast = true, type = 0, len = 34)
        data[4] = 0x80.toByte()
        data[5] = 0x00
        data[6] = 0x00
        data[7] = 34
        // STREAMINFO body at offset 8
        val body = 8
        // min/max blocksize = 4096
        data[body + 0] = 0x10
        data[body + 1] = 0x00
        data[body + 2] = 0x10
        data[body + 3] = 0x00
        // sampleRate (20b), channels-1 (3b), bits-1 (5b), totalSamples (36b)
        val sr = sampleRateHz
        val chM1 = channels - 1
        val bpsM1 = bitsPerSample - 1
        val samples = 48_000L
        data[body + 10] = ((sr ushr 12) and 0xFF).toByte()
        data[body + 11] = ((sr ushr 4) and 0xFF).toByte()
        data[body + 12] = (((sr and 0x0F) shl 4) or ((chM1 and 0x07) shl 1) or ((bpsM1 ushr 4) and 0x01)).toByte()
        data[body + 13] = (((bpsM1 and 0x0F) shl 4) or ((samples ushr 32).toInt() and 0x0F)).toByte()
        data[body + 14] = ((samples ushr 24) and 0xFF).toByte()
        data[body + 15] = ((samples ushr 16) and 0xFF).toByte()
        data[body + 16] = ((samples ushr 8) and 0xFF).toByte()
        data[body + 17] = (samples and 0xFF).toByte()
        return data
    }
}
