/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Daylist & listening streaks adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.home.intelligence

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

data class ListenRecord(
    val songId: String,
    val artist: String,
    val playedAtMs: Long,
    val listenedMs: Long,
    val durationMs: Long,
)

fun mainArtistName(artist: String): String =
    artist.substringBefore(",").substringBefore(" & ").trim()

object Daylist {
    const val ID = "daylist"
    private const val MIN_SONGS = 8
    private const val MAX_SONGS = 40
    private const val DAY = 24 * 60 * 60 * 1000L

    enum class Part(val label: String, val hours: IntRange) {
        EARLY("early morning", 5..7),
        MORNING("morning", 8..11),
        AFTERNOON("afternoon", 12..15),
        EVENING("evening", 16..19),
        NIGHT("night", 20..23),
        LATE("late night", 0..4),
        ;

        companion object {
            fun of(hour: Int): Part = entries.first { hour in it.hours }
        }
    }

    data class Mix(
        val title: String,
        val subtitle: String,
        val songIds: List<String>,
    )

    fun partAt(nowMs: Long, zone: TimeZone = TimeZone.getDefault()): Part =
        Part.of(Calendar.getInstance(zone).apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY))

    fun build(
        allRecords: List<ListenRecord>,
        genreOf: (artist: String) -> String? = { null },
        nowMs: Long = System.currentTimeMillis(),
        zone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.getDefault(),
    ): Mix? {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = nowMs }
        val part = Part.of(cal.get(Calendar.HOUR_OF_DAY))
        val weekday = cal.get(Calendar.DAY_OF_WEEK)
        val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        val nightOf = if (part == Part.LATE) (weekday + 5) % 7 + 1 else weekday

        val weight = HashMap<String, Double>()
        val first = HashMap<String, ListenRecord>()
        for (r in allRecords) {
            cal.timeInMillis = r.playedAtMs
            val p = Part.of(cal.get(Calendar.HOUR_OF_DAY))
            if (p != part) continue
            val d = cal.get(Calendar.DAY_OF_WEEK).let { if (p == Part.LATE) (it + 5) % 7 + 1 else it }
            val w = (if (d == nightOf) 2.0 else 1.0) * (if (nowMs - r.playedAtMs <= 60 * DAY) 1.5 else 1.0)
            weight[r.songId] = (weight[r.songId] ?: 0.0) + w
            first.putIfAbsent(r.songId, r)
        }
        if (weight.size < MIN_SONGS) return null
        val ranked = weight.entries.sortedByDescending { it.value }.map { first.getValue(it.key) }

        val genres = HashMap<String, Double>()
        ranked.forEach { r ->
            mainArtistName(r.artist).takeIf { it.isNotBlank() }?.let(genreOf)?.let { g ->
                genres[g] = (genres[g] ?: 0.0) + weight.getValue(r.songId)
            }
        }
        val top = genres.entries.sortedByDescending { it.value }.map { it.key }.take(2)
        val dayName = Calendar.getInstance(zone).apply { set(Calendar.DAY_OF_WEEK, nightOf) }
            .getDisplayName(Calendar.DAY_OF_WEEK, Calendar.LONG, locale) ?: ""
        val time = "$dayName ${part.label}".trim()
        val title = when (top.size) {
            0 -> time.replaceFirstChar { it.titlecase(locale) }
            1 -> "${top[0]}, $time"
            else -> "${top[0]} and ${top[1]}, $time"
        }
        val songs = turned(ranked.map { it.songId }, dayKey * 10 + part.ordinal).take(MAX_SONGS)
        return Mix(title, "Your daylist · it changes through the day", songs)
    }

    private fun turned(songs: List<String>, seed: Int): List<String> {
        val r = Random(seed)
        val third = ((songs.size + 2) / 3).coerceAtLeast(1)
        return songs.chunked(third).flatMap { it.shuffled(r) }
    }
}

object Streaks {
    private const val COUNTS_MS = 30_000L
    private const val DAY = 24 * 60 * 60 * 1000L
    private val HOURS = listOf(1, 5, 10, 25, 50, 100, 250, 500)

    sealed class Badge {
        data class DayStreak(val days: Int) : Badge()
        data class NewArtists(val count: Int) : Badge()
        data class ArtistHours(val artist: String, val hours: Int) : Badge()
    }

    fun badges(records: List<ListenRecord>, nowMs: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): List<Badge> {
        val plays = records.filter { it.listenedMs >= COUNTS_MS || it.listenedMs == 0L }
        if (plays.isEmpty()) return emptyList()
        val out = mutableListOf<Badge>()
        dayStreak(plays, nowMs, zone).takeIf { it >= 2 }?.let { out += Badge.DayStreak(it) }

        val firstHeard = HashMap<String, Long>()
        plays.forEach { r ->
            val a = mainArtistName(r.artist).takeIf { it.isNotBlank() } ?: return@forEach
            firstHeard[a] = minOf(firstHeard[a] ?: Long.MAX_VALUE, r.playedAtMs)
        }
        val historyStart = plays.minOf { it.playedAtMs }
        if (nowMs - historyStart > 14 * DAY) {
            firstHeard.count { it.value >= nowMs - 7 * DAY }.takeIf { it >= 2 }?.let { out += Badge.NewArtists(it) }
        }

        val weekAgo = nowMs - 7 * DAY
        plays.groupBy { mainArtistName(it.artist) }.filterKeys { it.isNotBlank() }.mapNotNull { (artist, list) ->
            val total = list.sumOf { listened(it) }
            val before = list.filter { it.playedAtMs < weekAgo }.sumOf { listened(it) }
            HOURS.lastOrNull { h -> total >= h * 3_600_000L && before < h * 3_600_000L }?.let { Badge.ArtistHours(artist, it) }
        }.sortedByDescending { it.hours }.firstOrNull()?.let { out += it }
        return out
    }

    fun dayStreak(records: List<ListenRecord>, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(zone)
        fun dayOf(t: Long): Int {
            cal.timeInMillis = t
            return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        }
        val days = records.mapTo(HashSet()) { dayOf(it.playedAtMs) }
        var t = nowMs
        if (dayOf(t) !in days) t -= DAY
        var n = 0
        while (dayOf(t) in days) {
            n++
            t -= DAY
        }
        return n
    }

    private fun listened(r: ListenRecord): Long =
        if (r.listenedMs > 0) r.listenedMs else r.durationMs.takeIf { it > 0 } ?: 180_000L
}
