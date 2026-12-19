package moe.rukamori.archivetune.playback

import moe.rukamori.archivetune.playback.audio.AudioBitrateSettler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioBitrateSettlerTest {
    @Test
    fun `kbpsOf returns null under minimum span and exact kbps above`() {
        assertNull(AudioBitrateSettler.kbpsOf(160_000L, 1_500_000L))
        assertEquals(320, AudioBitrateSettler.kbpsOf(120_000L, 3_000_000L))
    }

    @Test
    fun `settler settles when steady readings remain within 2 percent after 4 seconds`() {
        val settler = AudioBitrateSettler()
        // 320 kbps = 40_000 bytes/sec
        var settled: Int? = null
        for (sec in 0..6) {
            settled = settler.frame(40_000, sec * 1_000_000L)
            if (settled != null) break
        }
        assertEquals(320, settled)
        // Once settled, seeks do not reset the settled figure.
        settler.seeked()
        assertEquals(320, settler.settled)
    }

    @Test
    fun `unsettled seek clears partial byte accumulation`() {
        val settler = AudioBitrateSettler()
        assertNull(settler.frame(20_000, 0L))
        assertNull(settler.frame(20_000, 1_500_000L))
        settler.seeked()
        assertNull(settler.settled)
        assertNull(settler.ended())
    }

    @Test
    fun `ended settles remaining span when at least two seconds played`() {
        val settler = AudioBitrateSettler()
        settler.frame(30_000, 0L)
        settler.frame(30_000, 1_500_000L)
        settler.frame(30_000, 3_000_000L)
        assertEquals(160, settler.ended())
    }
}
