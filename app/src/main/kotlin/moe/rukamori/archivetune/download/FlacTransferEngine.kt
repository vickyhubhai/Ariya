/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.lossless.FlacStreamInfo
import moe.rukamori.archivetune.lossless.FlacStreamInfoProbe
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.BufferedSource
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

enum class FlacTransferFailureKind(val isRetryable: Boolean) {
    AUTH_FAILED(false),
    URL_EXPIRED(false),
    RATE_LIMITED(true),
    INVALID_PAYLOAD(false),
    NETWORK_ERROR(true),
    HTTP_ERROR(true),
}

class FlacTransferException(
    val kind: FlacTransferFailureKind,
    val httpCode: Int? = null,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

data class FlacTransferProgress(
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
)

data class FlacTransferResult(
    val file: File,
    val streamInfo: FlacStreamInfo,
    val remuxedFromMp4: Boolean,
    val totalBytes: Long,
)

/**
 * High-speed, integrity-verified FLAC HTTP transfer engine.
 *
 * Uses a pooled OkHttp client, bounded 64 KiB header probing to reject non-FLAC/HTML payloads
 * before downloading full bodies, parallel HTTP Range multi-chunk transfer with per-chunk retry
 * and `.part` checkpoint resume, single-stream resume fallback when Range is unavailable, and
 * strict `FlacStreamInfoProbe` + `Mp4FlacRemuxer` validation before atomically committing files.
 */
@Singleton
class FlacTransferEngine internal constructor(
    baseHttpClient: OkHttpClient,
    private val chunkSizeBytes: Long,
    private val maxParallelChunks: Int,
    private val minMultiChunkBytes: Long,
) {
    @Inject
    constructor(baseHttpClient: OkHttpClient) : this(
        baseHttpClient = baseHttpClient,
        chunkSizeBytes = DEFAULT_CHUNK_SIZE_BYTES,
        maxParallelChunks = DEFAULT_PARALLEL_CHUNKS,
        minMultiChunkBytes = DEFAULT_MIN_MULTICHUNK_BYTES,
    )
    private val client: OkHttpClient = baseHttpClient.newBuilder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 24
                maxRequestsPerHost = 6
            },
        )
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun downloadFlac(
        url: String,
        headers: Map<String, String> = emptyMap(),
        destinationFile: File,
        partFile: File = File(destinationFile.parentFile ?: destinationFile.absoluteFile.parentFile, "${destinationFile.name}.part"),
        onProgress: (FlacTransferProgress) -> Unit = {},
    ): FlacTransferResult = withContext(Dispatchers.IO) {
        destinationFile.parentFile?.mkdirs()
        partFile.parentFile?.mkdirs()
        val indexFile = File(partFile.parentFile, "${partFile.name}.idx")

        val sanitizedHeaders = headers
            .filterKeys { !it.equals("Range", ignoreCase = true) }

        val probe = executeProbeWithRetry(url, sanitizedHeaders)
        probe.use { probeResp ->
            val contentRange = parseContentRange(probeResp.response.header("Content-Range"))
            val isPartial = probeResp.response.code == 206 && contentRange != null
            val headerLength = probeResp.response.header("Content-Length")?.toLongOrNull()
            val totalBytes = contentRange?.totalBytes
                ?: if (probeResp.response.code == 200) headerLength ?: -1L else -1L

            if (totalBytes in 1 until MIN_VALID_FLAC_BYTES) {
                throw FlacTransferException(
                    kind = FlacTransferFailureKind.INVALID_PAYLOAD,
                    httpCode = probeResp.response.code,
                    message = "FLAC payload too small ($totalBytes bytes)",
                )
            }

            if (isPartial && totalBytes >= minMultiChunkBytes && probeResp.headBytes.isNotEmpty()) {
                probeResp.closeQuietly()
                downloadParallelRange(
                    url = url,
                    headers = sanitizedHeaders,
                    headBytes = probeResp.headBytes,
                    totalBytes = totalBytes,
                    partFile = partFile,
                    indexFile = indexFile,
                    onProgress = onProgress,
                )
            } else if (isPartial && totalBytes > 0L) {
                probeResp.closeQuietly()
                downloadSequentialRange(
                    url = url,
                    headers = sanitizedHeaders,
                    headBytes = probeResp.headBytes,
                    totalBytes = totalBytes,
                    partFile = partFile,
                    indexFile = indexFile,
                    onProgress = onProgress,
                )
            } else {
                // Non-Range 200 OK (or unknown total size): stream directly from the already-open body.
                streamSingleResponse(
                    response = probeResp.response,
                    headBytes = probeResp.headBytes,
                    totalBytes = totalBytes,
                    partFile = partFile,
                    indexFile = indexFile,
                    onProgress = onProgress,
                )
            }
        }

        finalizeAndValidate(
            partFile = partFile,
            indexFile = indexFile,
            destinationFile = destinationFile,
        )
    }

    private suspend fun executeProbeWithRetry(
        url: String,
        headers: Map<String, String>,
    ): ProbeHandle {
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt < MAX_ATTEMPTS) {
            attempt++
            val request = Request.Builder()
                .url(url)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .header("Range", "bytes=0-${PROBE_BYTES - 1}")
                .header("Accept", "*/*")
                .build()

            var response: Response? = null
            try {
                response = client.newCall(request).execute()
                classifyFailureIfNeeded(response)?.let { failure ->
                    val retryAfterMs = retryAfterMillis(response)
                    response.close()
                    if (!failure.kind.isRetryable || attempt >= MAX_ATTEMPTS) {
                        throw failure
                    }
                    delay(maxOf(backoffMs(attempt), retryAfterMs))
                    continue
                }

                validateResponseHeaders(response)
                val body = response.body
                val source = body.source()
                val headBytes = readUpTo(source, PROBE_BYTES)
                if (headBytes.isEmpty()) {
                    response.close()
                    throw FlacTransferException(
                        kind = FlacTransferFailureKind.INVALID_PAYLOAD,
                        httpCode = response.code,
                        message = "Empty response body",
                    )
                }
                if (!looksLikeSupportedFlacOrContainer(headBytes)) {
                    response.close()
                    throw FlacTransferException(
                        kind = FlacTransferFailureKind.INVALID_PAYLOAD,
                        httpCode = response.code,
                        message = "Payload header is not FLAC or fMP4 (head=${asciiPreview(headBytes)})",
                    )
                }
                return ProbeHandle(response, headBytes)
            } catch (ce: CancellationException) {
                response?.close()
                throw ce
            } catch (fte: FlacTransferException) {
                lastError = fte
                if (!fte.kind.isRetryable || attempt >= MAX_ATTEMPTS) throw fte
                delay(backoffMs(attempt))
            } catch (io: IOException) {
                response?.close()
                lastError = io
                if (attempt >= MAX_ATTEMPTS) {
                    throw FlacTransferException(
                        kind = FlacTransferFailureKind.NETWORK_ERROR,
                        message = io.message ?: "Network error while probing stream",
                        cause = io,
                    )
                }
                delay(backoffMs(attempt))
            }
        }
        throw FlacTransferException(
            kind = FlacTransferFailureKind.NETWORK_ERROR,
            message = lastError?.message ?: "Probe retries exhausted",
            cause = lastError,
        )
    }

    private suspend fun downloadParallelRange(
        url: String,
        headers: Map<String, String>,
        headBytes: ByteArray,
        totalBytes: Long,
        partFile: File,
        indexFile: File,
        onProgress: (FlacTransferProgress) -> Unit,
    ) = coroutineScope {
        val completedSlices = loadOrResetPartState(
            partFile = partFile,
            indexFile = indexFile,
            url = url,
            totalBytes = totalBytes,
        )
        RandomAccessFile(partFile, "rw").use { raf ->
            if (raf.length() != totalBytes) {
                raf.setLength(totalBytes)
            }
            raf.seek(0L)
            raf.write(headBytes)
        }

        val startOffset = headBytes.size.toLong()
        val slices = buildSlices(startOffset, totalBytes, chunkSizeBytes)
        val completedBytes = AtomicLong(
            startOffset + slices.filter { it.index in completedSlices }.sumOf { it.length },
        )
        val tracker = ProgressTracker(totalBytes, onProgress)
        tracker.report(completedBytes.get(), force = true)

        val pendingSlices = slices.filterNot { it.index in completedSlices }
        if (pendingSlices.isNotEmpty()) {
            val nextIndex = AtomicInteger(0)
            val indexMutex = Mutex()
            val workerCount = maxParallelChunks.coerceIn(1, pendingSlices.size)

            val jobs = (0 until workerCount).map {
                async(Dispatchers.IO) {
                    val buffer = ByteArray(IO_BUFFER_BYTES)
                    while (true) {
                        val pos = nextIndex.getAndIncrement()
                        if (pos >= pendingSlices.size) break
                        val slice = pendingSlices[pos]
                        downloadSliceWithRetry(
                            url = url,
                            headers = headers,
                            partFile = partFile,
                            slice = slice,
                            buffer = buffer,
                            completedBytes = completedBytes,
                            tracker = tracker,
                        )
                        completedSlices.add(slice.index)
                        indexMutex.withLock {
                            saveIndexState(indexFile, url, totalBytes, completedSlices)
                        }
                    }
                }
            }
            jobs.awaitAll()
        }
        tracker.report(totalBytes, force = true)
    }

    private suspend fun downloadSliceWithRetry(
        url: String,
        headers: Map<String, String>,
        partFile: File,
        slice: ByteSlice,
        buffer: ByteArray,
        completedBytes: AtomicLong,
        tracker: ProgressTracker,
    ) {
        var offsetWritten = 0L
        var attempt = 0
        var lastError: Throwable? = null

        while (attempt < MAX_ATTEMPTS) {
            attempt++
            val rangeStart = slice.start + offsetWritten
            val remainingExpected = slice.length - offsetWritten
            if (remainingExpected <= 0L) return

            val request = Request.Builder()
                .url(url)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .header("Range", "bytes=$rangeStart-${slice.endInclusive}")
                .header("Accept", "*/*")
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    classifyFailureIfNeeded(response)?.let { failure ->
                        val retryAfterMs = retryAfterMillis(response)
                        if (!failure.kind.isRetryable || attempt >= MAX_ATTEMPTS) {
                            throw failure
                        }
                        delay(maxOf(backoffMs(attempt), retryAfterMs))
                        return@use
                    }

                    if (response.code != 206 && !(rangeStart == 0L && response.code == 200)) {
                        throw FlacTransferException(
                            kind = FlacTransferFailureKind.HTTP_ERROR,
                            httpCode = response.code,
                            message = "Expected 206 Partial Content for range $rangeStart-${slice.endInclusive}, got ${response.code}",
                        )
                    }

                    val input = response.body.byteStream()
                    RandomAccessFile(partFile, "rw").use { raf ->
                        raf.seek(rangeStart)
                        var remaining = remainingExpected
                        while (remaining > 0L) {
                            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                            val read = input.read(buffer, 0, toRead)
                            if (read < 0) break
                            raf.write(buffer, 0, read)
                            offsetWritten += read
                            remaining -= read
                            val totalNow = completedBytes.addAndGet(read.toLong())
                            tracker.report(totalNow)
                        }
                    }

                    if (offsetWritten >= slice.length) {
                        return
                    }
                    lastError = IOException("Truncated slice ${slice.index}: got $offsetWritten / ${slice.length}")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (fte: FlacTransferException) {
                lastError = fte
                if (!fte.kind.isRetryable || attempt >= MAX_ATTEMPTS) throw fte
                delay(backoffMs(attempt))
            } catch (io: IOException) {
                lastError = io
                if (attempt >= MAX_ATTEMPTS) {
                    throw FlacTransferException(
                        kind = FlacTransferFailureKind.NETWORK_ERROR,
                        message = "Chunk ${slice.index} failed after $attempt attempts: ${io.message}",
                        cause = io,
                    )
                }
                delay(backoffMs(attempt))
            }
        }

        throw FlacTransferException(
            kind = FlacTransferFailureKind.NETWORK_ERROR,
            message = lastError?.message ?: "Chunk ${slice.index} retries exhausted",
            cause = lastError,
        )
    }

    private suspend fun downloadSequentialRange(
        url: String,
        headers: Map<String, String>,
        headBytes: ByteArray,
        totalBytes: Long,
        partFile: File,
        indexFile: File,
        onProgress: (FlacTransferProgress) -> Unit,
    ) {
        val state = readIndexState(indexFile)
        val canResume = state != null &&
            state.url == url &&
            state.totalBytes == totalBytes &&
            partFile.isFile &&
            partFile.length() in headBytes.size.toLong()..totalBytes

        var downloaded = if (canResume) {
            partFile.length()
        } else {
            runCatching { indexFile.delete() }
            FileOutputStream(partFile).use { it.write(headBytes) }
            saveIndexState(indexFile, url, totalBytes, emptySet())
            headBytes.size.toLong()
        }

        val tracker = ProgressTracker(totalBytes, onProgress)
        tracker.report(downloaded, force = true)
        if (downloaded >= totalBytes) return

        val buffer = ByteArray(IO_BUFFER_BYTES)
        var attempt = 0
        var lastError: Throwable? = null
        while (downloaded < totalBytes && attempt < MAX_ATTEMPTS) {
            attempt++
            val request = Request.Builder()
                .url(url)
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .header("Range", "bytes=$downloaded-${totalBytes - 1}")
                .header("Accept", "*/*")
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    classifyFailureIfNeeded(response)?.let { failure ->
                        if (!failure.kind.isRetryable || attempt >= MAX_ATTEMPTS) throw failure
                        delay(maxOf(backoffMs(attempt), retryAfterMillis(response)))
                        return@use
                    }
                    if (response.code != 206) {
                        throw FlacTransferException(
                            kind = FlacTransferFailureKind.HTTP_ERROR,
                            httpCode = response.code,
                            message = "Expected HTTP 206 on resume, got ${response.code}",
                        )
                    }
                    val input = response.body.byteStream()
                    FileOutputStream(partFile, true).use { out ->
                        while (downloaded < totalBytes) {
                            val toRead = minOf(buffer.size.toLong(), totalBytes - downloaded).toInt()
                            val read = input.read(buffer, 0, toRead)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            tracker.report(downloaded)
                        }
                        out.flush()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (fte: FlacTransferException) {
                lastError = fte
                if (!fte.kind.isRetryable || attempt >= MAX_ATTEMPTS) throw fte
                delay(backoffMs(attempt))
            } catch (io: IOException) {
                lastError = io
                if (attempt >= MAX_ATTEMPTS) {
                    throw FlacTransferException(
                        kind = FlacTransferFailureKind.NETWORK_ERROR,
                        message = io.message ?: "Sequential range download failed",
                        cause = io,
                    )
                }
                delay(backoffMs(attempt))
            }
        }
        if (downloaded < totalBytes) {
            throw FlacTransferException(
                kind = FlacTransferFailureKind.NETWORK_ERROR,
                message = lastError?.message ?: "Incomplete sequential transfer ($downloaded / $totalBytes)",
                cause = lastError,
            )
        }
        tracker.report(downloaded, force = true)
    }

    private fun streamSingleResponse(
        response: Response,
        headBytes: ByteArray,
        totalBytes: Long,
        partFile: File,
        indexFile: File,
        onProgress: (FlacTransferProgress) -> Unit,
    ) {
        runCatching { indexFile.delete() }
        val tracker = ProgressTracker(totalBytes, onProgress)
        var written = 0L
        val buffer = ByteArray(IO_BUFFER_BYTES)
        try {
            FileOutputStream(partFile, false).use { out ->
                out.write(headBytes)
                written += headBytes.size
                tracker.report(written, force = true)

                val input = response.body.byteStream()
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    written += read
                    tracker.report(written)
                }
                out.flush()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (io: IOException) {
            throw FlacTransferException(
                kind = FlacTransferFailureKind.NETWORK_ERROR,
                message = "Stream interrupted after $written bytes: ${io.message}",
                cause = io,
            )
        }
        if (totalBytes > 0L && written != totalBytes) {
            throw FlacTransferException(
                kind = FlacTransferFailureKind.NETWORK_ERROR,
                message = "Incomplete transfer: received $written of $totalBytes bytes",
            )
        }
        tracker.report(written, force = true)
    }

    private fun finalizeAndValidate(
        partFile: File,
        indexFile: File,
        destinationFile: File,
    ): FlacTransferResult {
        if (!partFile.isFile || partFile.length() < MIN_VALID_FLAC_BYTES) {
            cleanupTemp(partFile, indexFile)
            throw FlacTransferException(
                kind = FlacTransferFailureKind.INVALID_PAYLOAD,
                message = "Downloaded FLAC file is empty or too short (${partFile.length()} bytes)",
            )
        }

        var workingFile = partFile
        var remuxedFromMp4 = false
        var streamInfo = FileInputStream(workingFile).use { FlacStreamInfoProbe.probe(it) }

        if (streamInfo == null && Mp4FlacRemuxer.isMp4Flac(workingFile)) {
            val remuxedTmp = File(partFile.parentFile, "${partFile.name}.remux.flac")
            runCatching { remuxedTmp.delete() }
            if (Mp4FlacRemuxer.remux(workingFile, remuxedTmp)) {
                remuxedFromMp4 = true
                runCatching { partFile.delete() }
                workingFile = remuxedTmp
                streamInfo = FileInputStream(workingFile).use { FlacStreamInfoProbe.probe(it) }
            } else {
                runCatching { remuxedTmp.delete() }
            }
        }

        val verifiedInfo = streamInfo ?: run {
            cleanupTemp(workingFile, indexFile)
            runCatching { partFile.delete() }
            throw FlacTransferException(
                kind = FlacTransferFailureKind.INVALID_PAYLOAD,
                message = "Downloaded payload failed FLAC header verification",
            )
        }

        if (destinationFile.exists()) {
            destinationFile.delete()
        }
        if (!workingFile.renameTo(destinationFile)) {
            FileInputStream(workingFile).use { input ->
                FileOutputStream(destinationFile).use { output ->
                    input.copyTo(output, IO_BUFFER_BYTES)
                }
            }
            runCatching { workingFile.delete() }
        }
        runCatching { indexFile.delete() }
        Timber.tag(TAG).d(
            "Verified FLAC (%d-bit / %d Hz, %d bytes, remuxed=%b) -> %s",
            verifiedInfo.bitsPerSample,
            verifiedInfo.sampleRateHz,
            destinationFile.length(),
            remuxedFromMp4,
            destinationFile.name,
        )
        return FlacTransferResult(
            file = destinationFile,
            streamInfo = verifiedInfo,
            remuxedFromMp4 = remuxedFromMp4,
            totalBytes = destinationFile.length(),
        )
    }

    private fun validateResponseHeaders(response: Response) {
        val finalUrl = response.request.url.toString().lowercase()
        if (finalUrl.contains(".m3u8") || finalUrl.contains(".mpd")) {
            response.close()
            throw FlacTransferException(
                kind = FlacTransferFailureKind.INVALID_PAYLOAD,
                httpCode = response.code,
                message = "Manifest URL (.m3u8/.mpd) cannot be downloaded directly as FLAC",
            )
        }
        val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
        if (contentType != null && contentType in REJECTED_CONTENT_TYPES) {
            response.close()
            throw FlacTransferException(
                kind = FlacTransferFailureKind.INVALID_PAYLOAD,
                httpCode = response.code,
                message = "Rejected non-audio Content-Type: $contentType",
            )
        }
    }

    private fun classifyFailureIfNeeded(response: Response): FlacTransferException? {
        if (response.isSuccessful) return null
        val code = response.code
        val kind = when (code) {
            401 -> FlacTransferFailureKind.AUTH_FAILED
            403, 410 -> FlacTransferFailureKind.URL_EXPIRED
            429 -> FlacTransferFailureKind.RATE_LIMITED
            else -> FlacTransferFailureKind.HTTP_ERROR
        }
        return FlacTransferException(
            kind = kind,
            httpCode = code,
            message = "HTTP $code ${response.message}".trim(),
        )
    }

    private fun looksLikeSupportedFlacOrContainer(head: ByteArray): Boolean {
        if (head.size < 4) return false
        val ascii4 = String(head, 0, 4, Charsets.US_ASCII)
        if (ascii4 == "fLaC") return true
        // Native FLAC with leading ID3v2 header
        if (head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
            return containsAscii(head, "fLaC")
        }
        // ISO-BMFF container (ftyp / moov) for fMP4-wrapped FLAC (dfLa)
        if (head.size >= 8) {
            val boxType = String(head, 4, 4, Charsets.US_ASCII)
            if (boxType == "ftyp" || boxType == "moov" || boxType == "styp") return true
        }
        return false
    }

    private fun containsAscii(haystack: ByteArray, needle: String): Boolean {
        val target = needle.toByteArray(Charsets.US_ASCII)
        for (i in 0..(haystack.size - target.size)) {
            var ok = true
            for (j in target.indices) {
                if (haystack[i + j] != target[j]) {
                    ok = false
                    break
                }
            }
            if (ok) return true
        }
        return false
    }

    private fun asciiPreview(bytes: ByteArray): String =
        bytes.copyOfRange(0, minOf(bytes.size, 24))
            .map { b -> val c = b.toInt() and 0xFF; if (c in 32..126) c.toChar() else '.' }
            .joinToString("")

    private fun readUpTo(source: BufferedSource, maxBytes: Int): ByteArray {
        val buffer = ByteArray(maxBytes)
        var filled = 0
        while (filled < maxBytes) {
            val read = source.read(buffer, filled, maxBytes - filled)
            if (read <= 0) break
            filled += read
        }
        return if (filled == buffer.size) buffer else buffer.copyOf(filled)
    }

    private fun cleanupTemp(partFile: File, indexFile: File) {
        runCatching { partFile.delete() }
        runCatching { indexFile.delete() }
    }

    private fun loadOrResetPartState(
        partFile: File,
        indexFile: File,
        url: String,
        totalBytes: Long,
    ): MutableSet<Int> {
        val state = readIndexState(indexFile)
        if (state != null &&
            state.url == url &&
            state.totalBytes == totalBytes &&
            partFile.isFile &&
            partFile.length() == totalBytes
        ) {
            return state.completedSlices.toMutableSet()
        }
        cleanupTemp(partFile, indexFile)
        saveIndexState(indexFile, url, totalBytes, emptySet())
        return mutableSetOf()
    }

    private fun readIndexState(indexFile: File): IndexState? = runCatching {
        if (!indexFile.isFile) return null
        val lines = indexFile.readLines()
        if (lines.size < 2) return null
        val total = lines[0].toLongOrNull() ?: return null
        val url = lines[1]
        val completed = lines.getOrNull(2)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.toSet()
            ?: emptySet()
        IndexState(total, url, completed)
    }.getOrNull()

    private fun saveIndexState(
        indexFile: File,
        url: String,
        totalBytes: Long,
        completed: Set<Int>,
    ) {
        val content = buildString {
            appendLine(totalBytes)
            appendLine(url.replace('\n', ' ').replace('\r', ' '))
            append(completed.sorted().joinToString(","))
        }
        indexFile.writeText(content)
    }

    private fun buildSlices(startOffset: Long, totalBytes: Long, chunkSize: Long): List<ByteSlice> {
        if (startOffset >= totalBytes) return emptyList()
        val slices = mutableListOf<ByteSlice>()
        var cursor = startOffset
        var idx = 0
        while (cursor < totalBytes) {
            val end = minOf(cursor + chunkSize - 1, totalBytes - 1)
            slices += ByteSlice(index = idx++, start = cursor, endInclusive = end)
            cursor = end + 1
        }
        return slices
    }

    private fun parseContentRange(header: String?): ContentRange? {
        if (header.isNullOrBlank()) return null
        val match = CONTENT_RANGE_REGEX.find(header.trim()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull()
        return ContentRange(start, end, total)
    }

    private fun retryAfterMillis(response: Response): Long {
        val raw = response.header("Retry-After")?.trim()?.toLongOrNull() ?: return 0L
        return (raw * 1000L).coerceIn(0L, 15_000L)
    }

    private fun backoffMs(attempt: Int): Long = when (attempt) {
        1 -> 500L
        2 -> 1500L
        else -> 3000L
    }

    private data class ContentRange(val start: Long, val end: Long, val totalBytes: Long?)
    private data class ByteSlice(val index: Int, val start: Long, val endInclusive: Long) {
        val length: Long get() = endInclusive - start + 1L
    }
    private data class IndexState(val totalBytes: Long, val url: String, val completedSlices: Set<Int>)

    private class ProbeHandle(
        val response: Response,
        val headBytes: ByteArray,
    ) : AutoCloseable {
        override fun close() = response.close()
        fun closeQuietly() = runCatching { response.close() }
    }

    private class ProgressTracker(
        private val totalBytes: Long,
        private val onProgress: (FlacTransferProgress) -> Unit,
    ) {
        private val startedAtNs = System.nanoTime()
        private var lastReportAtNs = startedAtNs
        private var lastBytes = 0L

        @Synchronized
        fun report(bytesDownloaded: Long, force: Boolean = false) {
            val now = System.nanoTime()
            if (!force && now - lastReportAtNs < PROGRESS_INTERVAL_NS) return
            val elapsedNs = (now - lastReportAtNs).coerceAtLeast(1L)
            val deltaBytes = (bytesDownloaded - lastBytes).coerceAtLeast(0L)
            val totalElapsedNs = (now - startedAtNs).coerceAtLeast(1L)
            val speed = if (elapsedNs >= PROGRESS_INTERVAL_NS && deltaBytes > 0L) {
                (deltaBytes * 1_000_000_000L) / elapsedNs
            } else {
                (bytesDownloaded * 1_000_000_000L) / totalElapsedNs
            }
            lastReportAtNs = now
            lastBytes = bytesDownloaded
            onProgress(
                FlacTransferProgress(
                    bytesDownloaded = bytesDownloaded,
                    totalBytes = totalBytes,
                    speedBytesPerSec = speed.coerceAtLeast(0L),
                ),
            )
        }
    }

    companion object {
        private const val TAG = "FlacTransferEngine"
        private const val PROBE_BYTES = 64 * 1024
        private const val MIN_VALID_FLAC_BYTES = 1024L
        private const val IO_BUFFER_BYTES = 128 * 1024
        private const val DEFAULT_CHUNK_SIZE_BYTES = 2L * 1024L * 1024L
        private const val DEFAULT_PARALLEL_CHUNKS = 3
        private const val DEFAULT_MIN_MULTICHUNK_BYTES = 1024L * 1024L
        private const val MAX_ATTEMPTS = 3
        private const val PROGRESS_INTERVAL_NS = 150_000_000L

        private val CONTENT_RANGE_REGEX = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)
        private val REJECTED_CONTENT_TYPES = setOf(
            "text/html",
            "application/json",
            "text/plain",
            "application/xhtml+xml",
            "application/vnd.apple.mpegurl",
            "application/x-mpegurl",
            "application/dash+xml",
        )
    }
}
