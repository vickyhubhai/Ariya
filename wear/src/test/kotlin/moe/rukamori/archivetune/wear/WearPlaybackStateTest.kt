package moe.rukamori.archivetune.wear

import moe.rukamori.archivetune.wear.sync.WearPlaybackState
import moe.rukamori.archivetune.wear.sync.decodeWearPlaybackState
import moe.rukamori.archivetune.wear.sync.encodeWearPlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearPlaybackStateTest {

    @Test
    fun encodeAndDecode_roundTripsPlaybackState() {
        val original = WearPlaybackState(
            title = "Midnight City",
            artist = "M83",
            album = "Hurry Up, We're Dreaming",
            isPlaying = true,
            positionMs = 45_000L,
            durationMs = 244_000L,
            updatedAtMs = 1_700_000_000_000L,
        )

        val encoded = encodeWearPlaybackState(original)
        val decoded = decodeWearPlaybackState(encoded)

        assertEquals(original, decoded)
    }

    @Test
    fun decode_returnsNullForInvalidJson() {
        assertNull(decodeWearPlaybackState("invalid-json"))
    }

    @Test
    fun summaryAndShortLabel_reflectTrackState() {
        val empty = WearPlaybackState()
        assertFalse(empty.hasTrack)
        assertEquals("Nothing playing", empty.summaryText())
        assertEquals("Ariya", empty.shortLabel())

        val playing = WearPlaybackState(title = "Blinding Lights", artist = "The Weeknd", isPlaying = true)
        assertTrue(playing.hasTrack)
        assertEquals("Blinding Lights — The Weeknd", playing.summaryText())
        assertTrue(playing.shortLabel().startsWith("▶ "))

        val paused = playing.copy(isPlaying = false)
        assertTrue(paused.shortLabel().startsWith("⏸ "))
    }
}
