package moe.rukamori.archivetune.playback

import moe.rukamori.archivetune.playback.audio.TpdfNoiseShaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrecisionSinkDitherTest {
    @Test
    fun `exact silence stays zero while constant low-level tone preserves average amplitude via noise shaping`() {
        val shaper = TpdfNoiseShaper(channels = 2)
        shaper.nextFrame()
        assertEquals(0.toShort(), shaper.encode(0f, 0))
        assertEquals(0.toShort(), shaper.encode(Float.NaN, 1))

        val target = 0.00001f // ~0.32767 LSB at 16-bit
        var sumLeft = 0L
        val frames = 4_000
        repeat(frames) {
            shaper.nextFrame()
            sumLeft += shaper.encode(target, 0)
        }
        val meanLsb = sumLeft.toDouble() / frames
        assertEquals(target * 32767.0, meanLsb, 0.15)
    }

    @Test
    fun `soft limiter prevents integer wrap on hot transients`() {
        val shaper = TpdfNoiseShaper(channels = 1)
        shaper.nextFrame()
        val hotPositive = shaper.encode(1.5f, 0)
        shaper.nextFrame()
        val hotNegative = shaper.encode(-1.5f, 0)
        assertTrue(hotPositive <= Short.MAX_VALUE)
        assertTrue(hotPositive > 32000)
        assertTrue(hotNegative >= Short.MIN_VALUE)
        assertTrue(hotNegative < -32000)
    }
}
