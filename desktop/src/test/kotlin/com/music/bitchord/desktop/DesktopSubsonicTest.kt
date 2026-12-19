package com.music.bitchord.desktop

import com.music.bitchord.data.model.durationMillis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the Subsonic port can be asked without a server answering: how an address becomes a target,
 * how an account becomes a signature, and how a `search3` answer becomes the rows the rest of the
 * app walks over.
 *
 * The requests are left to the servers that receive them. What is pinned here is what this app
 * decides on its own, and what fails quietly when it is wrong: a token made with one salt and sent
 * with another gets every request refused as an unknown user, and a row that does not carry its
 * server's address gets its stream looked for on the wrong machine.
 */
class DesktopSubsonicTest {

    @Test
    fun `the token is the password and the salt, hashed in that order`() {
        // The digests below were computed with .NET's MD5, not with this file's own code, so a
        // change in what gets hashed is caught rather than agreed with.
        assertEquals("8bb986348e33f54b5aa9858d0d5b749b", DesktopSubsonic.token("mygoodpassword", "C5o6Faoi36nVKGae"))
        assertEquals("7600940f0a03c5bd5564126c7cd9080e", DesktopSubsonic.token("sesame", "abc123"))
    }

    @Test
    fun `the password comes first, and swapping the two is a different signature`() {
        assertNotEquals(DesktopSubsonic.token("ab", "cd"), DesktopSubsonic.token("cd", "ab"))
    }

    @Test
    fun `a token is lowercase hex, which is what the server compares it as`() {
        val token = DesktopSubsonic.token("sesame", "abc123")
        assertEquals(32, token.length)
        assertTrue(token.all { it in '0'..'9' || it in 'a'..'f' }, token)
    }

    @Test
    fun `an address typed as a hostname becomes a server on the local network`() {
        // The way a listener writes the box in their own house: no scheme, and often a trailing
        // slash off a browser's address bar. Subsonic servers are plain HTTP far more often than
        // not, which is the opposite of the assumption Maloja's address is read under.
        assertEquals("http://nas.local:4533", DesktopSubsonic.normalizeServer("nas.local:4533"))
        assertEquals("http://nas.local:4533", DesktopSubsonic.normalizeServer("  nas.local:4533/  "))
    }

    @Test
    fun `a scheme the listener chose is not overwritten`() {
        assertEquals("https://music.example.com", DesktopSubsonic.normalizeServer("https://music.example.com"))
        assertEquals("http://localhost:4533", DesktopSubsonic.normalizeServer("http://localhost:4533"))
        assertEquals("https://music.example.com/subsonic", DesktopSubsonic.normalizeServer("https://music.example.com/subsonic/"))
    }

    @Test
    fun `nothing typed stays nothing, so the sheet can refuse it`() {
        assertEquals("", DesktopSubsonic.normalizeServer("   "))
        assertEquals("", DesktopSubsonic.normalizeServer("/"))
    }

    @Test
    fun `a row carries the server it came from, and only that server's rows parse`() {
        val key = DesktopSubsonic.trackKey("my-navidrome", "af-1mzx8h3p")
        val ref = DesktopSubsonic.parseTrack(key)
        assertEquals("my-navidrome", ref?.sourceId)
        assertEquals("af-1mzx8h3p", ref?.trackId)

        // Two servers holding the same file id are two rows, which is the whole reason the address
        // of the server is part of the id at all.
        assertNotEquals(
            DesktopSubsonic.parseTrack(DesktopSubsonic.trackKey("other", "af-1mzx8h3p")),
            ref,
        )

        // Another source's row is not this one's to read.
        assertNull(DesktopSubsonic.parseTrack("jiosaavn:abc"))
        assertNull(DesktopSubsonic.parseTrack("d41d8cd98f00b204e9800998ecf8427e"))
        assertNull(DesktopSubsonic.parseTrack("subsonic:"))
        assertNull(DesktopSubsonic.parseTrack("subsonic:noseparator"))
    }

