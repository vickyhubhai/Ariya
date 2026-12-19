/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRadioTest {
    @Test
    fun extractFrequency_parsesFmVariantsAndIgnoresNonFmNumbers() {
        assertEquals("93.5 FM", RadioStation.extractFrequency("Red FM 93.5 Mumbai"))
        assertEquals("95 FM", RadioStation.extractFrequency("95 FM Tadka"))
        assertNull(RadioStation.extractFrequency("Chillout Lounge 24/7"))
    }

    @Test
    fun isValidStreamUrl_validatesHttpAndHttpsUrls() {
        assertTrue(LiveRadioRepository.isValidStreamUrl("https://stream.example.com/live.mp3"))
        assertTrue(LiveRadioRepository.isValidStreamUrl("http://192.168.1.10:8000/radio"))
        assertFalse(LiveRadioRepository.isValidStreamUrl("ftp://invalid.com/stream"))
        assertFalse(LiveRadioRepository.isValidStreamUrl("https://has space.com/live"))
        assertFalse(LiveRadioRepository.isValidStreamUrl("not a url"))
    }

    @Test
    fun radioStation_formatsDetailsCleanly() {
        val station =
            RadioStation(
                uuid = "st-1",
                name = "98.3 Radio Mirchi",
                streamUrl = "https://example.com/mirchi.aac",
                codec = "AAC",
                bitrate = 128,
                country = "India",
                tags = listOf("bollywood", "hits", "pop", "hindi"),
                hls = false,
            )

        assertEquals("radio:st-1", station.mediaId)
        assertEquals("98.3 FM", station.frequency)
        assertEquals("98.3 FM · AAC · 128 kbps · India · bollywood, hits, pop", station.details)
    }
}
