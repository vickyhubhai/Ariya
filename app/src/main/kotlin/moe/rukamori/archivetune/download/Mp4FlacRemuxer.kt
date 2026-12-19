/*
 * Ariya (2026) | by Vicky
 * LastWave-Native (GPL-3.0) Mp4FlacRemuxer port
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.download

import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile

/**
 * Losslessly lifts FLAC frames out of an ISO-BMFF (fMP4) container into a native `.flac` stream.
 *
 * DASH lossless streams often wrap FLAC frames inside `ftyp | moov(stsd/fLaC/dfLa) | moof | mdat`.
 * Saving those bytes directly produces an unplayable `.flac` file. This remuxer extracts the
 * `dfLa` FLAC metadata blocks and writes raw frames from each `mdat` box without re-encoding.
 */
internal object Mp4FlacRemuxer {
    private const val TAG = "Mp4FlacRemuxer"
    private const val COPY_BUFFER = 64 * 1024
    private const val FLAC_MAGIC = "fLaC"
    private const val STREAMINFO_TYPE = 0
    private const val STREAMINFO_LENGTH = 34
    private const val LAST_METADATA_BLOCK_FLAG = 0x80
    private const val MAX_MOOV_BYTES = 8 * 1024 * 1024

    fun isMp4Flac(input: File): Boolean = readMoov(input)?.let(::findMetadataBlocks) != null