    @Test
    fun `a track id that holds a colon survives the round trip`() {
        // Ampache and some gonic layouts hand back ids with colons in them; a separator that is
        // another colon would cut the track id in half at the first one.
        val ref = DesktopSubsonic.parseTrack(DesktopSubsonic.trackKey("s1", "af:3:9"))
        assertEquals("s1", ref?.sourceId)
        assertEquals("af:3:9", ref?.trackId)
    }

    @Test
    fun `the token sent with a request belongs to the salt sent with it`() {
        val account = DesktopSubsonic.Account("https://signed.example.com", "my name", "sesame")
        val parts = DesktopSubsonic.signedQuery(account).split('&').associate { part ->
            part.substringBefore('=').to(part.substringAfter('=', ""))
        }
        assertEquals("my%20name", parts["u"], "the account went on the wire as it was typed")
        assertEquals("1.16.1", parts["v"])
        assertEquals("ariya", parts["c"])
        assertEquals("json", parts["f"])
        // The pairing, which is the part a server checks and a careless port gets wrong.
        assertEquals(DesktopSubsonic.token("sesame", parts.getValue("s")), parts["t"])
        assertTrue(parts.getValue("s").isNotBlank(), "no salt, so nothing to sign with")
    }

    @Test
    fun `one account keeps one signature until it is edited`() {
        val saved = DesktopSourceConfig(
            "navidrome",
            DesktopSourceKind.SUBSONIC,
            baseUrl = "stable.example.com",
            username = "root",
            password = "sesame",
        )
        // The account taken from the config rather than typed out again by hand, so what is being
        // checked is that forgetting a config reaches the signature the app actually signs with.
        val account = checkNotNull(DesktopSubsonic.accountOf(saved))
        val first = DesktopSubsonic.signedQuery(account)
        assertEquals(first, DesktopSubsonic.signedQuery(account), "a cover url that changes never gets cached")

        // Saving an edited entry says the account may no longer be the one selected, and the next
        // request signs itself afresh.
        DesktopSubsonic.forget(saved)
        assertNotEquals(first, DesktopSubsonic.signedQuery(account))
    }

    @Test
    fun `a search answer becomes rows the player can walk`() {
        val account = DesktopSubsonic.Account("https://rows.example.com", "root", "sesame")
        val rows = DesktopSubsonic.parseSearch(response(SEARCH_BODY), account, "navidrome-1")

        // A video is another recording, and a row with no id cannot be streamed; neither is offered.
        assertEquals(3, rows.size)
        val lossless = rows[0]
        assertEquals(DesktopSubsonic.trackKey("navidrome-1", "af-1"), lossless.videoId)
        assertEquals("Wind of Change", lossless.title)
        assertEquals("Scorpions", lossless.artist)
        assertEquals("Crazy World", lossless.albumName)
        assertEquals("al-9", lossless.albumId)
        assertEquals("5:14", lossless.durationText)
        // The runtime has to be readable by the matcher, which is what says two rows are one
        // recording rather than two songs that happen to share a title.
        assertEquals(314_000L, lossless.durationMillis())
        assertEquals(DesktopModuleSource.LOSSLESS, lossless.sourceQuality)
        assertTrue(lossless.isExplicit == true, "the server called this one explicit")

        // The picture is the server's to hand out, so its url is the signed one and the album's
        // cover is asked for rather than the track's.
        assertTrue(lossless.thumbnailUrl.orEmpty().startsWith("https://rows.example.com/rest/getCoverArt?"), lossless.thumbnailUrl.orEmpty())
        assertTrue("id=al-9" in lossless.thumbnailUrl.orEmpty(), lossless.thumbnailUrl.orEmpty())
        assertTrue("size=500" in lossless.thumbnailUrl.orEmpty(), lossless.thumbnailUrl.orEmpty())
    }

    @Test
    fun `a lossy row says so, and takes its own id as its picture`() {
        val account = DesktopSubsonic.Account("https://rows.example.com", "root", "sesame")
        val lossy = DesktopSubsonic.parseSearch(response(SEARCH_BODY), account, "navidrome-2")[1]

        assertEquals("Old Time Rock", lossy.title)
        assertEquals("3:00", lossy.durationText)
        // Nothing lossless about it, and no badge the player would have to believe.
        assertNull(lossy.sourceQuality)
        assertTrue(lossy.isExplicit != true)
        // A server that names no cover for a track still has its own id for one.
        assertTrue("id=af-2" in lossy.thumbnailUrl.orEmpty(), lossy.thumbnailUrl.orEmpty())
        assertEquals("af-2", DesktopSubsonic.parseTrack(lossy.videoId)?.trackId)
    }

