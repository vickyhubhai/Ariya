package moe.rukamori.archivetune.lyrics

import moe.rukamori.archivetune.lyrics.model.LyricsEntry
import moe.rukamori.archivetune.lyrics.model.SongParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongPartsTest {
    private fun line(
        at: Long,
        text: String,
    ) = LyricsEntry(time = at, text = text)

    @Test
    fun findsTheChorusFromTheLinesThatComeBack() {
        val lines =
            listOf(
                line(0, "a unique intro line"),
                line(8_000, "leading into the hook"),
                line(10_000, "the line they all sing"),
                line(14_000, "another chorus line"),
                line(30_000, "a unique verse line"),
                line(48_000, "leading into the hook"),
                line(50_000, "the line they all sing"),
                line(54_000, "another chorus line"),
            )

        assertEquals(listOf(8_000L, 48_000L), SongParts.choruses(lines))
    }

    @Test
    fun theNextChorusIsOfferedOnlyBeforeIt() {
        val starts = listOf(60_000L, 120_000L)
        assertEquals(60_000L, SongParts.nextChorus(starts, 10_000))
        // Playing one now: nothing to skip to.
        assertNull(SongParts.nextChorus(starts, 65_000))
        assertEquals(120_000L, SongParts.nextChorus(starts, 90_000))
        // About to start anyway.
        assertNull(SongParts.nextChorus(starts, 118_500))
        assertNull(SongParts.nextChorus(starts, 150_000))
    }

    @Test
    fun noRepeatsNoChorus() {
        assertTrue(
            SongParts.inferred(
                listOf(line(0, "first line here"), line(4_000, "second line here")),
            ).isEmpty(),
        )
    }
}
