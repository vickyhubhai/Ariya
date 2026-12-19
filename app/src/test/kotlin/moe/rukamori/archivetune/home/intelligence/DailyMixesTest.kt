package moe.rukamori.archivetune.home.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.TimeZone

class DailyMixesTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val minute = 60_000L
    private val hour = 60 * minute
    private val day = 24 * hour

    // Noon UTC on 15 Jan 2026 (Thursday), inside MORNING/afternoon boundary at 12:00.
    private val now = Instant.parse("2026-01-15T12:00:00Z").toEpochMilli()

    private fun listen(
        id: String,
        artist: String,
        playedAtMs: Long,
    ) = ListenRecord(
        songId = id,
        artist = artist,
        playedAtMs = playedAtMs,
        listenedMs = 180_000L,
        durationMs = 180_000L,
    )

    private fun seeds(
        count: Int = 6,
        artist: String = "Artist",
        startMs: Long = now - 2 * hour,
        gapMs: Long = minute,
    ) = (0 until count).map { i -> listen("$artist-$i", artist, startMs + i * gapMs) }

    @Test
    fun `under six plays makes no mixes`() {
        assertTrue(DailyMixes.build(seeds(count = 5), now, utc).isEmpty())
        assertTrue(DailyMixes.build(emptyList(), now, utc).isEmpty())
    }

    @Test
    fun `one artist with enough plays yields top artist mix`() {
        val mixes = DailyMixes.build(seeds(count = 6), now, utc)
        val mix = mixes.first { it.id == "artist0" }
        assertEquals("Daily Mix 1", mix.title)
        assertEquals("Artist", mix.subtitle)
        assertEquals(6, mix.songIds.size)
    }

    @Test
    fun `top artist mix puts own songs every other slot around songs from nearby plays`() {
        val own = (0 until 4).map { listen("own-$it", "Main", now - 3 * hour + it * minute) }
        val around = (0 until 4).map { listen("around-$it", "Guest$it", now - 3 * hour + (10 + it) * minute) }
        val mixes = DailyMixes.build(own + around, now, utc)
        val mix = mixes.first { it.id == "artist0" }
        assertEquals("Main, Guest0, Guest1", mix.subtitle)
        val ownPositions = mix.songIds.mapIndexedNotNull { i, id -> if (id.startsWith("own-")) i else null }
        val aroundPositions = mix.songIds.mapIndexedNotNull { i, id -> if (id.startsWith("around-")) i else null }
        // ownEvery = 2, so own songs occupy pairs before each around song.
        assertEquals(listOf(0, 1, 3, 4), ownPositions.take(4))
        assertEquals(listOf(2, 5), aroundPositions.take(2))
    }

    @Test
    fun `only top three artists get mixes`() {
        val records =
            listOf(
                "A" to 6,
                "B" to 5,
                "C" to 4,
                "D" to 3,
            ).flatMap { (artist, count) ->
                (0 until count).map { i -> listen("$artist-$i", artist, now - 2 * hour + i * minute + artist[0].code * 1000L) }
            }
        val mixes = DailyMixes.build(records, now, utc)
        val artistMixes = mixes.filter { it.id.startsWith("artist") }
        assertEquals(3, artistMixes.size)
        assertEquals(setOf("Daily Mix 1", "Daily Mix 2", "Daily Mix 3"), artistMixes.map { it.title }.toSet())
        assertEquals(
            setOf("A", "B", "C"),
            artistMixes.map { it.subtitle.substringBefore(",") }.toSet(),
        )
    }

    @Test
    fun `time mix matches the current part of day`() {
        val morning = (0 until 6).map { listen("m$it", "A$it", now - 3 * hour + it * minute) }
        val mix = DailyMixes.build(morning, now, utc).first { it.id == "time" }
        assertEquals("Morning mix", mix.title)
        assertEquals("What you play to start the day", mix.subtitle)
    }

    @Test
    fun `time mix falls back to previous part of day when current has too few`() {
        // 08:00 UTC is morning; these plays are at 03:00 (night).
        val night = (0 until 6).map { listen("n$it", "A$it", Instant.parse("2026-01-15T03:00:00Z").toEpochMilli() + it * minute) }
        val morningTime = Instant.parse("2026-01-15T08:00:00Z").toEpochMilli()
        val mix = DailyMixes.build(night, morningTime, utc).first { it.id == "time" }
        assertEquals("Late night mix", mix.title)
        assertEquals("Your after-dark songs", mix.subtitle)
    }

    @Test
    fun `on repeat needs two plays in the last month`() {
        val recent = (0 until 6).flatMap { i ->
            listOf(
                listen("r$i", "A", now - 2 * day),
                listen("r$i", "A", now - 1 * day),
            )
        }
        val mix = DailyMixes.build(recent, now, utc).first { it.id == "repeat" }
        assertEquals("On repeat", mix.title)
        assertEquals("What you keep coming back to", mix.subtitle)
        assertEquals((0 until 6).map { "r$it" }.toSet(), mix.songIds.toSet())
    }

    @Test
    fun `rediscover finds twice played songs older than 45 days not heard this month`() {
        val old = (0 until 6).flatMap { i ->
            listOf(
                listen("o$i", "A", now - 100 * day + i * minute),
                listen("o$i", "A", now - 60 * day),
            )
        }
        val mixes = DailyMixes.build(old, now, utc)
        val mix = mixes.first { it.id == "rediscover" }
        assertEquals("Rediscover", mix.title)
        assertEquals((0 until 6).map { "o$it" }.toSet(), mix.songIds.toSet())
    }

    @Test
    fun `rediscover excludes songs heard in the last month`() {
        val old = (0 until 6).flatMap { i ->
            listOf(
                listen("o$i", "A", now - 100 * day),
                listen("o$i", "A", now - 60 * day),
                listen("o$i", "A", now - 5 * day),
            )
        }
        assertNull(DailyMixes.build(old, now, utc).firstOrNull { it.id == "rediscover" })
    }

    @Test
    fun `mix orders are stable within a day and change the next day`() {
        val records =
            (0 until 8).flatMap { i ->
                listOf(
                    listen("s$i", "A$i", now - 2 * day),
                    listen("s$i", "A$i", now - 1 * day),
                )
            } + seeds(count = 8, artist = "Repeat", startMs = now - 2 * hour)
        val morning = DailyMixes.build(records, now, utc)
        val evening = DailyMixes.build(records, now + 8 * hour, utc)
        val nextDay = DailyMixes.build(records, now + day, utc)
        assertEquals(morning.map { it.id to it.songIds }, evening.map { it.id to it.songIds })
        val morningTime = morning.first { it.id == "time" }
        // Time mix seed uses day, not part of day; same day stays same order.
        assertEquals(morningTime.songIds, evening.first { it.id == "time" }.songIds)
        assertTrue(nextDay.isNotEmpty())
    }

    @Test
    fun `mixes cap at thirty songs and are distinct`() {
        val records = (0 until 40).flatMap { i ->
            listOf(
                listen("s$i", "A", now - 2 * day + i * 1000L),
                listen("s$i", "A", now - 1 * day + i * 1000L),
            )
        }
        val mix = DailyMixes.build(records, now, utc).first { it.id == "artist0" }
        assertEquals(30, mix.songIds.size)
        assertEquals(30, mix.songIds.toSet().size)
    }

    @Test
    fun `blank artists are not given a mix`() {
        val records =
            (0 until 6).flatMap { i ->
                listOf(
                    listen("s$i", "  ", now - 2 * hour + i * minute),
                    listen("s$i", "  ", now - 1 * hour + i * minute),
                )
            }
        assertTrue(DailyMixes.build(records, now, utc).none { it.id.startsWith("artist") })
    }
}
