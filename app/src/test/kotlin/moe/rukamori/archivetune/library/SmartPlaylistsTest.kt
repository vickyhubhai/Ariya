package moe.rukamori.archivetune.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.TimeZone

class SmartPlaylistsTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val now = Instant.parse("2026-01-15T12:00:00Z").toEpochMilli()
    private val day = 24L * 60L * 60L * 1000L

    private fun song(
        id: String,
        title: String = "Song $id",
        artist: String = "Artist $id",
        album: String? = null,
    ) = SmartPlaylistSong(id = id, title = title, artist = artist, albumName = album)

    private fun play(
        song: SmartPlaylistSong,
        daysAgo: Long,
    ) = SmartPlaylistPlay(song = song, playedAtMs = now - daysAgo * day)

    private fun facts(
        history: List<SmartPlaylistPlay> = emptyList(),
        liked: List<SmartPlaylistSong> = emptyList(),
        downloaded: List<SmartPlaylistSong> = emptyList(),
        lossless: Set<String> = emptySet(),
        playlistSongs: List<SmartPlaylistSong> = emptyList(),
    ) = SmartPlaylistFacts(
        history = history,
        liked = liked,
        downloaded = downloaded,
        losslessIds = lossless,
        playlistSongs = playlistSongs,
    )

    @Test
    fun `history source only keeps played songs`() {
        val played = song("a")
        val liked = song("b")
        val rules = SmartRules(from = SmartSource.HISTORY, limit = null)
        val picked = SmartPlaylists.songs(rules, facts(history = listOf(play(played, 1)), liked = listOf(liked)), now, zone = utc)
        assertEquals(listOf("a"), picked.map { it.id })
    }

    @Test
    fun `liked and downloads sources use their own sets`() {
        val a = song("a")
        val b = song("b")
        val data = facts(liked = listOf(a), downloaded = listOf(b))
        assertEquals(listOf("a"), SmartPlaylists.songs(SmartRules(from = SmartSource.LIKED), data, now, zone = utc).map { it.id })
        assertEquals(listOf("b"), SmartPlaylists.songs(SmartRules(from = SmartSource.DOWNLOADS), data, now, zone = utc).map { it.id })
    }

    @Test
    fun `everything source includes playlist songs`() {
        val a = song("a")
        val b = song("b")
        val picked =
            SmartPlaylists.songs(
                SmartRules(from = SmartSource.EVERYTHING, sort = SmartSort.TITLE, limit = null),
                facts(history = listOf(play(a, 1)), playlistSongs = listOf(b)),
                now,
                zone = utc,
            )
        assertEquals(setOf("a", "b"), picked.map { it.id }.toSet())
    }

    @Test
    fun `plays rule counts only plays inside its window`() {
        val a = song("a")
        val b = song("b")
        val data =
            facts(
                history =
                    listOf(
                        play(a, 1),
                        play(a, 2),
                        play(a, 20),
                        play(b, 1),
                    ),
            )
        val picked = SmartPlaylists.songs(SmartRules(from = SmartSource.HISTORY, conditions = listOf(SmartRule.Plays(3, 7))), data, now, zone = utc)
        assertEquals(emptyList<String>(), picked.map { it.id })
        val pickedEver = SmartPlaylists.songs(SmartRules(from = SmartSource.HISTORY, conditions = listOf(SmartRule.Plays(3, null))), data, now, zone = utc)
        assertEquals(listOf("a"), pickedEver.map { it.id })
    }

    @Test
    fun `not played for matches never played and long unplayed`() {
        val a = song("a")
        val b = song("b")
        val c = song("c")
        val data = facts(history = listOf(play(a, 1), play(b, 100)), liked = listOf(a, b, c))
        val picked =
            SmartPlaylists.songs(
                SmartRules(from = SmartSource.LIKED, conditions = listOf(SmartRule.NotPlayedFor(90)), limit = null),
                data,
                now,
                zone = utc,
            )
        assertEquals(setOf("b", "c"), picked.map { it.id }.toSet())
    }

    @Test
    fun `new within uses first seen and ignores never played`() {
        val a = song("a")
        val b = song("b")
        val c = song("c")
        val data = facts(history = listOf(play(a, 1), play(a, 3), play(b, 40)), liked = listOf(c))
        val picked =
            SmartPlaylists.songs(
                SmartRules(from = SmartSource.EVERYTHING, conditions = listOf(SmartRule.NewWithin(7)), limit = null),
                data,
                now,
                zone = utc,
            )
        assertEquals(listOf("a"), picked.map { it.id })
    }

    @Test
    fun `all requires every rule while any requires one`() {
        val a = song("a")
        val b = song("b")
        val data = facts(liked = listOf(a), downloaded = listOf(b), lossless = setOf("b"))
        val all =
            SmartPlaylists.songs(
                SmartRules(
                    from = SmartSource.EVERYTHING,
                    match = SmartMatch.ALL,
                    conditions = listOf(SmartRule.Liked, SmartRule.Lossless),
                    limit = null,
                ),
                data,
                now,
                zone = utc,
            )
        assertTrue(all.isEmpty())
        val any =
            SmartPlaylists.songs(
                SmartRules(
                    from = SmartSource.EVERYTHING,
                    match = SmartMatch.ANY,
                    conditions = listOf(SmartRule.Liked, SmartRule.Lossless),
                    limit = null,
                ),
                data,
                now,
                zone = utc,
            )
        assertEquals(setOf("a", "b"), any.map { it.id }.toSet())
    }

    @Test
    fun `artist rule folds accents and case`() {
        val song = song("a", artist = "Beyoncé")
        val picked =
            SmartPlaylists.songs(
                SmartRules(from = SmartSource.EVERYTHING, conditions = listOf(SmartRule.Artist("beyonce")), limit = null),
                facts(liked = listOf(song)),
                now,
                zone = utc,
            )
        assertEquals(listOf("a"), picked.map { it.id })
    }

    @Test
    fun `blank artist rule asks nothing`() {
        val a = song("a", artist = "One")
        val b = song("b", artist = "Two")
        val picked =
            SmartPlaylists.songs(
                SmartRules(from = SmartSource.EVERYTHING, conditions = listOf(SmartRule.Artist("   ")), limit = null),
                facts(liked = listOf(a, b)),
                now,
                zone = utc,
            )
        assertEquals(2, picked.size)
    }

    @Test
    fun `most played sorts by count then last played and honours limit`() {
        val a = song("a")
        val b = song("b")
        val c = song("c")
        val data = facts(history = listOf(play(a, 3), play(b, 1), play(b, 2), play(c, 5)))
        val picked =
            SmartPlaylists.songs(
                SmartRules(from = SmartSource.HISTORY, sort = SmartSort.MOST_PLAYED, limit = 2),
                data,
                now,
                zone = utc,
            )
        assertEquals(listOf("b", "a"), picked.map { it.id })
    }

    @Test
    fun `longest unplayed puts never played first`() {
        val a = song("a")
        val b = song("b")
        val c = song("c")
        val data = facts(history = listOf(play(a, 1), play(b, 9)), liked = listOf(c))
        val picked =
            SmartPlaylists.songs(
                SmartRules(from = SmartSource.EVERYTHING, sort = SmartSort.LONGEST_UNPLAYED, limit = null),
                data,
                now,
                zone = utc,
            )
        assertEquals(listOf("c", "b", "a"), picked.map { it.id })
    }

    @Test
    fun `title sort is alphabetical and limit null keeps everything`() {
        val data = facts(liked = listOf(song("c", title = "Charlie"), song("a", title = "Alpha"), song("b", title = "Bravo")))
        val picked =
            SmartPlaylists.songs(
                SmartRules(from = SmartSource.LIKED, sort = SmartSort.TITLE, limit = null),
                data,
                now,
                zone = utc,
            )
        assertEquals(listOf("Alpha", "Bravo", "Charlie"), picked.map { it.title })
    }

    @Test
    fun `shuffle is stable within a day and changes the next day`() {
        val songs = (1..12).map { song("s$it", title = "Song $it") }
        val data = facts(liked = songs)
        val rules = SmartRules(from = SmartSource.LIKED, sort = SmartSort.SHUFFLE, limit = null)
        val morning = SmartPlaylists.songs(rules, data, now, zone = utc)
        val evening = SmartPlaylists.songs(rules, data, now + 8L * 60L * 60L * 1000L, zone = utc)
        val tomorrow = SmartPlaylists.songs(rules, data, now + day, zone = utc)
        assertEquals(morning.map { it.id }, evening.map { it.id })
        assertNotEquals(morning.map { it.id }, tomorrow.map { it.id })
    }

    @Test
    fun `contradictory rules are detected`() {
        val rules =
            SmartRules(
                conditions = listOf(SmartRule.Plays(1, 7), SmartRule.NotPlayedFor(30)),
            )
        assertTrue(rules.contradictory)
        assertFalse(rules.copy(match = SmartMatch.ANY).contradictory)
        assertFalse(rules.copy(conditions = listOf(SmartRule.Plays(1, 7))).contradictory)
    }

    @Test
    fun `presets are usable and unique`() {
        assertTrue(SmartPlaylists.presets.isNotEmpty())
        assertEquals(SmartPlaylists.presets.size, SmartPlaylists.presets.map { it.id }.toSet().size)
        assertEquals(SmartPlaylists.presets.size, SmartPlaylists.presets.map { it.name }.toSet().size)
        SmartPlaylists.presets.forEach { preset ->
            assertTrue(preset.name.isNotBlank())
            assertFalse(preset.rules.contradictory)
        }
    }

    @Test
    fun `artists ranks most played first and splits featured artists`() {
        val data =
            facts(
                history =
                    listOf(
                        play(song("a", artist = "Main, Guest"), 1),
                        play(song("b", artist = "Main"), 2),
                    ),
                liked = listOf(song("c", artist = "Liked")),
            )
        val artists = SmartPlaylists.artists(data)
        assertEquals("Main", artists.first())
        assertTrue("Guest" in artists)
        assertTrue("Liked" in artists)
    }

    @Test
    fun `json round trip keeps rules and ignores unknown keys`() {
        val playlist =
            SmartPlaylist(
                id = "p1",
                name = "Mine",
                rules =
                    SmartRules(
                        from = SmartSource.DOWNLOADS,
                        match = SmartMatch.ANY,
                        conditions = listOf(SmartRule.Plays(2, 14), SmartRule.Artist("Beyoncé"), SmartRule.Lossless),
                        sort = SmartSort.SHUFFLE,
                        limit = 25,
                    ),
            )
        val encoded = SmartPlaylistJson.encode(listOf(playlist))
        assertEquals(listOf(playlist), SmartPlaylistJson.decode(encoded))
        assertEquals(emptyList<SmartPlaylist>(), SmartPlaylistJson.decode("not json"))
        assertEquals(emptyList<SmartPlaylist>(), SmartPlaylistJson.decode(null))
        val withUnknown = encoded.replace("\"name\":\"Mine\"", "\"name\":\"Mine\",\"future\":true")
        assertEquals(listOf(playlist), SmartPlaylistJson.decode(withUnknown))
    }
}
