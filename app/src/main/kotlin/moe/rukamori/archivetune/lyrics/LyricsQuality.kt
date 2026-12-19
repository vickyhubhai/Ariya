/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Adapted from LyricsQuality
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.lyrics

import moe.rukamori.archivetune.lyrics.model.LyricsEntry
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Cross-source timing-shift estimation, word-timing sanity checks, and entity cleanup helpers
 * complementing [moe.rukamori.archivetune.lyrics.parsing.LrcParser].
 */
internal object LyricsQuality {
    private const val ANCHOR_MS = 1_500L
    private const val MIN_SHIFT_MS = 700L
    private const val MAX_SHIFT_MS = 10_000L
    private const val MAX_SPREAD_MS = 350L
    private const val MIN_MATCHED = 5
    private const val OUT_OF_ORDER_TOLERANCE_SEC = 0.05
    private const val LONG_WORD_SEC = 5.0
    private const val EVEN_WORDS_DELTA_SEC = 0.015

    internal data class TimedCandidate(
        val entries: List<LyricsEntry>,
        val recordingDurationMs: Long = 0L,
    )

    internal fun shiftBetween(
        target: List<LyricsEntry>,
        reference: List<LyricsEntry>,
    ): Long? {
        val diffs = matchedDiffs(target, reference) ?: return null
        val mid = median(diffs)
        val spread = median(diffs.map { abs(it - mid) })
        return mid.takeIf { spread <= MAX_SPREAD_MS }
    }

    internal fun autoOffsetMs(
        chosen: TimedCandidate,
        references: List<TimedCandidate>,
        trackDurationMs: Long,
    ): Long {
        if (trackDurationMs <= 0L || chosen.entries.isEmpty()) return 0L
        fun anchored(c: TimedCandidate): Boolean =
            c.recordingDurationMs > 0L && abs(c.recordingDurationMs - trackDurationMs) <= ANCHOR_MS

        val votes = references
            .filter(::anchored)
            .mapNotNull { ref -> shiftBetween(chosen.entries, ref.entries) }
        if (votes.isEmpty()) return 0L

        val shift = median(votes)
        if (abs(shift) < MIN_SHIFT_MS || abs(shift) > MAX_SHIFT_MS) return 0L

        val agreeing = votes.count { abs(it - shift) <= 400L }
        val minRequired = if (anchored(chosen)) 2 else 1
        if (agreeing * 2 <= votes.size || agreeing < minRequired) return 0L
        return -shift
    }

    internal fun wordsTrusted(entries: List<LyricsEntry>): Boolean {
        val worded = entries.filter { !it.words.isNullOrEmpty() && (it.words?.size ?: 0) >= 2 }
        if (worded.isEmpty()) return true
        val shakyCount = worded.count { entry ->
            val words = entry.words.orEmpty()
            if (words.zipWithNext().any { (a, b) -> b.startTime < a.startTime - OUT_OF_ORDER_TOLERANCE_SEC }) {
                return@count true
            }
            if (words.dropLast(1).any { it.endTime - it.startTime > LONG_WORD_SEC }) {
                return@count true
            }
            if (words.size >= 3) {
                val durations = words.map { it.endTime - it.startTime }
                if ((durations.max() - durations.min()) <= EVEN_WORDS_DELTA_SEC) {
                    return@count true
                }
            }
            false
        }
        return shakyCount * 10 <= worded.size * 3
    }

    private fun matchedDiffs(
        target: List<LyricsEntry>,
        reference: List<LyricsEntry>,
    ): List<Long>? {
        val refKeys = reference.map { normalizeKey(it.text) to it.time }
        val diffs = mutableListOf<Long>()
        var searchFrom = 0
        for (line in target) {
            val k = normalizeKey(line.text)
            if (k.length < 4) continue
            val hit = (searchFrom until minOf(refKeys.size, searchFrom + 8))
                .firstOrNull { refKeys[it].first == k } ?: continue
            diffs += (refKeys[hit].second - line.time)
            searchFrom = hit + 1
        }
        return diffs.takeIf { it.size >= MIN_MATCHED && it.size * 4 >= target.size }
    }

    internal fun normalizeKey(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFKC)
        return buildString(decomposed.length) {
            for (c in decomposed) {
                if (c.isLetterOrDigit()) append(c)
            }
        }
    }

    private fun median(values: List<Long>): Long {
        val sorted = values.sorted()
        return if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2L
        }
    }
}