    @Test
    fun `the credits a server lists win over the byline it caches`() {
        val account = DesktopSubsonic.Account("https://rows.example.com", "root", "sesame")
        val rows = DesktopSubsonic.parseSearch(response(SEARCH_BODY), account, "navidrome-3")

        // OpenSubsonic's list, in its own order, with the flat `artist` field left behind.
        assertEquals("Busta Rhymes, Kris Kross", rows[2].artist)
        assertEquals("Bob Seger", rows[1].artist)
        assertEquals("Scorpions", rows[0].artist)
    }

    @Test
    fun `a row the server credits to nobody is not filed under a blank`() {
        val account = DesktopSubsonic.Account("https://quiet.example.com", "root", "sesame")
        // Every field a server might use to say who sang it, and each one empty in the way real
        // servers are empty: a credit list of one nameless entry, a byline of spaces.
        val body = """
            {"subsonic-response":{"status":"ok","version":"1.16.1","search3":{"song":[
              {"id":"bare-1","title":"No Credits","artist":"   ","displayArtist":"",
               "artists":[{"name":""}]}]}}}
        """.trimIndent()
        val rows = DesktopSubsonic.parseSearch(response(body), account, "quiet")

        assertEquals(1, rows.size)
        assertEquals("Unknown Artist", rows[0].artist)
    }

    @Test
    fun `an answer with no songs in it is no rows rather than a failure`() {
        val account = DesktopSubsonic.Account("https://empty.example.com", "root", "sesame")
        val body = """{"subsonic-response":{"status":"ok","version":"1.16.1","search3":{"offset":0}}}"""
        assertTrue(DesktopSubsonic.parseSearch(response(body), account, "nothing-here").isEmpty())
    }

    private fun response(body: String): JsonObject =
        Json.parseToJsonElement(body).jsonObject.getValue("subsonic-response").jsonObject

    private companion object {
        /** A `search3` answer as a Navidrome of 2026 writes one, plus the shapes it does not. */
        const val SEARCH_BODY = """
            {
              "subsonic-response": {
                "status": "ok",
                "version": "1.16.1",
                "type": "navidrome",
                "serverVersion": "0.61.0",
                "openSubsonic": true,
                "search3": {
                  "offset": 0,
                  "songCount": 5,
                  "album": [],
                  "artist": [],
                  "song": [
                    {
                      "id": "af-1",
                      "parent": "al-9",
                      "isDir": false,
                      "title": "Wind of Change",
                      "album": "Crazy World",
                      "albumId": "al-9",
                      "artist": "Scorpions",
                      "artists": [ { "id": "ar-9", "name": "Scorpions" } ],
                      "displayArtist": "Scorpions",
                      "coverArt": "al-9",
                      "duration": 314,
                      "bitRate": 900,
                      "contentType": "audio/flac",
                      "suffix": "flac",
                      "explicitStatus": "explicit"
                    },
                    {
                      "id": "af-2",
                      "title": "Old Time Rock",
                      "artist": "Bob Seger",
                      "duration": 180,
                      "bitRate": 320,
                      "contentType": "audio/mpeg",
                      "suffix": "mp3"
                    },
                    {
                      "id": "af-3",
                      "title": "Gimme Some",
                      "artist": "Busta Rhymes",
                      "artists": [
                        { "id": "ar-1", "name": "Busta Rhymes" },
                        { "id": "ar-2", "name": "Kris Kross" }
                      ],
                      "duration": 200,
                      "contentType": "audio/mpeg",
                      "suffix": "mp3"
                    },
                    {
                      "id": "af-4",
                      "title": "A filmed performance",
                      "artist": "Scorpions",
                      "duration": 300,
                      "isVideo": true
                    },
                    {
                      "id": "",
                      "title": "No id at all",
                      "artist": "Scorpions"
                    }
                  ]
                }
              }
            }
            """
    }
}
