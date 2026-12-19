package moe.rukamori.archivetune.home.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.TimeZone

class ListeningIntelligenceTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun at(year: Int, month: Int, day: Int, hour: Int): Long =
        LocalDateTime.of(year, month, day, hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun record(songId: String, artist: String, playedAtMs: Long, listenedMs: Long = 180_000L) =
        ListenRecord(
            songId = songId,
            artist = artist,
            playedAtMs = playedAtMs,
            listenedMs = listenedMs,
            durationMs = 200_000L,
        )

    @Test
    fun `daylist needs at least eight songs in the current part`() {
        val now = at(2026, 1, 12, 10) // Monday, morning part
        val few = (0 until 5).map { record("s$it", "Artist $it", at(2026, 1, 5, 9)) }
        assertNull(Daylist.build(few, nowMs = now, zone = utc, locale = Locale.US))
    }

    @Test
    fun `daylist ranks same-part songs and titles by weekday`() {
        val now = at(2026, 1, 12, 10)
        val records =
            buildList {
                // 10 distinct songs played mornings last week, one played 5 times.
                for (i in 0 until 10) {
                    repeat(if (i == 0) 5 else 1) {
                        add(record("song$i", "Artist $i", at(2026, 1, 5, 9)))
                    }
                }
                // Evening plays must not leak into the morning daylist.
                repeat(20) { add(record("evening", "Night Owl", at(2026, 1, 5, 19))) }
            }
        val mix = Daylist.build(records, nowMs = now, zone = utc, locale = Locale.US)
        assertNotNull(mix)
        mix!!
        assertTrue(mix.title.contains("Monday"))
        assertTrue(mix.title.contains("morning", ignoreCase = true))
        assertEquals(10, mix.songIds.size)
        assertTrue("evening" !in mix.songIds)
        // The most-played morning song leads the pre-turn chunk order's source ranking:
        // it is present (turning only rearranges within thirds).
        assertTrue("song0" in mix.songIds)
    }

    @Test
    fun `day streak counts consecutive days ending today`() {
        val now = at(2026, 1, 12, 12)
        val records =
            listOf(
                record("a", "A", at(2026, 1, 10, 9)),
                record("b", "B", at(2026, 1, 11, 9)),
                record("c", "C", at(2026, 1, 12, 9)),
                record("d", "D", at(2026, 1, 5, 9)),
            )
        assertEquals(3, Streaks.dayStreak(records, now, utc))
        val badges = Streaks.badges(records, nowMs = now, zone = utc)
        assertTrue(badges.any { it is Streaks.Badge.DayStreak && it.days == 3 })
    }

    @Test
    fun `broken streak resets`() {
        val now = at(2026, 1, 12, 12)
        val records =
            listOf(
                record("a", "A", at(2026, 1, 9, 9)),
                record("b", "B", at(2026, 1, 12, 8)),
            )
        assertEquals(1, Streaks.dayStreak(records, now, utc))
    }

    @Test
    fun `main artist splits collaborations`() {
        assertEquals("A", mainArtistName("A, B & C"))
        assertEquals("A", mainArtistName("A & B"))
        assertEquals("Solo", mainArtistName("Solo"))
    }
}
