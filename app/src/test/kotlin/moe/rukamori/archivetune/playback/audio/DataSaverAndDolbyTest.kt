package moe.rukamori.archivetune.playback.audio

import moe.rukamori.archivetune.constants.DataSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataSaverAndDolbyTest {

    @Test
    fun `data policy off never saves`() {
        assertFalse(DataPolicy.decide(DataSaver.OFF, metered = true, systemSaver = true))
    }

    @Test
    fun `data policy mobile saves on metered or system saver`() {
        assertTrue(DataPolicy.decide(DataSaver.MOBILE, metered = true, systemSaver = false))
        assertTrue(DataPolicy.decide(DataSaver.MOBILE, metered = false, systemSaver = true))
        assertFalse(DataPolicy.decide(DataSaver.MOBILE, metered = false, systemSaver = false))
    }

    @Test
    fun `data policy always saves`() {
        assertTrue(DataPolicy.decide(DataSaver.ALWAYS, metered = false, systemSaver = false))
    }

    @Test
    fun `legacy low data maps to mobile saver`() {
        assertEquals(DataSaver.MOBILE, DataPolicy.fromLegacyLowData(true))
        assertEquals(DataSaver.OFF, DataPolicy.fromLegacyLowData(false))
    }

    @Test
    fun `dolby ac4 is named and unplayable`() {
        assertTrue(DolbyCodec.isAc4("audio/ac4", null))
        assertTrue(DolbyCodec.isUnplayable("audio/ac4", null))
        assertEquals("Dolby AC-4", DolbyCodec.nameFor("audio/ac4", null))
    }

    @Test
    fun `dolby variants are named`() {
        assertEquals("Dolby Atmos (E-AC-3 JOC)", DolbyCodec.nameFor("audio/eac3-joc", "eac3_joc"))
        assertEquals("Dolby Digital Plus (E-AC-3)", DolbyCodec.nameFor("audio/eac3", null))
        assertEquals("Dolby Digital (AC-3)", DolbyCodec.nameFor("audio/ac3", "ac_3"))
        assertFalse(DolbyCodec.isUnplayable("audio/eac3", null))
    }

    @Test
    fun `non dolby has no name`() {
        assertNull(DolbyCodec.nameFor("audio/mp4a-latm", "mp4a.40.2"))
        assertNull(DolbyCodec.nameFor(null, null))
        assertFalse(DolbyCodec.isDolby("audio/opus", "opus"))
    }

    @Test
    fun `resume after others decisions`() {
        val now = 1_000_000L
        // Nothing paused, disabled, or already playing: forget.
        assertEquals(
            ResumeAfterOthers.Decision.FORGET,
            ResumeAfterOthers.decide(true, 0L, now, playing = false, otherAudioPlaying = false, inCall = false),
        )
        assertEquals(
            ResumeAfterOthers.Decision.FORGET,
            ResumeAfterOthers.decide(false, now - 1000, now, playing = false, otherAudioPlaying = false, inCall = false),
        )
        assertEquals(
            ResumeAfterOthers.Decision.FORGET,
            ResumeAfterOthers.decide(true, now - 1000, now, playing = true, otherAudioPlaying = false, inCall = false),
        )
        // Outside the 10-minute window: forget.
        assertEquals(
            ResumeAfterOthers.Decision.FORGET,
            ResumeAfterOthers.decide(
                true,
                now - ResumeAfterOthers.WINDOW_MS - 1,
                now,
                playing = false,
                otherAudioPlaying = false,
                inCall = false,
            ),
        )
        // Another app still audible, or a call is active: wait.
        assertEquals(
            ResumeAfterOthers.Decision.WAIT,
            ResumeAfterOthers.decide(true, now - 1000, now, playing = false, otherAudioPlaying = true, inCall = false),
        )
        assertEquals(
            ResumeAfterOthers.Decision.WAIT,
            ResumeAfterOthers.decide(true, now - 1000, now, playing = false, otherAudioPlaying = false, inCall = true),
        )
        // Quiet and inside window: resume.
        assertEquals(
            ResumeAfterOthers.Decision.RESUME,
            ResumeAfterOthers.decide(true, now - 1000, now, playing = false, otherAudioPlaying = false, inCall = false),
        )
    }
}
