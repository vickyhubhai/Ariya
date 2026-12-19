/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.bini

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Bini response parsing (fixture modelled on a lyrics-api.binimum.org search
 * result). Pure; no network.
 */
class BiniLyricsTest {
    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    private val sample = """
        {"total":1,"source":"HIT-EXACT","results":[
          {"track_name":"Bohemian Rhapsody","artist_name":"Queen","album_name":"A Night at the Opera",
           "duration":355,"isrc":"GBUM71029604","timing_type":"word",
           "lyricsUrl":"https://lrc.red/s/GBUM71029604.ttml"}
        ]}
    """.trimIndent()

    @Test
    fun parsesSearchResultWithLyricsUrl() {
        val response = json.decodeFromString<BiniLyrics.Response>(sample)
        assertEquals(1, response.total)
        val hit = response.results!!.first()
        assertEquals("GBUM71029604", hit.isrc)
        assertEquals("https://lrc.red/s/GBUM71029604.ttml", hit.lyricsUrl)
    }

    @Test
    fun emptyResultsHasNoHit() {
        val response = json.decodeFromString<BiniLyrics.Response>("""{"total":0,"results":[]}""")
        assertNull(response.results?.firstOrNull())
    }

    @Test
    fun matchesTheStudioCutInsteadOfTheLiveVersion() {
        val live =
            BiniLyrics.Hit(
                trackName = "Bohemian Rhapsody (Live)",
                artistName = "Queen",
                duration = 355,
                isrc = "GBUM71029604",
                lyricsUrl = "https://lrc.red/s/GBUM71029604.ttml",
            )
        val studio =
            live.copy(
                trackName = "Bohemian Rhapsody",
                isrc = "GBUM71029605",
                lyricsUrl = "https://lrc.red/s/GBUM71029605.ttml",
            )
        val match = BiniLyrics.best(listOf(live, studio), "Bohemian Rhapsody", "Queen", 355)
        assertEquals("GBUM71029605", match?.isrc)
    }

    @Test
    fun rejectsWrongArtistDurationAndInvalidDocument() {
        val hit =
            BiniLyrics.Hit(
                trackName = "Bohemian Rhapsody",
                artistName = "Queen",
                duration = 355,
                isrc = "GBUM71029604",
                lyricsUrl = "https://lrc.red/s/GBUM71029604.ttml",
            )
        assertNull(BiniLyrics.best(listOf(hit), "Bohemian Rhapsody", "Someone Else", 355))
        assertNull(BiniLyrics.best(listOf(hit), "Bohemian Rhapsody", "Queen", 500))
        assertNull(
            BiniLyrics.best(
                listOf(hit.copy(isrc = "bad", lyricsUrl = "https://example.invalid/s/x.ttml")),
                "Bohemian Rhapsody",
                "Queen",
                355,
            ),
        )
    }
}
