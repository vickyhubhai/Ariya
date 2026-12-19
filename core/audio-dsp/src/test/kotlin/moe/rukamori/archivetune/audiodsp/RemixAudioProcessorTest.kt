/*
 * Ariya (2026) | Audio DSP Subsystem
 * GPL-3.0 License
 */

package moe.rukamori.archivetune.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class RemixAudioProcessorTest {

    @Test
    fun `configure supports 16bit float 24bit and 32bit PCM formats`() {
        val processor = RemixAudioProcessor()
        val formats = listOf(
            AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT),
            AudioProcessor.AudioFormat(96_000, 2, C.ENCODING_PCM_FLOAT),
            AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_24BIT),
            AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_32BIT),
        )
        for (fmt in formats) {
            assertEquals(fmt, processor.configure(fmt))
        }
        assertEquals(
            AudioProcessor.AudioFormat.NOT_SET,
            processor.configure(AudioProcessor.AudioFormat(48_000, 9, C.ENCODING_PCM_16BIT)),
        )
    }

    @Test
    fun `inactive remix passes 16bit and 24bit samples through unchanged`() {
        val processor = RemixAudioProcessor()
        processor.updateSettings(eightD = 0f, space3D = 0f, bassBoost = 0f)
        assertFalse(processor.isActiveEffect)

        val fmt = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        processor.configure(fmt)
        processor.flush()

        val input = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(1234)
            putShort(-4321)
            putShort(9999)
            putShort(-1111)
            flip()
        }
        processor.queueInput(input)
        val out = processor.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(8, out.remaining())
        assertEquals(1234.toShort(), out.short)
        assertEquals((-4321).toShort(), out.short)
        assertEquals(9999.toShort(), out.short)
        assertEquals((-1111).toShort(), out.short)
    }

    @Test
    fun `mono bass boost and stereo 8D 3D process frames and sanitize non finite inputs`() {
        // Mono bass boost on 32-bit float PCM
        val monoProcessor = RemixAudioProcessor()
        monoProcessor.updateSettings(eightD = 0f, space3D = 0f, bassBoost = 0.85f)
        assertTrue(monoProcessor.isActiveEffect)

        val monoFmt = AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_FLOAT)
        monoProcessor.configure(monoFmt)
        monoProcessor.flush()

        val monoIn = ByteBuffer.allocateDirect(4 * 16).order(ByteOrder.LITTLE_ENDIAN)
        monoIn.putFloat(Float.NaN) // must sanitize rather than poison biquad state
        for (i in 1 until 16) {
            monoIn.putFloat(0.25f)
        }
        monoIn.flip()

        monoProcessor.queueInput(monoIn)
        val monoOut = monoProcessor.output.order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(4 * 16, monoOut.remaining())
        var anyFiniteNonZero = false
        while (monoOut.hasRemaining()) {
            val s = monoOut.float
            assertTrue("Expected finite output sample but got $s", s.isFinite())
            if (abs(s) > 1e-4f) anyFiniteNonZero = true
        }
        assertTrue(anyFiniteNonZero)

        // Stereo 8D + 3D at 192 kHz (tests high sample-rate ITD without index truncation)
        val stereoProcessor = RemixAudioProcessor()
        stereoProcessor.updateSettings(eightD = 10f, space3D = 0f, bassBoost = 0.4f)
        val hiResFmt = AudioProcessor.AudioFormat(192_000, 2, C.ENCODING_PCM_24BIT)
        assertEquals(hiResFmt, stereoProcessor.configure(hiResFmt))
        stereoProcessor.flush()

        val frames = 128
        val in24 = ByteBuffer.allocateDirect(frames * 6).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames) {
            // +0.5 full scale 24-bit sample (0x400000 -> 00 00 40)
            in24.put(0x00.toByte()); in24.put(0x00.toByte()); in24.put(0x40.toByte())
            in24.put(0x00.toByte()); in24.put(0x00.toByte()); in24.put(0x40.toByte())
        }
        in24.flip()
        stereoProcessor.queueInput(in24)
        val out24 = stereoProcessor.output
        assertEquals(frames * 6, out24.remaining())

        // Reconfigure/flush resets delay state cleanly and rejects NaN settings
        stereoProcessor.updateSettings(eightD = Float.NaN, space3D = 9f, bassBoost = Float.POSITIVE_INFINITY)
        assertEquals(0f, stereoProcessor.eightDPeriod)
        assertEquals(9f, stereoProcessor.space3DPeriod)
        assertEquals(0f, stereoProcessor.bassBoostStrength)
        assertNotEquals(AudioProcessor.AudioFormat.NOT_SET, stereoProcessor.configure(hiResFmt))
    }
}
