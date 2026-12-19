package moe.rukamori.archivetune.lossless

import java.io.InputStream

/**
 * What a FLAC stream says about itself, read out of its own STREAMINFO block.
 *
 * Everything here is measured from the file rather than taken from a label: an aggregator that
 * offers a "24-bit" url still has to prove it, and a file whose extension says `.flac` while its
 * header is unreadable proves nothing. That distinction is the reason this exists — the player can
 * already render "24-bit / 96 kHz", so what was missing was somebody who knows whether it is true.
 *
 * Field meanings follow RFC 9129, section 24.
 */
data class FlacStreamInfo(
    val sampleRateHz: Int,
    val bitsPerSample: Int,
    val channels: Int,
    /** Whole samples per channel, or 0 when the encoder left it unknown (a live pipe, mostly). */
    val totalSamples: Long,
    val minBlocksize: Int,
    val maxBlocksize: Int,
    /** MD5 of the *unencoded* PCM, or null when the encoder did not store one. */
    val pcmMd5: String?,
) {
    /**
     * Duration from the sample count rather than from a container's rounded seconds, so a 7-minute
     * file and a 441-millisecond one are told apart. Null when the stream does not know its length.
     */
    val exactDurationMs: Long?
        get() = if (totalSamples > 0L) (totalSamples * 1000L) / sampleRateHz else null

    /** Bit-exact per-second rate of the decoded PCM, useful for spotting a lossy impostor. */
    val pcmBytesPerSecond: Long
        get() = sampleRateHz.toLong() * channels * (bitsPerSample / 8L)

    /**
     * Hi-res is a claim about the decoded stream, so it is decided by the numbers and never by a
     * file name: anything beyond CD's 16-bit/44.1 kHz ceiling.
     */
    val isHiRes: Boolean
        get() = bitsPerSample > 16 || sampleRateHz > 44100
}

/**
 * Reads the header of a FLAC stream.
 *
 * Pure JVM — no Android, no Media3 — because the answer either follows from the bytes or it does
 * not, and that is worth being able to check on a host without a device.
 */
object FlacStreamInfoProbe {

    /** 64 KiB covers a STREAMINFO block plus the padding, application and picture blocks a real file tends to put in front. */
    const val DEFAULT_WINDOW_BYTES: Int = 64 * 1024

