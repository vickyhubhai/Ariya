/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.lrcred

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * lrc.red matching, against what its host actually returned (fixtures ported from
 * BitChord's LrcRedTest). Covers search parsing, the version-aware best() matcher,
 * and the ISRC -> document path guard. No network is used; these are pure.
 */
class LrcRedTest {
    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    private val bohemianSearch = """
        {"hits":[
        {"isrc":"GBUM71100986","title":"Bohemian Rhapsody (Operatic Section / 2011 A Cappella Mix)",
         "artist":"Queen","album":"Queen 40","year":1975,
         "duration":64.969,"cover":"https://lrc.red/s/GBUM71100986.webp"},
        {"isrc":"GBUM71029604","title":"Bohemian Rhapsody (Remastered 2011)","artist":"Queen",
         "album":"A Night at the Opera","year":1975,"duration":356.52,
         "cover":"https://lrc.red/s/GBUM71029604.webp"},
        {"isrc":"GBCEG0100046","title":"Bohemian Rhapsody (Live)","artist":"Queen","album":"Live Killers",
         "year":1979,"duration":352.04,"cover":"https://lrc.red/s/GBCEG0100046.webp","color":"#d3714d"}
        ],"next":"p24"}
    """.trimIndent()

    private val tumHiHoSearch = """
        {"hits":[
        {"isrc":"INS181303031","title":"Tum Hi Ho (From \"Aashiqui 2\")","artist":"Arijit Singh",
         "album":"Aashiqui 2","year":2013,"duration":261.974},
        {"isrc":"INS181303860","title":"Tum Hi Ho (Remix)","artist":"Arijit Singh","duration":237.338},
        {"isrc":"GB8KE2422340","title":"Tum Hi Ho","artist":"Imazee","duration":163.699}
        ],"next":null}
    """.trimIndent()

    private fun hits(raw: String) = json.decodeFromString<LrcRed.Response>(raw).hits!!

    @Test
    fun readsASearchPage() {
        val response = json.decodeFromString<LrcRed.Response>(bohemianSearch)
        assertEquals(3, response.hits!!.size)
        assertEquals("p24", response.next)
        assertEquals(356.52, response.hits!![1].duration!!, 0.0)
    }

    @Test
    fun skipsTheACappellaMixTheSearchRanksFirst() {
        val hit = LrcRed.best(hits(bohemianSearch), "Bohemian Rhapsody", "Queen", 355_000)
        assertEquals("GBUM71029604", hit?.isrc)
    }

    @Test
    fun aLiveCutCloseInLengthIsNotTheStudioRecording() {
        val live = LrcRed.best(hits(bohemianSearch), "Bohemian Rhapsody (Live)", "Queen", 352_000)
        assertEquals("GBCEG0100046", live?.isrc)
        assertNull(LrcRed.best(hits(bohemianSearch), "Bohemian Rhapsody", "Queen", 352_000))
    }

    @Test
    fun aSoundtrackCreditAndSharedArtistAreEnough() {
        val hit = LrcRed.best(hits(tumHiHoSearch), "Tum Hi Ho", "Mithoon, Arijit Singh", 262_000)
        assertEquals("INS181303031", hit?.isrc)
    }

    @Test
    fun sameTitleBySomebodyElseIsNotAMatch() {
        assertNull(LrcRed.best(hits(tumHiHoSearch), "Tum Hi Ho", "Imazee Fan", 163_000))
        assertNull(LrcRed.best(hits(tumHiHoSearch), "Tum Hi Ho", "Arijit Singh", 200_000))
    }

    @Test
    fun onlyAWellFormedIsrcBecomesAPath() {
        assertEquals("https://lrc.red/s/GBUM71029604.ttml", LrcRed.documentUrl(" gbum71029604 "))
        assertNull(LrcRed.documentUrl("../search.json?q=x"))
        assertNull(LrcRed.documentUrl(""))
    }
}
