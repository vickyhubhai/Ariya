package moe.rukamori.archivetune.playback

import moe.rukamori.archivetune.playback.audio.LoudnessNormalizer
import moe.rukamori.archivetune.playback.audio.ReplayGainMode
import moe.rukamori.archivetune.playback.audio.ReplayGainTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoudnessNormalizerTest {
    @Test
    fun `parseFromMap reads case-insensitive ReplayGain track and album tags`() {
        val tags = LoudnessNormalizer.parseFromMap(
            mapOf(
                "replaygain_track_gain" to "-6.5 dB",
                "REPLAYGAIN_ALBUM_GAIN" to "-4.0 db",
                "ReplayGain_Track_Peak" to "0.95",
            ),
        )
        assertEquals(-6.5f, tags.trackGainDb!!, 0.01f)
        assertEquals(-4.0f, tags.albumGainDb!!, 0.01f)
        assertEquals(0.95f, tags.trackPeak!!, 0.01f)
        assertNull(tags.albumPeak)
    }

    @Test
    fun `gainForTags shifts -18 LUFS reference to -14 LUFS and enforces peak ceiling`() {
        val quietTags = ReplayGainTags(trackGainDb = 2.0f, trackPeak = 0.5f)
        // +2.0 + 4.0 reference offset = +6.0 dB; peak 0.5 -> ceiling = +6.02 dB
        assertEquals(6.0f, LoudnessNormalizer.gainForTags(quietTags, ReplayGainMode.TRACK)!!, 0.05f)

        val hotPeakTags = ReplayGainTags(trackGainDb = 3.0f, trackPeak = 0.99f)
        // Peak 0.99 allows at most +0.087 dB before clipping
        assertEquals(0.087f, LoudnessNormalizer.gainForTags(hotPeakTags, ReplayGainMode.TRACK)!!, 0.05f)
    }
}