    fun remux(input: File, output: File): Boolean {
        if (!input.isFile || input.length() <= 0L || input == output) return false
        if (output.exists() && output.length() > 0L) return false
        val length = input.length()
        return try {
            val layout = RandomAccessFile(input, "r").use { raf -> readLayout(raf, length) }
            val metadataBlocks = layout.moov?.let(::findMetadataBlocks) ?: return false
            if (layout.mdatRanges.isEmpty()) return false
            fillTotalSamples(metadataBlocks, input, layout.moov)
            output.parentFile?.let { parent ->
                if (!parent.exists() && !parent.mkdirs()) return false
            }
            RandomAccessFile(input, "r").use { raf ->
                FileOutputStream(output).buffered(COPY_BUFFER).use { out ->
                    out.write(FLAC_MAGIC.toByteArray(Charsets.US_ASCII))
                    out.write(metadataBlocks)
                    for ((offset, size) in layout.mdatRanges) {
                        raf.seek(offset)
                        copyExactly(raf, out, size)
                    }
                }
            }
            if (output.length() <= 0L) {
                runCatching { output.delete() }
                return false
            }
            true
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "FLAC remux failed: %s", t.message)
            runCatching { output.delete() }
            false
        }
    }

    private fun fillTotalSamples(blocks: ByteArray, input: File, moov: ByteArray) {
        if (blocks.size < 4 + STREAMINFO_LENGTH) return
        fun b(i: Int) = blocks[4 + i].toLong() and 0xFF
        val current = ((b(13) and 0x0F) shl 32) or (b(14) shl 24) or (b(15) shl 16) or (b(16) shl 8) or b(17)
        if (current != 0L) return
        val sampleRate = (b(10) shl 12) or (b(11) shl 4) or (b(12) shr 4)
        if (sampleRate <= 0L) return
        val total = estimateTotalSamples(input, moov, sampleRate).takeIf { it in 1 until (1L shl 36) } ?: return
        blocks[4 + 13] = ((b(13) and 0xF0) or (total shr 32)).toByte()
        for (i in 0..3) blocks[4 + 14 + i] = (total shr (24 - 8 * i)).toByte()
    }

    private fun estimateTotalSamples(input: File, moov: ByteArray, sampleRate: Long): Long = runCatching {
        val (timescale, mdhdDuration) = parseMdhdTiming(moov)
        if (timescale <= 0L) return@runCatching 0L

        var firstFragTime: Long? = null
        var lastFragEnd = 0L
        RandomAccessFile(input, "r").use { raf ->
            val length = raf.length()
            val header = ByteArray(16)
            var pos = 0L
            while (pos + 8 <= length) {
                raf.seek(pos)
                if (raf.read(header, 0, 8) < 8) break
                val size32 = be32(header, 0)
                val type = String(header, 4, 4, Charsets.US_ASCII)
                var headerSize = 8L
                var boxSize = size32.toLong() and 0xFFFF_FFFFL
                if (size32 == 1) {
                    if (raf.read(header, 8, 8) < 8) break
                    boxSize = be64(header, 8)
                    headerSize = 16L
                } else if (size32 == 0) {
                    boxSize = length - pos
                }
                if (boxSize < headerSize) break
                val payloadStart = pos + headerSize
                val payloadSize = boxSize - headerSize
                if (payloadSize < 0L || payloadStart + payloadSize > length) break
                if (type == "moof") {
                    val (fragTime, fragDuration) = parseMoofTiming(raf, payloadStart, payloadSize, lastFragEnd)
                    if (firstFragTime == null) firstFragTime = fragTime
                    lastFragEnd = fragTime + fragDuration
                }
                pos += boxSize
            }
        }
        val ticks = ((lastFragEnd - (firstFragTime ?: 0L)).takeIf { it > 0L } ?: mdhdDuration)
        if (ticks <= 0L) 0L else (ticks * sampleRate) / timescale
    }.getOrDefault(0L)

    private fun parseMdhdTiming(moov: ByteArray): Pair<Long, Long> {
        val mdhdIndex = indexOfAscii(moov, "mdhd", 0)
        if (mdhdIndex < 4) return 0L to 0L
        val payloadStart = mdhdIndex + 4
        if (payloadStart + 4 > moov.size) return 0L to 0L
        val version = moov[payloadStart].toInt() and 0xFF
        return if (version == 1 && payloadStart + 32 <= moov.size) {
            val scale = be32(moov, payloadStart + 20).toLong() and 0xFFFF_FFFFL
            val dur = be64(moov, payloadStart + 24)
            scale to dur
        } else if (version == 0 && payloadStart + 20 <= moov.size) {
            val scale = be32(moov, payloadStart + 12).toLong() and 0xFFFF_FFFFL
            val dur = be32(moov, payloadStart + 16).toLong() and 0xFFFF_FFFFL
            scale to dur
        } else {
            0L to 0L
        }
    }

    private fun parseMoofTiming(
        raf: RandomAccessFile,
        payloadStart: Long,
        payloadSize: Long,
        fallbackTime: Long,
    ): Pair<Long, Long> {
        val moofBytes = ByteArray(minOf(payloadSize, 512L * 1024L).toInt())
        raf.seek(payloadStart)
        raf.readFully(moofBytes)

        var fragTime = fallbackTime
        var fragDuration = 0L
        var pos = 0
        while (pos + 8 <= moofBytes.size) {
            val boxSize = be32(moofBytes, pos).toLong() and 0xFFFF_FFFFL
            val type = String(moofBytes, pos + 4, 4, Charsets.US_ASCII)
            if (boxSize < 8 || pos + boxSize > moofBytes.size) break
            if (type == "traf") {
                var trafPos = pos + 8
                val trafEnd = pos + boxSize.toInt()
                var defaultSampleDuration = 0L
                while (trafPos + 8 <= trafEnd) {
                    val subSize = be32(moofBytes, trafPos).toLong() and 0xFFFF_FFFFL
                    val subType = String(moofBytes, trafPos + 4, 4, Charsets.US_ASCII)
                    if (subSize < 8 || trafPos + subSize > trafEnd) break
                    val subPayload = trafPos + 8
                    val subLen = (subSize - 8).toInt()
                    when (subType) {
                        "tfhd" -> if (subLen >= 8) {
                            val flags = ((moofBytes[subPayload + 1].toInt() and 0xFF) shl 16) or
                                ((moofBytes[subPayload + 2].toInt() and 0xFF) shl 8) or
                                (moofBytes[subPayload + 3].toInt() and 0xFF)
                            var cursor = subPayload + 8
                            if ((flags and 0x000001) != 0 && cursor + 8 <= trafEnd) cursor += 8
                            if ((flags and 0x000002) != 0 && cursor + 4 <= trafEnd) cursor += 4
                            if ((flags and 0x000008) != 0 && cursor + 4 <= trafEnd) {
                                defaultSampleDuration = be32(moofBytes, cursor).toLong() and 0xFFFF_FFFFL
                            }
                        }
                        "tfdt" -> if (subLen >= 4) {
                            val version = moofBytes[subPayload].toInt() and 0xFF
                            if (version == 1 && subLen >= 12) {
                                fragTime = be64(moofBytes, subPayload + 4)
                            } else if (version == 0 && subLen >= 8) {
                                fragTime = be32(moofBytes, subPayload + 4).toLong() and 0xFFFF_FFFFL
                            }
                        }
                        "trun" -> if (subLen >= 8) {
                            val flags = ((moofBytes[subPayload + 1].toInt() and 0xFF) shl 16) or
                                ((moofBytes[subPayload + 2].toInt() and 0xFF) shl 8) or
                                (moofBytes[subPayload + 3].toInt() and 0xFF)
                            val sampleCount = be32(moofBytes, subPayload + 4).toLong() and 0xFFFF_FFFFL
                            var cursor = subPayload + 8
                            if ((flags and 0x000001) != 0) cursor += 4
                            if ((flags and 0x000004) != 0) cursor += 4
                            val hasDur = (flags and 0x000100) != 0
                            val hasSize = (flags and 0x000200) != 0
                            val hasFlags = (flags and 0x000400) != 0
                            val hasCto = (flags and 0x000800) != 0
                            val entrySize = (if (hasDur) 4 else 0) + (if (hasSize) 4 else 0) +
                                (if (hasFlags) 4 else 0) + (if (hasCto) 4 else 0)
                            if (hasDur && entrySize > 0) {
                                var sum = 0L
                                for (i in 0 until sampleCount.toInt().coerceAtMost(100_000)) {
                                    if (cursor + 4 > trafEnd) break
                                    sum += be32(moofBytes, cursor).toLong() and 0xFFFF_FFFFL
                                    cursor += entrySize
                                }
                                fragDuration += sum
                            } else if (defaultSampleDuration > 0L) {
                                fragDuration += sampleCount * defaultSampleDuration
                            }
                        }
                    }
                    trafPos += subSize.toInt()
                }
            }
            pos += boxSize.toInt()
        }
        return fragTime to fragDuration
    }

    private fun readMoov(input: File): ByteArray? {
        if (!input.isFile || input.length() <= 0L) return null
        return runCatching {
            RandomAccessFile(input, "r").use { raf -> readLayout(raf, input.length()).moov }
        }.getOrNull()
    }

    private class Layout(
        val moov: ByteArray?,
        val mdatRanges: List<Pair<Long, Long>>,
    )

    private fun readLayout(raf: RandomAccessFile, length: Long): Layout {
        var moovBytes: ByteArray? = null
        val mdatRanges = mutableListOf<Pair<Long, Long>>()
        val header = ByteArray(16)
        var pos = 0L
        while (pos + 8 <= length) {
            raf.seek(pos)
            if (raf.read(header, 0, 8) < 8) break
            val size32 = be32(header, 0)
            val type = String(header, 4, 4, Charsets.US_ASCII)
            var headerSize = 8L
            var boxSize = size32.toLong() and 0xFFFF_FFFFL
            if (size32 == 1) {
                if (raf.read(header, 8, 8) < 8) break
                boxSize = be64(header, 8)
                headerSize = 16L
            } else if (size32 == 0) {
                boxSize = length - pos
            }
            if (boxSize < headerSize) break
            val payloadStart = pos + headerSize
            val payloadSize = boxSize - headerSize
            if (payloadSize < 0L || payloadStart + payloadSize > length) break
            when (type) {
                "moov" -> if (moovBytes == null && payloadSize in 1..MAX_MOOV_BYTES.toLong()) {
                    moovBytes = ByteArray(payloadSize.toInt()).also {
                        raf.seek(payloadStart)
                        raf.readFully(it)
                    }
                }
                "mdat" -> if (payloadSize > 0L) mdatRanges += payloadStart to payloadSize
            }
            pos += boxSize
        }
        return Layout(moovBytes, mdatRanges)
    }

    private fun findMetadataBlocks(moov: ByteArray): ByteArray? {
        var from = 0
        while (true) {
            val tagIndex = indexOfAscii(moov, "dfLa", from)
            if (tagIndex < 0) return null
            if (tagIndex >= 4) {
                val boxStart = tagIndex - 4
                val declared = be32(moov, boxStart)
                val boxEnd = if (declared >= 12 && boxStart + declared <= moov.size) {
                    boxStart + declared
                } else {
                    moov.size
                }
                val payloadStart = tagIndex + 4
                if (payloadStart < boxEnd) {
                    val payload = moov.copyOfRange(payloadStart, boxEnd)
                    parseMetadataChain(payload, 0)?.let { return it }
                    parseMetadataChain(payload, 4)?.let { return it }
                }
            }
            from = tagIndex + 4
        }
    }

    private fun parseMetadataChain(payload: ByteArray, start: Int): ByteArray? {
        if (start < 0 || payload.size - start < 4) return null
        var cursor = start
        var first = true
        var lastBlockStart = -1
        while (cursor + 4 <= payload.size) {
            val firstByte = payload[cursor].toInt() and 0xFF
            val type = firstByte and 0x7F
            val blockLength = ((payload[cursor + 1].toInt() and 0xFF) shl 16) or
                ((payload[cursor + 2].toInt() and 0xFF) shl 8) or
                (payload[cursor + 3].toInt() and 0xFF)
            if (first && (type != STREAMINFO_TYPE || blockLength != STREAMINFO_LENGTH)) return null
            if (cursor + 4 + blockLength > payload.size) return null
            lastBlockStart = cursor
            first = false
            cursor += 4 + blockLength
            if (firstByte and LAST_METADATA_BLOCK_FLAG != 0) break
        }
        if (first || lastBlockStart < 0) return null
        val end = cursor.coerceAtMost(payload.size)
        if (end <= start) return null
        val blocks = payload.copyOfRange(start, end)
        val relativeLast = lastBlockStart - start
        if (relativeLast in blocks.indices) {
            blocks[relativeLast] = (blocks[relativeLast].toInt() or LAST_METADATA_BLOCK_FLAG).toByte()
        }
        return blocks
    }

    private fun copyExactly(raf: RandomAccessFile, out: OutputStream, size: Long) {
        val buffer = ByteArray(COPY_BUFFER)
        var remaining = size
        while (remaining > 0L) {
            val chunk = minOf(buffer.size.toLong(), remaining).toInt()
            val read = raf.read(buffer, 0, chunk)
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun indexOfAscii(haystack: ByteArray, needle: String, from: Int): Int {
        val target = needle.toByteArray(Charsets.US_ASCII)
        if (from < 0 || target.isEmpty()) return -1
        var i = from
        while (i + target.size <= haystack.size) {
            var matched = true
            for (j in target.indices) {
                if (haystack[i + j] != target[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return i
            i++
        }
        return -1
    }

    private fun be32(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun be64(bytes: ByteArray, offset: Int): Long {
        if (offset + 8 > bytes.size) return 0L
        var value = 0L
        for (i in 0 until 8) {
            value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        }
        return value
    }
}
