/*
 * Ariya (2026) | by Vicky
 * LastWave-Native (GPL-3.0) AudioTagWriter adaptation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.download

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Embeds metadata (Title, Artist, Album, Year), cover art, and lyrics directly into downloaded
 * audio files using native container blocks for FLAC (`VORBIS_COMMENT` + `METADATA_BLOCK_PICTURE`)
 * or ID3v2.3 headers for other/unframed payloads. All writes validate into a temp file before
 * atomically replacing the original file.
 */
@Singleton
class AudioTagWriter
    @Inject
    constructor(
        private val okHttpClient: OkHttpClient,
    ) {
        private enum class ContainerKind { FLAC, OTHER }

        private data class FlacBlockRef(
            val type: Int,
            val bodyStart: Long,
            val bodyLen: Int,
        )

        fun embedMetadata(
            audioFile: File,
            title: String,
            artist: String,
            album: String? = null,
            artworkUrl: String? = null,
            lyrics: String? = null,
            year: String? = null,
            artworkFallbackUrl: String? = null,
            trackNumber: Int? = null,
            discNumber: Int? = null,
            requireFlac: Boolean = false,
        ): Boolean {
            if (!audioFile.exists() || audioFile.length() <= 0L) return false

            return try {
                val artworkBytes =
                    listOfNotNull(artworkUrl, artworkFallbackUrl)
                        .filter(String::isNotBlank)
                        .distinct()
                        .firstNotNullOfOrNull { url ->
                            downloadArtworkBytes(url)?.let(::normalizedArtwork)
                        }

                val kind = detectContainerKind(audioFile)
                if (requireFlac && kind != ContainerKind.FLAC) {
                    Timber.tag(TAG).w("Refusing to write non-FLAC tags to %s", audioFile.name)
                    return false
                }
                val ok =
                    when (kind) {
                        ContainerKind.FLAC ->
                            embedIntoFlac(
                                audioFile = audioFile,
                                title = title,
                                artist = artist,
                                album = album,
                                artworkBytes = artworkBytes,
                                lyrics = lyrics,
                                year = year,
                                trackNumber = trackNumber,
                                discNumber = discNumber,
                            )
                        ContainerKind.OTHER ->
                            embedId3Prepend(
                                audioFile = audioFile,
                                title = title,
                                artist = artist,
                                album = album,
                                artworkBytes = artworkBytes,
                                lyrics = lyrics,
                                year = year,
                            )
                    }
                if (ok) {
                    Timber.tag(TAG).d("Embedded %s tags into %s", kind.name, audioFile.name)
                } else {
                    Timber.tag(TAG).w("Skipped tagging (unsupported or invalid structure) for %s", audioFile.name)
                }
                ok
            } catch (e: Throwable) {
                Timber.tag(TAG).w(e, "Failed to embed tags into %s", audioFile.name)
                false
            }
        }

        private fun detectContainerKind(file: File): ContainerKind {
            return try {
                RandomAccessFile(file, "r").use { input ->
                    val payloadOffset = detectExistingId3v2TagLength(file)
                    if (payloadOffset + 4L > input.length()) return ContainerKind.OTHER
                    input.seek(payloadOffset)
                    val header = ByteArray(4)
                    if (input.read(header) < 4) return ContainerKind.OTHER
                    if (
                        header[0] == 'f'.code.toByte() &&
                        header[1] == 'L'.code.toByte() &&
                        header[2] == 'a'.code.toByte() &&
                        header[3] == 'C'.code.toByte()
                    ) {
                        ContainerKind.FLAC
                    } else {
                        ContainerKind.OTHER
                    }
                }
            } catch (_: Exception) {
                ContainerKind.OTHER
            }
        }

        internal fun embedIntoFlac(
            audioFile: File,
            title: String,
            artist: String,
            album: String?,
            artworkBytes: ByteArray?,
            lyrics: String?,
            year: String? = null,
            trackNumber: Int? = null,
            discNumber: Int? = null,
        ): Boolean {
            val blocks = mutableListOf<FlacBlockRef>()
            var framesStart = -1L
            val flacStart = detectExistingId3v2TagLength(audioFile)

            RandomAccessFile(audioFile, "r").use { raf ->
                raf.seek(flacStart)
                val magic = ByteArray(4)
                if (raf.read(magic) < 4 || String(magic, StandardCharsets.US_ASCII) != FLAC_MAGIC) return false

                var offset = flacStart + 4L
                while (true) {
                    raf.seek(offset)
                    val header = ByteArray(4)
                    if (raf.read(header) < 4) return false
                    val headerByte = header[0].toInt() and 0xFF
                    val isLast = (headerByte and 0x80) != 0
                    val type = headerByte and 0x7F
                    val bodyLen =
                        ((header[1].toInt() and 0xFF) shl 16) or
                            ((header[2].toInt() and 0xFF) shl 8) or
                            (header[3].toInt() and 0xFF)
                    val bodyStart = offset + 4
                    if (bodyStart + bodyLen > raf.length()) return false
                    blocks.add(FlacBlockRef(type, bodyStart, bodyLen))
                    offset = bodyStart + bodyLen
                    if (isLast) {
                        framesStart = offset
                        break
                    }
                }
            }

            val streamInfo = blocks.firstOrNull { it.type == 0 } ?: return false
            val originalComments =
                blocks.firstOrNull { it.type == FLAC_TYPE_VORBIS_COMMENT }
                    ?.let { readFlacComments(audioFile, it) }
                    .orEmpty()
            val keptBlocks =
                blocks.filter {
                    it.type != 0 &&
                        it.type != FLAC_TYPE_VORBIS_COMMENT &&
                        !(it.type == FLAC_TYPE_PICTURE && artworkBytes != null)
                }

            val replacedFields =
                buildSet {
                    if (title.isNotBlank()) add("TITLE")
                    if (artist.isNotBlank()) addAll(setOf("ARTIST", "ALBUMARTIST"))
                    if (!album.isNullOrBlank()) add("ALBUM")
                    if (!lyrics.isNullOrBlank()) addAll(setOf("LYRICS", "UNSYNCEDLYRICS"))
                    if (!year.isNullOrBlank()) addAll(setOf("DATE", "YEAR"))
                    if (trackNumber != null && trackNumber > 0) add("TRACKNUMBER")
                    if (discNumber != null && discNumber > 0) add("DISCNUMBER")
                    if (artworkBytes != null) {
                        addAll(setOf("METADATA_BLOCK_PICTURE", "COVERART", "COVERARTMIME"))
                    }
                }
            val comments =
                originalComments
                    .filterNot { it.substringBefore('=').trim().uppercase() in replacedFields }
                    .toMutableList()
            if (title.isNotBlank()) comments += "TITLE=$title"
            if (artist.isNotBlank()) {
                comments += "ARTIST=$artist"
                comments += "ALBUMARTIST=$artist"
            }
            if (!album.isNullOrBlank()) comments += "ALBUM=$album"
            if (!lyrics.isNullOrBlank()) comments += "LYRICS=$lyrics"
            if (!year.isNullOrBlank()) {
                comments += "DATE=$year"
                comments += "YEAR=$year"
            }
            if (trackNumber != null && trackNumber > 0) comments += "TRACKNUMBER=$trackNumber"
            if (discNumber != null && discNumber > 0) comments += "DISCNUMBER=$discNumber"

            data class OutBlock(
                val type: Int,
                val fromSource: FlacBlockRef?,
                val generated: ByteArray?,
            )

            val outChain = mutableListOf<OutBlock>()
            outChain.add(OutBlock(0, streamInfo, null))
            outChain.add(OutBlock(FLAC_TYPE_VORBIS_COMMENT, null, buildVorbisCommentBody(comments)))
            if (artworkBytes != null && artworkBytes.isNotEmpty()) {
                outChain.add(OutBlock(FLAC_TYPE_PICTURE, null, buildFlacPictureBody(artworkBytes)))
            }
            keptBlocks.forEach { outChain.add(OutBlock(it.type, it, null)) }

            val tempFile = File.createTempFile("tagged_", ".flac", audioFile.parentFile)
            try {
                FileOutputStream(tempFile).buffered().use { out ->
                    out.write(FLAC_MAGIC.toByteArray(StandardCharsets.US_ASCII))
                    RandomAccessFile(audioFile, "r").use { raf ->
                        outChain.forEachIndexed { index, block ->
                            val isFinal = index == outChain.lastIndex
                            out.write(((if (isFinal) 0x80 else 0x00) or block.type) and 0xFF)
                            val len = block.fromSource?.bodyLen ?: block.generated!!.size
                            out.write((len ushr 16) and 0xFF)
                            out.write((len ushr 8) and 0xFF)
                            out.write(len and 0xFF)
                            val source = block.fromSource
                            if (source != null) {
                                raf.seek(source.bodyStart)
                                val buffer = ByteArray(64 * 1024)
                                var remaining = source.bodyLen.toLong()
                                while (remaining > 0) {
                                    val chunk = raf.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                                    if (chunk <= 0) throw java.io.IOException("FLAC block truncated while copying")
                                    out.write(buffer, 0, chunk)
                                    remaining -= chunk
                                }
                            } else {
                                out.write(block.generated!!)
                            }
                        }
                    }

                    FileInputStream(audioFile).use { input ->
                        var skipped = 0L
                        while (skipped < framesStart) {
                            val skippedNow = input.skip(framesStart - skipped)
                            if (skippedNow <= 0) break
                            skipped += skippedNow
                        }
                        input.copyTo(out)
                    }
                    out.flush()
                }
            } catch (_: Exception) {
                tempFile.delete()
                return false
            }

            val valid =
                tempFile.length() > 8L &&
                    FileInputStream(tempFile).use { input ->
                        val head = ByteArray(4)
                        input.read(head) == 4 && String(head, StandardCharsets.US_ASCII) == FLAC_MAGIC
                    }
            if (!valid) {
                tempFile.delete()
                return false
            }
            return replaceOriginal(audioFile, tempFile, minimumValidLength = 9)
        }

        private fun readFlacComments(
            audioFile: File,
            block: FlacBlockRef,
        ): List<String> =
            try {
                if (block.bodyLen <= 0) {
                    emptyList()
                } else {
                    val body = ByteArray(block.bodyLen)
                    RandomAccessFile(audioFile, "r").use { source ->
                        source.seek(block.bodyStart)
                        source.readFully(body)
                    }
                    parseVorbisComments(body, 0)
                }
            } catch (_: Exception) {
                emptyList()
            }

        private fun buildVorbisCommentBody(comments: List<String>): ByteArray {
            val out = ByteArrayOutputStream()
            val vendor = "Ariya".toByteArray(StandardCharsets.UTF_8)
            writeLe32(out, vendor.size)
            out.write(vendor)
            writeLe32(out, comments.size)
            comments.forEach { comment ->
                val bytes = comment.toByteArray(StandardCharsets.UTF_8)
                writeLe32(out, bytes.size)
                out.write(bytes)
            }
            return out.toByteArray()
        }

        private fun buildFlacPictureBody(imageBytes: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            val mime = if (isPngBytes(imageBytes)) "image/png" else "image/jpeg"
            val mimeBytes = mime.toByteArray(StandardCharsets.US_ASCII)
            val (width, height, depth) = imageDimensions(imageBytes)
            writeBe32(out, PIC_TYPE_COVER_FRONT.toInt() and 0xFF)
            writeBe32(out, mimeBytes.size)
            out.write(mimeBytes)
            writeBe32(out, 0)
            writeBe32(out, width)
            writeBe32(out, height)
            writeBe32(out, depth)
            writeBe32(out, 0)
            writeBe32(out, imageBytes.size)
            out.write(imageBytes)
            return out.toByteArray()
        }

        private fun embedId3Prepend(
            audioFile: File,
            title: String,
            artist: String,
            album: String?,
            artworkBytes: ByteArray?,
            lyrics: String?,
            year: String? = null,
        ): Boolean {
            when (detectNonFlacContainer(audioFile)) {
                "mp4" -> return embedIntoMp4(audioFile, title, artist, album, artworkBytes, lyrics, year)
                "webm" -> return embedIntoWebm(audioFile, title, artist, album, artworkBytes, lyrics, year)
                "ogg" -> return embedIntoOgg(audioFile, title, artist, album, artworkBytes, lyrics, year)
            }
            val id3TagBytes =
                buildId3v2Tag(
                    title = title,
                    artist = artist,
                    album = album,
                    artworkBytes = artworkBytes,
                    lyrics = lyrics,
                    year = year,
                )

            val audioPayloadOffset = detectExistingId3v2TagLength(audioFile)
            val tempTaggedFile = File.createTempFile("tagged_", ".tmp", audioFile.parentFile)

            FileOutputStream(tempTaggedFile).use { out ->
                out.write(id3TagBytes)
                FileInputStream(audioFile).use { input ->
                    if (audioPayloadOffset > 0) {
                        var skipped = 0L
                        while (skipped < audioPayloadOffset) {
                            val skippedNow = input.skip(audioPayloadOffset - skipped)
                            if (skippedNow <= 0) break
                            skipped += skippedNow
                        }
                    }
                    input.copyTo(out)
                }
                out.flush()
            }

            return replaceOriginal(audioFile, tempTaggedFile, minimumValidLength = id3TagBytes.size + 1)
        }

        fun buildId3v2Tag(
            title: String,
            artist: String,
            album: String?,
            artworkBytes: ByteArray?,
            lyrics: String? = null,
            year: String? = null,
        ): ByteArray {
            val framesOut = ByteArrayOutputStream()

            if (title.isNotBlank()) writeTextFrame(framesOut, FRAME_TITLE, title)
            if (artist.isNotBlank()) {
                writeTextFrame(framesOut, FRAME_ARTIST, artist)
                writeTextFrame(framesOut, FRAME_ALBUM_ARTIST, artist)
            }
            if (!album.isNullOrBlank()) writeTextFrame(framesOut, FRAME_ALBUM, album)
            if (!year.isNullOrBlank()) writeTextFrame(framesOut, "TYER", year)
            if (!lyrics.isNullOrBlank()) writeLyricsFrame(framesOut, lyrics)
            if (artworkBytes != null && artworkBytes.isNotEmpty()) writePictureFrame(framesOut, artworkBytes)

            val frameData = framesOut.toByteArray()
            val tagSize = frameData.size

            val headerOut = ByteArrayOutputStream(10 + tagSize)
            headerOut.write('I'.code)
            headerOut.write('D'.code)
            headerOut.write('3'.code)
            headerOut.write(0x03)
            headerOut.write(0x00)
            headerOut.write(0x00)
            headerOut.write((tagSize ushr 21) and 0x7F)
            headerOut.write((tagSize ushr 14) and 0x7F)
            headerOut.write((tagSize ushr 7) and 0x7F)
            headerOut.write(tagSize and 0x7F)
            headerOut.write(frameData)
            return headerOut.toByteArray()
        }

        private fun writeFrameHeader(
            out: ByteArrayOutputStream,
            frameId: String,
            payloadLength: Int,
        ) {
            out.write(frameId.toByteArray(StandardCharsets.ISO_8859_1))
            out.write((payloadLength ushr 24) and 0xFF)
            out.write((payloadLength ushr 16) and 0xFF)
            out.write((payloadLength ushr 8) and 0xFF)
            out.write(payloadLength and 0xFF)
            out.write(0x00)
            out.write(0x00)
        }

        private fun writeTextFrame(
            out: ByteArrayOutputStream,
            frameId: String,
            text: String,
        ) {
            val textBytes = utf16WithBom(text)
            writeFrameHeader(out, frameId, 1 + textBytes.size)
            out.write(0x01)
            out.write(textBytes)
        }

        private fun writeLyricsFrame(
            out: ByteArrayOutputStream,
            lyrics: String,
        ) {
            val lyricBytes = utf16WithBom(lyrics)
            val language = "eng".toByteArray(StandardCharsets.ISO_8859_1)
            writeFrameHeader(out, FRAME_LYRICS, 1 + 3 + 2 + lyricBytes.size)
            out.write(0x01)
            out.write(language)
            out.write(0x00)
            out.write(0x00)
            out.write(lyricBytes)
        }

        private fun writePictureFrame(
            out: ByteArrayOutputStream,
            imageBytes: ByteArray,
        ) {
            val mime = if (isPngBytes(imageBytes)) "image/png" else "image/jpeg"
            val mimeBytes = mime.toByteArray(StandardCharsets.ISO_8859_1)
            writeFrameHeader(out, FRAME_PICTURE, 1 + mimeBytes.size + 1 + 1 + 1 + imageBytes.size)
            out.write(0x00)
            out.write(mimeBytes)
            out.write(0x00)
            out.write(PIC_TYPE_COVER_FRONT.toInt())
            out.write(0x00)
            out.write(imageBytes)
        }

        private fun utf16WithBom(text: String): ByteArray {
            val out = ByteArrayOutputStream(2 + text.length * 2)
            out.write(0xFF)
            out.write(0xFE)
            text.forEach { ch ->
                val code = ch.code
                out.write(code and 0xFF)
                out.write((code ushr 8) and 0xFF)
            }
            return out.toByteArray()
        }

        internal fun parseVorbisComments(
            bytes: ByteArray,
            startOffset: Int,
        ): List<String> =
            try {
                var offset = startOffset
                if (offset < 0 || offset + 4 > bytes.size) {
                    emptyList()
                } else {
                    val vendorLength = readLe32(bytes, offset)
                    if (vendorLength < 0 || offset + 4L + vendorLength > bytes.size) {
                        emptyList()
                    } else {
                        offset += 4 + vendorLength
                        if (offset + 4 > bytes.size) {
                            emptyList()
                        } else {
                            val count = readLe32(bytes, offset)
                            offset += 4
                            if (count !in 0..10_000) {
                                emptyList()
                            } else {
                                buildList {
                                    repeat(count) {
                                        if (offset + 4 > bytes.size) return@buildList
                                        val length = readLe32(bytes, offset)
                                        offset += 4
                                        if (length < 0 || offset + length.toLong() > bytes.size) return@buildList
                                        add(String(bytes, offset, length, StandardCharsets.UTF_8))
                                        offset += length
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }

        private fun imageDimensions(bytes: ByteArray): Triple<Int, Int, Int> {
            if (isPngBytes(bytes) && bytes.size >= 24) {
                val width = readBeUInt32(bytes, 16).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                val height = readBeUInt32(bytes, 20).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                return Triple(width.coerceAtLeast(0), height.coerceAtLeast(0), 32)
            }
            if (bytes.size >= 10 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) {
                val startOfFrameMarkers = setOf(0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7, 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF)
                var offset = 2
                while (offset + 9 < bytes.size) {
                    if ((bytes[offset].toInt() and 0xFF) != 0xFF) {
                        offset++
                        continue
                    }
                    var markerOffset = offset + 1
                    while (markerOffset < bytes.size && (bytes[markerOffset].toInt() and 0xFF) == 0xFF) markerOffset++
                    if (markerOffset >= bytes.size) break
                    val marker = bytes[markerOffset].toInt() and 0xFF
                    if (marker == 0xD8 || marker == 0xD9 || marker == 0x01) {
                        offset = markerOffset + 1
                        continue
                    }
                    if (markerOffset + 2 >= bytes.size) break
                    val segmentLength = ((bytes[markerOffset + 1].toInt() and 0xFF) shl 8) or (bytes[markerOffset + 2].toInt() and 0xFF)
                    if (segmentLength < 2 || markerOffset + 1L + segmentLength > bytes.size) break
                    if (marker in startOfFrameMarkers && segmentLength >= 8) {
                        val precision = bytes[markerOffset + 3].toInt() and 0xFF
                        val height = ((bytes[markerOffset + 4].toInt() and 0xFF) shl 8) or (bytes[markerOffset + 5].toInt() and 0xFF)
                        val width = ((bytes[markerOffset + 6].toInt() and 0xFF) shl 8) or (bytes[markerOffset + 7].toInt() and 0xFF)
                        val components = bytes.getOrNull(markerOffset + 8)?.toInt()?.and(0xFF) ?: 3
                        return Triple(width, height, (precision * components).coerceAtLeast(1))
                    }
                    offset = markerOffset + 1 + segmentLength
                }
            }
            return Triple(0, 0, 0)
        }

        private fun replaceOriginal(
            target: File,
            tempFile: File,
            minimumValidLength: Int,
        ): Boolean {
            if (!tempFile.exists() || tempFile.length() < minimumValidLength || !target.exists()) {
                tempFile.delete()
                return false
            }

            val backup = File.createTempFile("untagged_", ".bak", target.parentFile)
            backup.delete()
            if (!target.renameTo(backup)) {
                tempFile.delete()
                return false
            }

            val replaced = tempFile.renameTo(target)
            if (replaced) {
                backup.delete()
                return true
            }

            target.delete()
            val restored = backup.renameTo(target)
            tempFile.delete()
            if (!restored) Timber.tag(TAG).e("Could not restore original audio file %s", target.name)
            return false
        }

        private fun detectExistingId3v2TagLength(file: File): Long {
            if (!file.exists() || file.length() < 10L) return 0L
            return try {
                FileInputStream(file).use { input ->
                    val header = ByteArray(10)
                    if (
                        input.read(header) == 10 &&
                        header[0] == 'I'.code.toByte() &&
                        header[1] == 'D'.code.toByte() &&
                        header[2] == '3'.code.toByte()
                    ) {
                        val size =
                            ((header[6].toInt() and 0x7F) shl 21) or
                                ((header[7].toInt() and 0x7F) shl 14) or
                                ((header[8].toInt() and 0x7F) shl 7) or
                                (header[9].toInt() and 0x7F)
                        (10 + size).toLong()
                    } else {
                        0L
                    }
                }
            } catch (_: Exception) {
                0L
            }
        }

        fun downloadArtworkBytes(artworkUrl: String): ByteArray? =
            try {
                val request =
                    Request
                        .Builder()
                        .url(artworkUrl)
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                        .build()
                okHttpClient.newCall(request).execute().use { res ->
                    if (!res.isSuccessful) return null
                    val body = res.body
                    if (body.contentLength() > MAX_ARTWORK_DOWNLOAD_BYTES) return null
                    val output = ByteArrayOutputStream(body.contentLength().coerceIn(0L, MAX_ARTWORK_DOWNLOAD_BYTES.toLong()).toInt())
                    body.byteStream().use { input ->
                        val buffer = ByteArray(32 * 1024)
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_ARTWORK_DOWNLOAD_BYTES) return null
                            output.write(buffer, 0, read)
                        }
                    }
                    output.toByteArray().takeIf { it.isNotEmpty() }
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w("Failed to download artwork for tagging: %s", e.message)
                null
            }

        private fun normalizedArtwork(bytes: ByteArray): ByteArray? {
            val isJpeg = bytes.size > 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()
            val isPng = isPngBytes(bytes)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val largestEdge = maxOf(bounds.outWidth, bounds.outHeight)
            if ((isJpeg || isPng) && bytes.size <= MAX_ARTWORK_BYTES && largestEdge in 1..MAX_ARTWORK_EDGE) {
                return bytes
            }

            return runCatching {
                var sampleSize = 1
                while (largestEdge > 0 && largestEdge / sampleSize > MAX_ARTWORK_EDGE * 2) {
                    sampleSize *= 2
                }
                val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return@runCatching null
                val scaled =
                    if (maxOf(decoded.width, decoded.height) > MAX_ARTWORK_EDGE) {
                        val scale = MAX_ARTWORK_EDGE.toFloat() / maxOf(decoded.width, decoded.height)
                        Bitmap.createScaledBitmap(
                            decoded,
                            (decoded.width * scale).toInt().coerceAtLeast(1),
                            (decoded.height * scale).toInt().coerceAtLeast(1),
                            true,
                        ).also { if (it !== decoded) decoded.recycle() }
                    } else {
                        decoded
                    }

                try {
                    for (quality in listOf(92, 86, 80, 74, 68)) {
                        val output = ByteArrayOutputStream()
                        if (scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)) {
                            val result = output.toByteArray()
                            if (result.isNotEmpty() && result.size <= MAX_ARTWORK_BYTES) return@runCatching result
                        }
                    }
                    null
                } finally {
                    scaled.recycle()
                }
            }.getOrNull()
        }

        private fun isPngBytes(bytes: ByteArray): Boolean =
            bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte()

        private fun writeLe32(
            out: ByteArrayOutputStream,
            value: Int,
        ) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 24) and 0xFF)
        }

        private fun writeBe32(
            out: ByteArrayOutputStream,
            value: Int,
        ) {
            out.write((value ushr 24) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write(value and 0xFF)
        }

        private fun readBeUInt32(
            bytes: ByteArray,
            offset: Int,
        ): Long =
            ((bytes[offset].toLong() and 0xFF) shl 24) or
                ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
                ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
                (bytes[offset + 3].toLong() and 0xFF)

        private fun readLe32(
            bytes: ByteArray,
            offset: Int,
        ): Int =
            (bytes[offset].toInt() and 0xFF) or
                ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 3].toInt() and 0xFF) shl 24)

        internal fun detectAudioContainerExtension(file: File): String? {
            if (!file.isFile || file.length() < 4L) return null
            if (detectContainerKind(file) == ContainerKind.FLAC) return "flac"
            return when (detectNonFlacContainer(file)) {
                "mp4" -> "m4a"
                "webm" -> "webm"
                "ogg" -> "ogg"
                else -> {
                    if (detectExistingId3v2TagLength(file) > 0L) return "mp3"
                    runCatching {
                        RandomAccessFile(file, "r").use { raf ->
                            val head = ByteArray(12)
                            val read = raf.read(head)
                            if (read >= 2 && head[0] == 0xFF.toByte() && (head[1].toInt() and 0xE0) == 0xE0) {
                                "mp3"
                            } else if (read >= 12 &&
                                head[0] == 'R'.code.toByte() && head[1] == 'I'.code.toByte() &&
                                head[2] == 'F'.code.toByte() && head[3] == 'F'.code.toByte()
                            ) {
                                "wav"
                            } else {
                                null
                            }
                        }
                    }.getOrNull()
                }
            }
        }

        private fun detectNonFlacContainer(file: File): String? =
            runCatching {
                if (!file.isFile || file.length() < 8L) return@runCatching null
                RandomAccessFile(file, "r").use { raf ->
                    val head = ByteArray(12)
                    val n = raf.read(head)
                    if (n < 4) return@use null
                    when {
                        n >= 8 && head[4] == 'f'.code.toByte() && head[5] == 't'.code.toByte() &&
                            head[6] == 'y'.code.toByte() && head[7] == 'p'.code.toByte() -> "mp4"
                        head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() &&
                            head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() -> "webm"
                        head[0] == 'O'.code.toByte() && head[1] == 'g'.code.toByte() &&
                            head[2] == 'g'.code.toByte() && head[3] == 'S'.code.toByte() -> "ogg"
                        else -> null
                    }
                }
            }.getOrNull()

        private fun buildCommentEntries(
            title: String,
            artist: String,
            album: String?,
            lyrics: String?,
            year: String?,
            trackNumber: Int?,
            discNumber: Int?,
        ): List<String> = buildList {
            if (title.isNotBlank()) add("TITLE=${title.trim()}")
            if (artist.isNotBlank()) {
                add("ARTIST=${artist.trim()}")
                add("ALBUMARTIST=${artist.trim()}")
            }
            album?.trim()?.takeIf { it.isNotEmpty() }?.let { add("ALBUM=$it") }
            year?.trim()?.takeIf { it.isNotEmpty() }?.let { add("DATE=$it") }
            trackNumber?.takeIf { it > 0 }?.let { add("TRACKNUMBER=$it") }
            discNumber?.takeIf { it > 0 }?.let { add("DISCNUMBER=$it") }
            lyrics?.trim()?.takeIf { it.isNotEmpty() }?.let { text ->
                if (Regex("\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?\\]").containsMatchIn(text)) {
                    add("SYNCEDLYRICS=$text")
                } else {
                    add("LYRICS=$text")
                }
            }
        }

        // ─────────────────────────── MP4 / M4A (iTunes ilst + stco/co64) ───────────────────────────

        internal fun embedIntoMp4(
            audioFile: File,
            title: String,
            artist: String,
            album: String?,
            artworkBytes: ByteArray?,
            lyrics: String?,
            year: String? = null,
            trackNumber: Int? = null,
            discNumber: Int? = null,
        ): Boolean {
            if (!audioFile.isFile || audioFile.length() < 16L) return false
            val fileLength = audioFile.length()
            data class TopBox(val type: String, val start: Long, val size: Long)
            val boxes = mutableListOf<TopBox>()
            RandomAccessFile(audioFile, "r").use { raf ->
                var pos = 0L
                val head = ByteArray(16)
                while (pos + 8L <= fileLength) {
                    raf.seek(pos)
                    if (raf.read(head, 0, 8) < 8) break
                    val size32 = readBeUInt32(head, 0)
                    val type = String(head, 4, 4, StandardCharsets.US_ASCII)
                    val boxSize = when (size32) {
                        0L -> fileLength - pos
                        1L -> {
                            if (raf.read(head, 8, 8) < 8) break
                            readBeInt64(head, 8)
                        }
                        else -> size32
                    }
                    if (boxSize < 8L || pos + boxSize > fileLength) return false
                    boxes += TopBox(type, pos, boxSize)
                    pos += boxSize
                }
            }
            val moovBox = boxes.firstOrNull { it.type == "moov" } ?: return false
            if (moovBox.size > 32L * 1024L * 1024L) return false
            val moovPayload = ByteArray(moovBox.size.toInt())
            RandomAccessFile(audioFile, "r").use { raf ->
                raf.seek(moovBox.start)
                raf.readFully(moovPayload)
            }

            val udtaAtom = buildMp4UdtaAtom(
                title = title,
                artist = artist,
                album = album,
                artworkBytes = artworkBytes,
                lyrics = lyrics,
                year = year,
                trackNumber = trackNumber,
                discNumber = discNumber,
            )

            val moovBody = ByteArrayOutputStream()
            var childPos = if (readBeUInt32(moovPayload, 0) == 1L) 16 else 8
            while (childPos + 8 <= moovPayload.size) {
                val cSize32 = readBeUInt32(moovPayload, childPos)
                val cType = String(moovPayload, childPos + 4, 4, StandardCharsets.US_ASCII)
                val cSize = if (cSize32 == 1L && childPos + 16 <= moovPayload.size) {
                    readBeInt64(moovPayload, childPos + 8).toInt()
                } else {
                    cSize32.toInt()
                }
                if (cSize < 8 || childPos + cSize > moovPayload.size) break
                if (cType != "udta") {
                    moovBody.write(moovPayload, childPos, cSize)
                }
                childPos += cSize
            }
            moovBody.write(udtaAtom)
            val updatedMoovRaw = wrapMp4Atom("moov", moovBody.toByteArray())
            val delta = updatedMoovRaw.size.toLong() - moovBox.size
            val moovEnd = moovBox.start + moovBox.size
            val finalMoov = if (delta != 0L && boxes.any { it.start >= moovEnd }) {
                shiftMp4ChunkOffsets(updatedMoovRaw, threshold = moovEnd, delta = delta)
            } else {
                updatedMoovRaw
            }

            val tempFile = File(audioFile.parentFile, "${audioFile.name}.mp4tag.tmp")
            runCatching { tempFile.delete() }
            try {
                RandomAccessFile(audioFile, "r").use { raf ->
                    FileOutputStream(tempFile).buffered().use { out ->
                        val buf = ByteArray(64 * 1024)
                        for (box in boxes) {
                            if (box === moovBox) {
                                out.write(finalMoov)
                            } else {
                                raf.seek(box.start)
                                var remaining = box.size
                                while (remaining > 0L) {
                                    val chunk = raf.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                                    if (chunk <= 0) break
                                    out.write(buf, 0, chunk)
                                    remaining -= chunk
                                }
                            }
                        }
                        out.flush()
                    }
                }
            } catch (_: Exception) {
                tempFile.delete()
                return false
            }

            if (!replaceOriginal(audioFile, tempFile, minimumValidLength = 32)) return false
            if (delta != 0L && Fmp4IndexBuilder.isFragmentedMp4(audioFile)) {
                runCatching { Fmp4IndexBuilder.finalizeFmp4(audioFile) }
            }
            return true
        }

        private fun buildMp4UdtaAtom(
            title: String,
            artist: String,
            album: String?,
            artworkBytes: ByteArray?,
            lyrics: String?,
            year: String?,
            trackNumber: Int?,
            discNumber: Int?,
        ): ByteArray {
            val ilstOut = ByteArrayOutputStream()
            fun writeTextAtom(type: String, value: String?) {
                val clean = value?.trim()?.takeIf { it.isNotEmpty() } ?: return
                val textBytes = clean.toByteArray(StandardCharsets.UTF_8)
                val dataBody = ByteArrayOutputStream().apply {
                    writeBe32(this, 1) // UTF-8
                    writeBe32(this, 0)
                    write(textBytes)
                }.toByteArray()
                val dataAtom = wrapMp4Atom("data", dataBody)
                ilstOut.write(wrapMp4Atom(type, dataAtom))
            }

            writeTextAtom("\u00A9nam", title)
            writeTextAtom("\u00A9ART", artist)
            writeTextAtom("aART", artist)
            writeTextAtom("\u00A9alb", album)
            writeTextAtom("\u00A9day", year)
            writeTextAtom("\u00A9lyr", lyrics)

            trackNumber?.takeIf { it > 0 }?.let { track ->
                val dataBody = ByteArrayOutputStream().apply {
                    writeBe32(this, 0)
                    writeBe32(this, 0)
                    write(byteArrayOf(0, 0, ((track ushr 8) and 0xFF).toByte(), (track and 0xFF).toByte(), 0, 0, 0, 0))
                }.toByteArray()
                ilstOut.write(wrapMp4Atom("trkn", wrapMp4Atom("data", dataBody)))
            }

            discNumber?.takeIf { it > 0 }?.let { disc ->
                val dataBody = ByteArrayOutputStream().apply {
                    writeBe32(this, 0)
                    writeBe32(this, 0)
                    write(byteArrayOf(0, 0, ((disc ushr 8) and 0xFF).toByte(), (disc and 0xFF).toByte(), 0, 0))
                }.toByteArray()
                ilstOut.write(wrapMp4Atom("disk", wrapMp4Atom("data", dataBody)))
            }

            artworkBytes?.let { img ->
                val imgType = if (isPngBytes(img)) 14 else 13
                val dataBody = ByteArrayOutputStream().apply {
                    writeBe32(this, imgType)
                    writeBe32(this, 0)
                    write(img)
                }.toByteArray()
                ilstOut.write(wrapMp4Atom("covr", wrapMp4Atom("data", dataBody)))
            }

            val hdlrBody = ByteArray(25).apply {
                this[8] = 'm'.code.toByte()
                this[9] = 'd'.code.toByte()
                this[10] = 'i'.code.toByte()
                this[11] = 'r'.code.toByte()
                this[12] = 'a'.code.toByte()
                this[13] = 'p'.code.toByte()
                this[14] = 'p'.code.toByte()
                this[15] = 'l'.code.toByte()
            }
            val metaBody = ByteArrayOutputStream().apply {
                writeBe32(this, 0) // FullBox version+flags
                write(wrapMp4Atom("hdlr", hdlrBody))
                write(wrapMp4Atom("ilst", ilstOut.toByteArray()))
            }.toByteArray()
            return wrapMp4Atom("udta", wrapMp4Atom("meta", metaBody))
        }

        private fun wrapMp4Atom(type: String, body: ByteArray): ByteArray {
            val out = ByteArrayOutputStream(8 + body.size)
            writeBe32(out, 8 + body.size)
            val typeBytes = type.toByteArray(StandardCharsets.ISO_8859_1)
            out.write(typeBytes, 0, minOf(4, typeBytes.size))
            out.write(body)
            return out.toByteArray()
        }

        private fun shiftMp4ChunkOffsets(moovBytes: ByteArray, threshold: Long, delta: Long): ByteArray {
            val out = moovBytes.copyOf()
            fun scan(start: Int, end: Int, depth: Int) {
                if (depth > 8) return
                var pos = start
                while (pos + 8 <= end) {
                    val size32 = readBeUInt32(out, pos)
                    val type = String(out, pos + 4, 4, StandardCharsets.US_ASCII)
                    val size = size32.toInt()
                    if (size < 8 || pos + size > end) break
                    val boxEnd = pos + size
                    when (type) {
                        "moov", "trak", "mdia", "minf", "stbl" -> scan(pos + 8, boxEnd, depth + 1)
                        "stco" -> if (size >= 16) {
                            val count = readBeUInt32(out, pos + 12).toInt().coerceAtMost((size - 16) / 4)
                            for (i in 0 until count) {
                                val offPos = pos + 16 + i * 4
                                val oldOff = readBeUInt32(out, offPos)
                                if (oldOff >= threshold) {
                                    writeBe32ToArray(out, offPos, (oldOff + delta).coerceAtLeast(0L).toInt())
                                }
                            }
                        }
                        "co64" -> if (size >= 16) {
                            val count = readBeUInt32(out, pos + 12).toInt().coerceAtMost((size - 16) / 8)
                            for (i in 0 until count) {
                                val offPos = pos + 16 + i * 8
                                val oldOff = readBeInt64(out, offPos)
                                if (oldOff >= threshold) {
                                    writeBe64ToArray(out, offPos, (oldOff + delta).coerceAtLeast(0L))
                                }
                            }
                        }
                    }
                    pos = boxEnd
                }
            }
            scan(8, out.size, 0)
            return out
        }

        // ─────────────────────────── Ogg Opus / Vorbis (OpusTags / VorbisComment) ───────────────────────────

        internal fun embedIntoOgg(
            audioFile: File,
            title: String,
            artist: String,
            album: String?,
            artworkBytes: ByteArray?,
            lyrics: String?,
            year: String? = null,
            trackNumber: Int? = null,
            discNumber: Int? = null,
        ): Boolean {
            if (!audioFile.isFile || audioFile.length() < 32L) return false
            val bytes = runCatching { audioFile.readBytes() }.getOrNull() ?: return false
            data class OggPage(
                val start: Int,
                val end: Int,
                val headerType: Int,
                val serial: Int,
                val packetPayload: ByteArray,
            )
            val pages = mutableListOf<OggPage>()
            var pos = 0
            while (pos + 27 <= bytes.size) {
                if (bytes[pos] != 'O'.code.toByte() || bytes[pos + 1] != 'g'.code.toByte() ||
                    bytes[pos + 2] != 'g'.code.toByte() || bytes[pos + 3] != 'S'.code.toByte()
                ) {
                    return false
                }
                val segCount = bytes[pos + 26].toInt() and 0xFF
                val segTableStart = pos + 27
                val payloadStart = segTableStart + segCount
                if (payloadStart > bytes.size) return false
                var payloadLen = 0
                for (i in 0 until segCount) {
                    payloadLen += bytes[segTableStart + i].toInt() and 0xFF
                }
                val pageEnd = payloadStart + payloadLen
                if (pageEnd > bytes.size) return false
                pages += OggPage(
                    start = pos,
                    end = pageEnd,
                    headerType = bytes[pos + 5].toInt() and 0xFF,
                    serial = readLe32(bytes, pos + 14),
                    packetPayload = bytes.copyOfRange(payloadStart, pageEnd),
                )
                pos = pageEnd
            }
            if (pages.size < 2) return false

            val bosPayload = pages[0].packetPayload
            val isOpus = bosPayload.size >= 8 && String(bosPayload, 0, 8, StandardCharsets.US_ASCII) == "OpusHead"
            val isVorbis = bosPayload.size >= 7 && bosPayload[0] == 0x01.toByte() &&
                String(bosPayload, 1, 6, StandardCharsets.US_ASCII) == "vorbis"
            if (!isOpus && !isVorbis) return false

            val serial = pages[0].serial
            // Locate end of comment packet pages (granule == 0 for header pages in Opus/Vorbis, until complete packet boundary)
            var commentEndIndex = 1
            while (commentEndIndex < pages.size - 1) {
                val segCount = bytes[pages[commentEndIndex].start + 26].toInt() and 0xFF
                val lastSeg = if (segCount > 0) bytes[pages[commentEndIndex].start + 27 + segCount - 1].toInt() and 0xFF else 0
                if (lastSeg < 255) break
                commentEndIndex++
            }

            val comments = buildCommentEntries(title, artist, album, lyrics, year, trackNumber, discNumber).toMutableList()
            artworkBytes?.let { img ->
                val picBlock = buildFlacPictureBody(img)
                comments += "METADATA_BLOCK_PICTURE=${encodeBase64(picBlock)}"
            }
            val commentBody = buildVorbisCommentBody(comments)
            val commentPacket = ByteArrayOutputStream().apply {
                if (isOpus) {
                    write("OpusTags".toByteArray(StandardCharsets.US_ASCII))
                    write(commentBody)
                } else {
                    write(byteArrayOf(0x03, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte()))
                    write(commentBody)
                    write(0x01) // Vorbis framing bit
                }
            }.toByteArray()

            val tempFile = File(audioFile.parentFile, "${audioFile.name}.oggtag.tmp")
            runCatching { tempFile.delete() }
            try {
                FileOutputStream(tempFile).buffered().use { out ->
                    // Page 0 untouched
                    out.write(bytes, pages[0].start, pages[0].end - pages[0].start)
                    var seq = 1
                    // Emit commentPacket split into 60 KB Ogg pages if needed (rarely > 1 page unless large cover)
                    var offset = 0
                    var continued = false
                    while (offset < commentPacket.size) {
                        val remaining = commentPacket.size - offset
                        val maxPagePayload = 255 * 255
                        val chunkLen = minOf(remaining, maxPagePayload)
                        val chunk = commentPacket.copyOfRange(offset, offset + chunkLen)
                        val headerType = if (continued) 0x01 else 0x00
                        val page = buildOggPage(
                            headerType = headerType,
                            granulePosition = 0L,
                            serialNumber = serial,
                            sequenceNumber = seq++,
                            payload = chunk,
                            packetTerminated = (offset + chunkLen == commentPacket.size),
                        )
                        out.write(page)
                        offset += chunkLen
                        continued = true
                    }
                    // Copy remaining pages with updated sequence numbers and CRCs
                    for (i in (commentEndIndex + 1) until pages.size) {
                        val p = pages[i]
                        val copy = bytes.copyOfRange(p.start, p.end)
                        writeLe32ToArray(copy, 18, seq++)
                        writeLe32ToArray(copy, 22, 0)
                        writeLe32ToArray(copy, 22, computeOggCrc(copy))
                        out.write(copy)
                    }
                    out.flush()
                }
            } catch (_: Exception) {
                tempFile.delete()
                return false
            }

            return replaceOriginal(audioFile, tempFile, minimumValidLength = 32)
        }

        private fun buildOggPage(
            headerType: Int,
            granulePosition: Long,
            serialNumber: Int,
            sequenceNumber: Int,
            payload: ByteArray,
            packetTerminated: Boolean,
        ): ByteArray {
            val segments = mutableListOf<Int>()
            var rem = payload.size
            while (rem >= 255) {
                segments += 255
                rem -= 255
            }
            if (packetTerminated || rem > 0 || segments.isEmpty()) {
                segments += rem
            }
            val headerSize = 27 + segments.size
            val page = ByteArray(headerSize + payload.size)
            page[0] = 'O'.code.toByte()
            page[1] = 'g'.code.toByte()
            page[2] = 'g'.code.toByte()
            page[3] = 'S'.code.toByte()
            page[4] = 0
            page[5] = headerType.toByte()
            var g = granulePosition
            for (i in 0 until 8) {
                page[6 + i] = (g and 0xFFL).toByte()
                g = g ushr 8
            }
            writeLe32ToArray(page, 14, serialNumber)
            writeLe32ToArray(page, 18, sequenceNumber)
            writeLe32ToArray(page, 22, 0)
            page[26] = segments.size.toByte()
            segments.forEachIndexed { idx, s -> page[27 + idx] = s.toByte() }
            System.arraycopy(payload, 0, page, headerSize, payload.size)
            writeLe32ToArray(page, 22, computeOggCrc(page))
            return page
        }

        private fun computeOggCrc(data: ByteArray): Int {
            var crc = 0
            for (b in data) {
                crc = (crc shl 8) xor OGG_CRC_TABLE[((crc ushr 24) xor (b.toInt() and 0xFF)) and 0xFF]
            }
            return crc
        }

        // ─────────────────────────── WebM / Matroska (EBML Tags + Attachments) ───────────────────────────

        internal fun embedIntoWebm(
            audioFile: File,
            title: String,
            artist: String,
            album: String?,
            artworkBytes: ByteArray?,
            lyrics: String?,
            year: String? = null,
            trackNumber: Int? = null,
            discNumber: Int? = null,
        ): Boolean {
            if (!audioFile.isFile || audioFile.length() < 32L) return false
            val simpleTags = ByteArrayOutputStream()
            fun appendSimpleTag(name: String, value: String?) {
                val clean = value?.trim()?.takeIf { it.isNotEmpty() } ?: return
                val body = ByteArrayOutputStream().apply {
                    writeEbmlElement(this, byteArrayOf(0x45, 0xA3.toByte()), name.toByteArray(StandardCharsets.UTF_8))
                    writeEbmlElement(this, byteArrayOf(0x44, 0x87.toByte()), clean.toByteArray(StandardCharsets.UTF_8))
                }.toByteArray()
                writeEbmlElement(simpleTags, byteArrayOf(0x67, 0xC8.toByte()), body)
            }

            appendSimpleTag("TITLE", title)
            appendSimpleTag("ARTIST", artist)
            appendSimpleTag("ALBUM", album)
            appendSimpleTag("DATE_RELEASED", year)
            trackNumber?.takeIf { it > 0 }?.let { appendSimpleTag("PART_NUMBER", it.toString()) }
            discNumber?.takeIf { it > 0 }?.let { appendSimpleTag("DISC_NUMBER", it.toString()) }
            lyrics?.trim()?.takeIf { it.isNotEmpty() }?.let { text ->
                if (Regex("\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?\\]").containsMatchIn(text)) {
                    appendSimpleTag("SYNCEDLYRICS", text)
                } else {
                    appendSimpleTag("LYRICS", text)
                }
            }

            val tagContainer = ByteArrayOutputStream().apply {
                writeEbmlElement(this, byteArrayOf(0x63, 0xC0.toByte()), byteArrayOf(0x68, 0xCA.toByte(), 0x81.toByte(), 50)) // Targets = 50
                write(simpleTags.toByteArray())
            }.toByteArray()
            val tagsBox = ByteArrayOutputStream().apply {
                val tagEl = ByteArrayOutputStream().apply {
                    writeEbmlElement(this, byteArrayOf(0x73, 0x73), tagContainer)
                }.toByteArray()
                writeEbmlElement(this, byteArrayOf(0x12, 0x54, 0xC3.toByte(), 0x67), tagEl)
            }.toByteArray()

            val attachmentsBox = artworkBytes?.let { img ->
                val isPng = isPngBytes(img)
                val attachedFileBody = ByteArrayOutputStream().apply {
                    writeEbmlElement(this, byteArrayOf(0x46, 0x6E), (if (isPng) "cover.png" else "cover.jpg").toByteArray(StandardCharsets.UTF_8))
                    writeEbmlElement(this, byteArrayOf(0x46, 0x60), (if (isPng) "image/png" else "image/jpeg").toByteArray(StandardCharsets.US_ASCII))
                    writeEbmlElement(this, byteArrayOf(0x46, 0x5C), img)
                    writeEbmlElement(this, byteArrayOf(0x46, 0xAE.toByte()), byteArrayOf(1))
                }.toByteArray()
                val attachmentsBody = ByteArrayOutputStream().apply {
                    writeEbmlElement(this, byteArrayOf(0x61, 0xA7.toByte()), attachedFileBody)
                }.toByteArray()
                ByteArrayOutputStream().apply {
                    writeEbmlElement(this, byteArrayOf(0x19, 0x41, 0xA4.toByte(), 0x69), attachmentsBody)
                }.toByteArray()
            } ?: ByteArray(0)

            val appended = tagsBox + attachmentsBox
            val tempFile = File(audioFile.parentFile, "${audioFile.name}.webmtag.tmp")
            runCatching { tempFile.delete() }
            try {
                RandomAccessFile(audioFile, "r").use { raf ->
                    // Locate Segment box (0x18 0x53 0x80 0x67) and patch 8-byte VINT size if finite 8-byte size, or keep unknown size
                    val probe = ByteArray(minOf(4096L, raf.length()).toInt())
                    raf.readFully(probe)
                    val segId = byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67)
                    var segIdx = -1
                    for (i in 0..(probe.size - 4)) {
                        if (probe[i] == segId[0] && probe[i + 1] == segId[1] && probe[i + 2] == segId[2] && probe[i + 3] == segId[3]) {
                            segIdx = i
                            break
                        }
                    }
                    if (segIdx < 0 || segIdx + 5 > probe.size) return false
                    val sizeFirst = probe[segIdx + 4].toInt() and 0xFF
                    var vintLen = 1
                    var mask = 0x80
                    while (vintLen <= 8 && (sizeFirst and mask) == 0) {
                        mask = mask ushr 1
                        vintLen++
                    }
                    val origSizeOffset = segIdx + 4
                    val origDataStart = origSizeOffset + vintLen
                    var isUnknownSize = true
                    if (vintLen <= 8 && origDataStart <= probe.size) {
                        var valAccum = (sizeFirst and (mask - 1)).toLong()
                        var allOnes = (sizeFirst and (mask - 1)) == (mask - 1)
                        for (j in 1 until vintLen) {
                            val b = probe[origSizeOffset + j].toInt() and 0xFF
                            valAccum = (valAccum shl 8) or b.toLong()
                            if (b != 0xFF) allOnes = false
                        }
                        isUnknownSize = allOnes
                        if (!isUnknownSize) {
                            val newSegPayloadSize = (raf.length() - origDataStart) + appended.size
                            FileInputStream(audioFile).use { input ->
                                FileOutputStream(tempFile).buffered().use { out ->
                                    val prefix = ByteArray(origSizeOffset)
                                    input.read(prefix)
                                    out.write(prefix)
                                    // Skip old size bytes and emit 8-byte EBML VINT size
                                    input.skip(vintLen.toLong())
                                    val sizeBytes = ByteArray(8)
                                    sizeBytes[0] = (0x01 or ((newSegPayloadSize ushr 56).toInt() and 0x00)).toByte()
                                    for (bIdx in 1 until 8) {
                                        sizeBytes[bIdx] = ((newSegPayloadSize ushr ((7 - bIdx) * 8)) and 0xFFL).toByte()
                                    }
                                    out.write(sizeBytes)
                                    input.copyTo(out)
                                    out.write(appended)
                                    out.flush()
                                }
                            }
                            return replaceOriginal(audioFile, tempFile, minimumValidLength = 32)
                        }
                    }
                    // Unknown segment size: safe direct append
                    FileInputStream(audioFile).use { input ->
                        FileOutputStream(tempFile).buffered().use { out ->
                            input.copyTo(out)
                            out.write(appended)
                            out.flush()
                        }
                    }
                }
            } catch (_: Exception) {
                tempFile.delete()
                return false
            }
            return replaceOriginal(audioFile, tempFile, minimumValidLength = 32)
        }

        private fun writeEbmlElement(out: ByteArrayOutputStream, id: ByteArray, body: ByteArray) {
            out.write(id)
            val len = body.size
            when {
                len < 0x7F -> out.write(0x80 or len)
                len < 0x3FFF -> {
                    out.write(0x40 or (len ushr 8))
                    out.write(len and 0xFF)
                }
                len < 0x1FFFFF -> {
                    out.write(0x20 or (len ushr 16))
                    out.write((len ushr 8) and 0xFF)
                    out.write(len and 0xFF)
                }
                else -> {
                    out.write(0x10 or (len ushr 24))
                    out.write((len ushr 16) and 0xFF)
                    out.write((len ushr 8) and 0xFF)
                    out.write(len and 0xFF)
                }
            }
            out.write(body)
        }

        private fun readBeInt64(bytes: ByteArray, offset: Int): Long {
            var v = 0L
            for (i in 0 until 8) {
                v = (v shl 8) or (bytes[offset + i].toLong() and 0xFFL)
            }
            return v
        }

        private fun writeBe32ToArray(out: ByteArray, offset: Int, value: Int) {
            out[offset] = ((value ushr 24) and 0xFF).toByte()
            out[offset + 1] = ((value ushr 16) and 0xFF).toByte()
            out[offset + 2] = ((value ushr 8) and 0xFF).toByte()
            out[offset + 3] = (value and 0xFF).toByte()
        }

        private fun writeBe64ToArray(out: ByteArray, offset: Int, value: Long) {
            for (i in 0 until 8) {
                out[offset + i] = ((value ushr ((7 - i) * 8)) and 0xFFL).toByte()
            }
        }

        private fun writeLe32ToArray(out: ByteArray, offset: Int, value: Int) {
            out[offset] = (value and 0xFF).toByte()
            out[offset + 1] = ((value ushr 8) and 0xFF).toByte()
            out[offset + 2] = ((value ushr 16) and 0xFF).toByte()
            out[offset + 3] = ((value ushr 24) and 0xFF).toByte()
        }

        private fun encodeBase64(data: ByteArray): String {
            val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            val out = StringBuilder(((data.size + 2) / 3) * 4)
            var i = 0
            while (i < data.size) {
                val b0 = data[i].toInt() and 0xFF
                val has1 = i + 1 < data.size
                val has2 = i + 2 < data.size
                val b1 = if (has1) data[i + 1].toInt() and 0xFF else 0
                val b2 = if (has2) data[i + 2].toInt() and 0xFF else 0
                val triple = (b0 shl 16) or (b1 shl 8) or b2
                out.append(table[(triple ushr 18) and 0x3F])
                out.append(table[(triple ushr 12) and 0x3F])
                out.append(if (has1) table[(triple ushr 6) and 0x3F] else '=')
                out.append(if (has2) table[triple and 0x3F] else '=')
                i += 3
            }
            return out.toString()
        }

        companion object {
            private const val TAG = "AudioTagWriter"
            private const val FRAME_TITLE = "TIT2"
            private const val FRAME_ARTIST = "TPE1"
            private const val FRAME_ALBUM_ARTIST = "TPE2"
            private const val FRAME_ALBUM = "TALB"
            private const val FRAME_LYRICS = "USLT"
            private const val FRAME_PICTURE = "APIC"
            private const val PIC_TYPE_COVER_FRONT: Byte = 0x03

            private const val FLAC_TYPE_VORBIS_COMMENT = 4
            private const val FLAC_TYPE_PICTURE = 6
            private const val FLAC_MAGIC = "fLaC"

            private const val MAX_ARTWORK_BYTES = 2 * 1024 * 1024
            private const val MAX_ARTWORK_DOWNLOAD_BYTES = 12 * 1024 * 1024
            private const val MAX_ARTWORK_EDGE = 1600

            private val OGG_CRC_TABLE = IntArray(256) { index ->
                var remainder = index shl 24
                repeat(8) {
                    remainder = if ((remainder and Int.MIN_VALUE) != 0) {
                        (remainder shl 1) xor 0x04C11DB7
                    } else {
                        remainder shl 1
                    }
                }
                remainder
            }
        }
    }
