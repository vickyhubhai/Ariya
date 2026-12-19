/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback

import moe.rukamori.archivetune.playback.dsd.DsdNativeDecimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AudioHeaderInspectorTest {

    @Test
    fun `dsd decimation factor targets 176_4k or 192k across DSD64 to DSD512`() {
        assertEquals(16, DsdNativeDecimator.chooseDecimationFactor(2_822_400))
        assertEquals(32, DsdNativeDecimator.chooseDecimationFactor(5_644_800))
        assertEquals(64, DsdNativeDecimator.chooseDecimationFactor(11_289_600))
        assertEquals(128, DsdNativeDecimator.chooseDecimationFactor(22_579_200))
        assertEquals("DSD64", DsdNativeDecimator.dsdBadgeForRate(2_822_400))
        assertEquals("DSD512", DsdNativeDecimator.dsdBadgeForRate(22_579_200))
    }

    @Test
    fun `parses synthetic DSF header`() {
        val buf = ByteBuffer.allocate(92).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("DSD ".toByteArray(Charsets.US_ASCII))
        buf.putLong(28L) // dsd chunk size -> fmt starts at 28
        buf.putLong(1024L) // total file size
        buf.putLong(0L) // metadata offset
        // fmt chunk at 28 (52 bytes)
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putLong(52L)
        buf.putInt(0) // format version
        buf.putInt(0) // formatId PCM-DSD
        buf.putInt(2) // channel type
        buf.putInt(2) // channel count
        buf.putInt(2_822_400) // DSD64 sample rate
        buf.putInt(1) // LSB first
        buf.putLong(2_822_400L * 10L) // 10s
        buf.putInt(4096) // block size
        buf.putInt(0) // reserved

        val info = AudioHeaderInspector.inspectStream(ByteArrayInputStream(buf.array()))
        assertNotNull(info)
        assertTrue(info!!.isDsd)
        assertEquals("DSD64", info.dsdBadge)
        assertEquals(2_822_400, info.sampleRateHz)
        assertEquals(176_400, info.dsdOutputRateHz)
        assertEquals(10_000L, info.durationMs)
    }

    @Test
    fun `parses 24-bit 96kHz WAV header`() {
        val buf = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1) // PCM
        buf.putShort(2) // stereo
        buf.putInt(96_000)
        buf.putInt(96_000 * 2 * 3)
        buf.putShort(6)
        buf.putShort(24)
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(96_000 * 2 * 3 * 5) // 5 seconds

        val info = AudioHeaderInspector.inspectStream(ByteArrayInputStream(buf.array()))
        assertNotNull(info)
        assertEquals("WAV", info!!.containerLabel)
        assertEquals(96_000, info.sampleRateHz)
        assertEquals(24, info.bitDepth)
        assertEquals(5_000L, info.durationMs)
        assertTrue(info.isLossless)
    }
}
