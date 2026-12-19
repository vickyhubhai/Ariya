package moe.rukamori.archivetune.widget.remote

import moe.rukamori.archivetune.ui.component.lyrics.LyricVideo
import moe.rukamori.archivetune.ui.component.lyrics.VideoLyricLine
import moe.rukamori.archivetune.ui.component.lyrics.VideoLyricWord
import moe.rukamori.archivetune.utils.PlaybackDiagnostics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-logic checks for this session's ports: widget LRC parsing, the lyric-video
 *  span rules and the copy-log scrubber. */
class WidgetAndLyricsPortLogicTest {

    @Test
    fun `parseTimedLyrics reads timestamps and sorts`() {
        val parsed = parseWidgetTimedLyrics(
            """
            [00:12.50]Second line
            [00:03.00]First line
            [00:20]Third line
            not a lyric line
            [00:30.00]
            """.trimIndent(),
        )
        assertEquals(3, parsed.size)
        assertEquals(3_000L, parsed[0].first)
        assertEquals("First line", parsed[0].second)
        assertEquals(12_500L, parsed[1].first)
        assertEquals("Second line", parsed[1].second)
        assertEquals(20_000L, parsed[2].first)
        assertEquals("Third line", parsed[2].second)
    }

    @Test
    fun `parseTimedLyrics handles repeated stamps and blank input`() {
        assertTrue(parseWidgetTimedLyrics(null).isEmpty())
        assertTrue(parseWidgetTimedLyrics("plain text only").isEmpty())
        val repeated = parseWidgetTimedLyrics("[00:01.00][00:05.00]Chorus")
        assertEquals(2, repeated.size)
        assertEquals("Chorus", repeated[0].second)
        assertEquals("Chorus", repeated[1].second)
    }

    @Test
    fun `lyric video span fills ends and caps length`() {
        val lines = LyricVideo.span(
            listOf(
                VideoLyricLine(10_000, 0, "One"),
                VideoLyricLine(
                    13_000, 16_000, "Two three",
                    listOf(VideoLyricWord(13_000, 14_500, "Two"), VideoLyricWord(14_500, 16_000, "three")),
                ),
                VideoLyricLine(16_000, 0, "Far away"),
            ),
        )
        assertEquals(3, lines.size)
        assertEquals(13_000L, lines[0].endMs) // filled from next start
        assertEquals(19_000L, lines[2].endMs) // open end gains three seconds
        assertEquals(9_300L, LyricVideo.startOf(lines)) // 700ms lead
        assertTrue(LyricVideo.lengthOf(lines) <= LyricVideo.MAX_MS)

        val long = LyricVideo.span((0 until 40).map { VideoLyricLine(it * 2_000L, it * 2_000L + 1_500, "Line $it") })
        assertTrue(long.size < 40)
        assertTrue(LyricVideo.lengthOf(long) <= LyricVideo.MAX_MS)
    }

    @Test
    fun `diagnostics scrub strips urls and caps length`() {
        val dirty = "failed https://example.com/stream?token=secret&sig=abc and more"
        val scrubbed = PlaybackDiagnostics.scrub(dirty)
        assertFalse(scrubbed.contains("example.com"))
        assertFalse(scrubbed.contains("secret"))
        assertTrue(scrubbed.contains("<url>"))
        val long = PlaybackDiagnostics.scrub("x".repeat(2_000))
        assertEquals(500, long.length)
    }

    @Test
    fun `diagnostics scrub keeps harmless text`() {
        assertEquals("plain error happened", PlaybackDiagnostics.scrub("plain error happened"))
    }
}
