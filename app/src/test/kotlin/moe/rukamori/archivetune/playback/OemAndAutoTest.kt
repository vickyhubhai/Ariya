/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback

import androidx.media3.common.Player
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.auto.AndroidAutoArtworkProvider
import moe.rukamori.archivetune.playback.oem.ColorOsLyrics
import moe.rukamori.archivetune.playback.oem.OriginOsMusicCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OemAndAutoTest {

    @Test
    fun `origin os formats timed lines as standard LRC and maps loop modes`() {
        val lrc = OriginOsMusicCard.lrcOf(
            listOf(
                OriginOsMusicCard.TimedLyricLine(0L, "Intro"),
                OriginOsMusicCard.TimedLyricLine(65_430L, "Chorus line"),
            ),
        )
        assertNotNull(lrc)
        assertTrue(lrc!!.contains("[01:05.43]Chorus line"))

        assertEquals(OriginOsMusicCard.LOOP_MODE_RANDOM, OriginOsMusicCard.loopModeOf(true, Player.REPEAT_MODE_ALL))
        assertEquals(OriginOsMusicCard.LOOP_MODE_SINGLE, OriginOsMusicCard.loopModeOf(false, Player.REPEAT_MODE_ONE))
        assertEquals(OriginOsMusicCard.LOOP_MODE_LIST, OriginOsMusicCard.loopModeOf(false, Player.REPEAT_MODE_ALL))
    }

    @Test
    fun `color os lyrics builds valid json payload and rejects stale tokens`() {
        val colorOs = ColorOsLyrics()
        val track = MediaMetadata(
            id = "track-1",
            title = "Echoes",
            artists = listOf(MediaMetadata.Artist(id = null, name = "Artist")),
            duration = 180,
        )
        val token = colorOs.select(track)!!
        assertTrue(colorOs.accept(token, "[00:01.00]Hello"))

        val track2 = track.copy(id = "track-2")
        colorOs.select(track2)
        assertFalse(colorOs.accept(token, "[00:02.00]Stale"))

        val payload = colorOs.payload(track2)
        assertNotNull(payload)
        assertTrue(payload!!.contains("\"songName\":\"Echoes\""))
        assertTrue(payload.contains("\"noLyric\":true"))
    }

    @Test
    fun `android auto artwork caps oversized dimensions at 512px`() {
        assertEquals(512 to 256, AndroidAutoArtworkProvider.artworkSize(2000, 1000))
        assertEquals(300 to 300, AndroidAutoArtworkProvider.artworkSize(300, 300))
    }
}