    private val MAGIC = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte())

    private const val STREAMINFO_TYPE = 0
    private const val STREAMINFO_BODY_BYTES = 34

    /** FLAC allows four to thirty-two bits per sample. */
    private const val MIN_BITS_PER_SAMPLE = 4
    private const val MAX_BITS_PER_SAMPLE = 32

    /** The highest sample rate the 20-bit field can name, per the spec's own ceiling. */
    private const val MAX_SAMPLE_RATE_HZ = 655350

    /**
     * Parses a window read from the front of a stream, or null when the window holds no verifiable
     * FLAC stream. Null means "unknown", never "not lossless" — callers must not turn it into a
     * claim about quality.
     */
    fun parse(window: ByteArray, limit: Int = window.size): FlacStreamInfo? {
        val read = limit.coerceIn(0, window.size)
        var cursor = indexOfMagic(window, read) ?: return null
        cursor += MAGIC.size

        // Walk the metadata blocks. The spec puts STREAMINFO first, but a file written by a sloppy
        // tagger can carry an APPLICATION block before it, so the walk is what decides.
        while (cursor + 4 <= read) {
            val header = window[cursor].toInt() and 0xFF
            val isLast = header and 0x80 != 0
            val type = header and 0x7F
            val length = ((window[cursor + 1].toInt() and 0xFF) shl 16) or
                ((window[cursor + 2].toInt() and 0xFF) shl 8) or
                (window[cursor + 3].toInt() and 0xFF)
            cursor += 4

            if (type == STREAMINFO_TYPE) {
                if (length != STREAMINFO_BODY_BYTES) return null
                if (cursor + length > read) return null
                return readStreamInfo(window, cursor)
            }
            if (isLast) return null
            cursor += length
        }
        return null
    }

    /**
     * Reads up to [windowBytes] from [input] and parses them. The stream is consumed only as far as
     * the header needs, so this is safe on a network response that is about to be played.
     */
    fun probe(input: InputStream, windowBytes: Int = DEFAULT_WINDOW_BYTES): FlacStreamInfo? {
        val window = ByteArray(windowBytes)
        var filled = 0
        while (filled < windowBytes) {
            val got = try {
                input.read(window, filled, windowBytes - filled)
            } catch (_: Exception) {
                -1
            }
            if (got <= 0) break
            filled += got
        }
        if (filled == 0) return null
        return parse(window, filled)
    }

    /**
     * STREAMINFO's body: block sizes, then a 20-bit rate, a 3-bit channel count minus one, a 5-bit
     * depth minus one and a 36-bit sample total, followed by the PCM checksum.
     */
    private fun readStreamInfo(bytes: ByteArray, at: Int): FlacStreamInfo? {
        val minBlocksize = be16(bytes, at)
        val maxBlocksize = be16(bytes, at + 2)

        val b10 = bytes[at + 10].toInt() and 0xFF
        val b11 = bytes[at + 11].toInt() and 0xFF
        val b12 = bytes[at + 12].toInt() and 0xFF
        val b13 = bytes[at + 13].toInt() and 0xFF

        val sampleRateHz = (b10 shl 12) or (b11 shl 4) or (b12 shr 4)
        // Both the channel count and the depth are stored one less than they mean, so both are read
        // back with the same plus one; forgetting it reports every file as a bit shallower than it is.
        val channels = ((b12 shr 1) and 0x07) + 1
        val bitsPerSample = (((b12 and 0x01) shl 4) or (b13 shr 4)) + 1
        // The 36-bit total spans the low nibble of the rate/depth word and the four bytes after it,
        // and the checksum takes the remaining sixteen.
        val totalSamples = ((b13 and 0x0F).toLong() shl 32) or be32(bytes, at + 14).toLong()
        // A header whose numbers are impossible is a corrupted file, and the honest response to a
        // corrupted file is "I cannot tell", not a guess that happens to look plausible. The channel
        // count needs no such guard: three bits plus one can only ever name one to eight.
        if (sampleRateHz <= 0 || sampleRateHz > MAX_SAMPLE_RATE_HZ) return null
        if (bitsPerSample < MIN_BITS_PER_SAMPLE || bitsPerSample > MAX_BITS_PER_SAMPLE) return null
        if (maxBlocksize != 0 && minBlocksize != 0 && maxBlocksize < minBlocksize) return null

        val md5 = (0 until 16).joinToString("") { "%02x".format(bytes[at + 18 + it].toInt() and 0xFF) }
            .takeIf { it != ALL_ZERO_MD5 }

        return FlacStreamInfo(
            sampleRateHz = sampleRateHz,
            bitsPerSample = bitsPerSample,
            channels = channels,
            totalSamples = totalSamples,
            minBlocksize = minBlocksize,
            maxBlocksize = maxBlocksize,
            pcmMd5 = md5,
        )
    }

    /**
     * Finds the stream marker, stepping over an ID3v2 tag when one is glued to the front — taggers
     * do that, and a player that only accepts an offset of zero calls the same file broken.
     */
    private fun indexOfMagic(window: ByteArray, limit: Int): Int? {
        findMagic(window, limit, 0)?.let { return it }
        val skip = id3v2Size(window, limit) ?: return null
        return findMagic(window, limit, skip)
    }

    private fun findMagic(window: ByteArray, limit: Int, from: Int): Int? {
        var i = from
        while (i + MAGIC.size <= limit) {
            if (window[i] == MAGIC[0] && window[i + 1] == MAGIC[1] &&
                window[i + 2] == MAGIC[2] && window[i + 3] == MAGIC[3]
            ) {
                return i
            }
            i++
        }
        return null
    }

    /** The byte after which an ID3v2.2/3/4 tag ends, or null when the window does not begin with one. */
    private fun id3v2Size(window: ByteArray, limit: Int): Int? {
        if (limit < 10) return null
        if (window[0] != 'I'.code.toByte() || window[1] != 'D'.code.toByte() || window[2] != '3'.code.toByte()) return null
        val size = ((window[6].toInt() and 0x7F) shl 21) or
            ((window[7].toInt() and 0x7F) shl 14) or
            ((window[8].toInt() and 0x7F) shl 7) or
            (window[9].toInt() and 0x7F)
        if (size < 0) return null
        // The flag byte at 5 says whether a footer repeats the header, ten bytes longer.
        val footer = window[5].toInt() and 0x10 != 0
        return 10 + size + if (footer) 10 else 0
    }

    private fun be16(bytes: ByteArray, at: Int) = ((bytes[at].toInt() and 0xFF) shl 8) or (bytes[at + 1].toInt() and 0xFF)

    private fun be32(bytes: ByteArray, at: Int) =
        ((bytes[at].toInt() and 0xFF) shl 24) or ((bytes[at + 1].toInt() and 0xFF) shl 16) or
            ((bytes[at + 2].toInt() and 0xFF) shl 8) or (bytes[at + 3].toInt() and 0xFF)

    private const val ALL_ZERO_MD5 = "00000000000000000000000000000000"
}

/** Where the decoded stream still matches the stream on disk, and where it stopped matching. */
enum class PcmPathChange {
    /** Decoder handed back the same rate and depth the file asked for. */
    UNCHANGED,

    RESAMPLED,
    DEPTH_REDUCED,

    /** One of the two sides is unknown, which is a fact about the app, not about the audio. */
    UNKNOWN,
}

/**
 * Compares what a stream declared with what the decoder reported, which is the only comparison this
 * app can honestly make without holding the output device's own descriptor.
 *
 * Note what it does not say. Even [PcmPathChange.UNCHANGED] is about the decoder's output, not about
 * the speaker: nothing here has asked the audio HAL whether it mixed notifications into the stream on
 * the way out, so no caller may turn the result into a claim of bit-perfect playback.
 */
fun losslessPcmPath(
    sourceSampleRateHz: Int?,
    sourceBitsPerSample: Int?,
    decoderSampleRateHz: Int?,
    decoderBitsPerSample: Int?,
): PcmPathChange {
    if (decoderSampleRateHz == null || decoderSampleRateHz <= 0) return PcmPathChange.UNKNOWN
    if (sourceSampleRateHz != null && sourceSampleRateHz > 0 && decoderSampleRateHz != sourceSampleRateHz) {
        return PcmPathChange.RESAMPLED
    }
    if (decoderBitsPerSample == null || decoderBitsPerSample <= 0) return PcmPathChange.UNKNOWN
    if (sourceBitsPerSample == null || sourceBitsPerSample <= 0) return PcmPathChange.UNKNOWN
    if (decoderBitsPerSample < sourceBitsPerSample) return PcmPathChange.DEPTH_REDUCED
    return PcmPathChange.UNCHANGED
}

/** The same comparison with the numbers taken out of a header this library just read. */
fun losslessPcmPath(
    source: FlacStreamInfo?,
    decoderSampleRateHz: Int?,
    decoderBitsPerSample: Int?,
): PcmPathChange =
    losslessPcmPath(
        sourceSampleRateHz = source?.sampleRateHz,
        sourceBitsPerSample = source?.bitsPerSample,
        decoderSampleRateHz = decoderSampleRateHz,
        decoderBitsPerSample = decoderBitsPerSample,
    )
