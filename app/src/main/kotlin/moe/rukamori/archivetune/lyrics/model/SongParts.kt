/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.lyrics.model

import java.util.Locale

/**
 * Where a song's choruses are, for the seek bar marks and "Skip to chorus".
 * Ariya's lyric sources do not name song parts, so the chorus is inferred from
 * the line sung most often (at least twice) and the lines that lead into it.
 */
object SongParts {
    /** A chorus this close after another is the same one. */
    private const val SAME_MS = 15_000L

    /** Lines further apart than this aren't one stretch of singing. */
    private const val GAP_MS = 8_000L

    /** How long a chorus is taken to last when the source doesn't say. */
    const val CHORUS_MS = 20_000L

    private const val MIN_KEY = 6

    fun choruses(lines: List<LyricsEntry>): List<Long> = inferred(lines)

    /** Where the parts begin, for the seek bar. */
    fun marks(lines: List<LyricsEntry>): List<Long> = choruses(lines)

    /** The chorus in [starts] after [positionMs], unless one is playing now or it's about to start anyway. */
    fun nextChorus(
        starts: List<Long>,
        positionMs: Long,
    ): Long? {
        if (starts.any { it <= positionMs && positionMs < it + CHORUS_MS }) return null
        return starts.firstOrNull { it > positionMs + 3_000 }
    }

    internal fun inferred(lines: List<LyricsEntry>): List<Long> {
        val sung = lines.filter { it.time >= 0L && it.text.isNotBlank() }
        val keys = sung.map { key(it.text) }
        val counts = keys.filter { it.length >= MIN_KEY }.groupingBy { it }.eachCount()
        val top = counts.values.maxOrNull() ?: return emptyList()
        if (top < 2) return emptyList()
        val hook = keys.first { it.length >= MIN_KEY && counts[it] == top }
        val starts = mutableListOf<Long>()
        keys.forEachIndexed { i, k ->
            if (k != hook) return@forEachIndexed
            var first = i
            // Back over the lines that lead into the hook every time, up to a few.
            while (first > 0 && i - first < 4) {
                val prev = first - 1
                if (keys[prev] == hook || (counts[keys[prev]] ?: 0) < top) break
                if (sung[first].time - endOf(sung[prev]) > GAP_MS) break
                first = prev
            }
            val at = sung[first].time
            if (starts.none { kotlin.math.abs(it - at) < SAME_MS }) starts += at
        }
        return if (starts.size >= 2) starts.sorted() else emptyList()
    }

    private fun endOf(line: LyricsEntry): Long =
        if (line.durationMs > 0L) line.time + line.durationMs else line.time

    private fun key(text: String) = text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
}
