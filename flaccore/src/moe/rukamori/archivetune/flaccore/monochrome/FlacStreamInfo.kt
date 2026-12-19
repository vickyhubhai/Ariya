/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * Mochy-Music (2026) | Original work by © Mochy
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.flaccore.monochrome

import java.util.Locale

data class FlacInfo(val bitsPerSample: Int, val sampleRateHz: Int) {
    val isHiRes: Boolean get() = bitsPerSample > 16 || sampleRateHz > 48_000
    val shortLabel: String get() = if (isHiRes) "Hi-Res FLAC" else "FLAC"
    val label: String
        get() {
            val rate = if (sampleRateHz % 1000 == 0) {
                "${sampleRateHz / 1000}"
            } else {
                String.format(Locale.US, "%.1f", sampleRateHz / 1000.0)
            }
            return "$shortLabel · $bitsPerSample-bit / $rate kHz"
        }
}

object FlacStreamInfo {
    private val magic = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte())

    fun parse(bytes: ByteArray): FlacInfo? {
        val magicIndex = indexOfMagic(bytes) ?: return null
        var cursor = magicIndex + magic.size
        while (cursor + 4 <= bytes.size) {
            val header = bytes[cursor].toInt() and 0xFF
            val isLast = (header and 0x80) != 0
            val blockType = header and 0x7F
            val length = ((bytes[cursor + 1].toInt() and 0xFF) shl 16) or
                ((bytes[cursor + 2].toInt() and 0xFF) shl 8) or
                (bytes[cursor + 3].toInt() and 0xFF)
            cursor += 4
            if (blockType == 0) {
                if (cursor + 18 > bytes.size) return FlacInfo(16, 44_100)
                val b = bytes.copyOfRange(cursor, cursor + 18).map { it.toInt() and 0xff }
                val sampleRate = (b[10] shl 12) or (b[11] shl 4) or (b[12] shr 4)
                val bits = (((b[12] and 0x01) shl 4) or (b[13] shr 4)) + 1
                return if (sampleRate in 8_000..768_000 && bits in 8..32) {
                    FlacInfo(bits, sampleRate)
                } else {
                    FlacInfo(16, 44_100)
                }
            }
            if (isLast || cursor + length > bytes.size) break
            cursor += length
        }
        return FlacInfo(16, 44_100)
    }

    private fun indexOfMagic(bytes: ByteArray): Int? {
        if (bytes.size < magic.size) return null
        val scanLimit = if (bytes.size >= 10 &&
            bytes[0] == 'I'.code.toByte() &&
            bytes[1] == 'D'.code.toByte() &&
            bytes[2] == '3'.code.toByte()
        ) {
            bytes.size - magic.size
        } else {
            // Fast path at 0, or tolerate short preambles
            minOf(bytes.size - magic.size, 256)
        }
        for (i in 0..scanLimit) {
            if (bytes[i] == magic[0] &&
                bytes[i + 1] == magic[1] &&
                bytes[i + 2] == magic[2] &&
                bytes[i + 3] == magic[3]
            ) {
                return i
            }
        }
        return null
    }
}
