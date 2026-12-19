/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.lyrics

import moe.rukamori.archivetune.lyrics.model.LyricsEntry
import moe.rukamori.archivetune.lyrics.model.WordTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsQualityTest {

    @Test
    fun `shiftBetween and autoOffsetMs detect constant offset when anchored references agree`() {
        val lyrics = listOf(
            "Opening line here",
            "Second verse line",
            "Chorus comes around",
            "Fourth line follows",
            "Fifth closing line",
        )
        val chosen = LyricsQuality.TimedCandidate(
            entries = lyrics.mapIndexed { i, text -> LyricsEntry(time = (i + 1) * 4_000L, text = text) },
            recordingDurationMs = 180_000L,
        )
        val ref1 = LyricsQuality.TimedCandidate(
            entries = lyrics.mapIndexed { i, text -> LyricsEntry(time = (i + 1) * 4_000L + 1_500L, text = text) },
            recordingDurationMs = 180_200L,
        )
        val ref2 = LyricsQuality.TimedCandidate(
            entries = lyrics.mapIndexed { i, text -> LyricsEntry(time = (i + 1) * 4_000L + 1_450L, text = text) },
            recordingDurationMs = 179_800L,
        )

        val offset = LyricsQuality.autoOffsetMs(chosen, listOf(ref1, ref2), trackDurationMs = 180_000L)
        assertEquals(-1_475L, offset)
    }

    @Test
    fun `wordsTrusted flags synthetic uniform-duration word timings`() {
        val uniformEntries = List(4) { lineIndex ->
            val base = lineIndex * 2.0
            LyricsEntry(
                time = (base * 1000).toLong(),
                text = "one two three",
                words = listOf(
                    WordTimestamp("one", base, base + 0.5),
                    WordTimestamp("two", base + 0.5, base + 1.0),
                    WordTimestamp("three", base + 1.0, base + 1.5),
                ),
            )
        }
        assertFalse(LyricsQuality.wordsTrusted(uniformEntries))

        val naturalEntries = listOf(
            LyricsEntry(
                time = 1_000L,
                text = "hold on now",
                words = listOf(
                    WordTimestamp("hold", 1.0, 1.8),
                    WordTimestamp("on", 1.8, 2.0),
                    WordTimestamp("now", 2.0, 3.1),
                ),
            ),
        )
        assertTrue(LyricsQuality.wordsTrusted(naturalEntries))
    }
}
