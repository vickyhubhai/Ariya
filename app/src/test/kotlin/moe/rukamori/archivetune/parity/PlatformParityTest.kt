/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.parity

import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.backup.AmazonMusicImporter
import moe.rukamori.archivetune.lyrics.providers.NetEaseLyricsProvider
import moe.rukamori.archivetune.metadata.MusicLinksRepository
import moe.rukamori.archivetune.metadata.SongExternalMetadataRepository
import moe.rukamori.archivetune.playback.resolvers.ExternalStreamBypassRegistry
import moe.rukamori.archivetune.podcasts.PodcastsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformParityTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun netEaseBestMatch_prefersOriginalVersionMatchingDurationAndArtist() {
        val searchPayload =
            json.parseToJsonElement(
                """
                {
                  "result": {
                    "songs": [
                      {
                        "id": 1001,
                        "name": "Blinding Lights (Remix)",
                        "duration": 200000,
                        "artists": [{"name": "The Weeknd"}]
                      },
                      {
                        "id": 1002,
                        "name": "Blinding Lights",
                        "duration": 200500,
                        "artists": [{"name": "Other Artist"}]
                      },
                      {
                        "id": 1003,
                        "name": "Blinding Lights",
                        "duration": 200200,
                        "artists": [{"name": "The Weeknd"}]
                      }
                    ]
                  }
                }
                """.trimIndent(),
            )

        val picked =
            NetEaseLyricsProvider.bestMatch(
                search = searchPayload,
                title = "Blinding Lights",
                durationMs = 200_000L,
                artist = "The Weeknd",
            )
        assertNotNull(picked)
        assertEquals("1003", picked?.get("id")?.toString())
    }

    @Test
    fun netEaseExtractLrc_requiresAtLeastThreeTimestampedLines() {
        val valid =
            json.parseToJsonElement(
                """
                {
                  "lrc": {
                    "lyric": "[00:01.00] Line one\n[00:05.00] Line two\n[00:10.00] Line three"
                  }
                }
                """.trimIndent(),
            )
        val tooShort =
            json.parseToJsonElement(
                """
                {
                  "lrc": {
                    "lyric": "[00:01.00] Pure music"
                  }
                }
                """.trimIndent(),
            )

        assertNotNull(NetEaseLyricsProvider.extractLrc(valid))
        assertNull(NetEaseLyricsProvider.extractLrc(tooShort))
    }

    @Test
    fun musicLinks_extractsSupportedUrlsAndParsesUniTuneResponse() {
        val shared = "Listen here https://music.apple.com/us/album/starboy/1440871397?i=1440871398 check it"
        assertEquals(
            "https://music.apple.com/us/album/starboy/1440871397?i=1440871398",
            MusicLinksRepository.extractSupportedUrl(shared),
        )
        assertNull(MusicLinksRepository.extractSupportedUrl("https://example.com/unknown"))

        val unituneBody =
            """
            {
              "entityUniqueId": "ITUNES_SONG::123",
              "entitiesByUniqueId": {
                "ITUNES_SONG::123": {
                  "title": "Starboy",
                  "artistName": "The Weeknd"
                }
              },
              "linksByPlatform": {
                "spotify": {"url": "https://open.spotify.com/track/7MXVkk9YMctZqd1Srtv4MB"},
                "insecure": {"url": "http://example.com/bad"},
                "userinfo": {"url": "https://user:pass@open.spotify.com/track/1"}
              }
            }
            """.trimIndent()

        val resolved = MusicLinksRepository.parseUniTuneTrack(unituneBody)
        assertEquals(MusicLinksRepository.ResolvedLinkTrack("Starboy", "The Weeknd"), resolved)

        val platforms = MusicLinksRepository.parseUniTunePlatforms(unituneBody)
        assertEquals(
            mapOf("spotify" to "https://open.spotify.com/track/7MXVkk9YMctZqd1Srtv4MB"),
            platforms,
        )
    }

    @Test
    fun songExternalMetadata_picksSongWikiPageAndValidatesSummaryUrl() {
        val searchBody =
            """
            {
              "pages": [
                {
                  "key": "Thriller_(album)",
                  "title": "Thriller (album)",
                  "description": "1982 studio album by Michael Jackson"
                },
                {
                  "key": "Thriller_(song)",
                  "title": "Thriller (song)",
                  "description": "1983 single by Michael Jackson"
                }
              ]
            }
            """.trimIndent()

        val pickedKey =
            SongExternalMetadataRepository.pickWikiPage(
                body = searchBody,
                title = "Thriller (Remastered)",
                artist = "Michael Jackson",
            )
        assertEquals("Thriller_(song)", pickedKey)

        val validSummary =
            """
            {
              "type": "standard",
              "extract": "\"Thriller\" is a song recorded by American singer Michael Jackson, composed by Rod Temperton.",
              "content_urls": {
                "mobile": {"page": "https://en.m.wikipedia.org/wiki/Thriller_(song)"}
              }
            }
            """.trimIndent()
        val disambigSummary =
            """
            {
              "type": "disambiguation",
              "extract": "Thriller may refer to several different things in entertainment and media.",
              "content_urls": {
                "mobile": {"page": "https://en.m.wikipedia.org/wiki/Thriller"}
              }
            }
            """.trimIndent()

        val story = SongExternalMetadataRepository.parseWikiSummary(validSummary)
        assertNotNull(story)
        assertEquals("https://en.m.wikipedia.org/wiki/Thriller_(song)", story?.pageUrl)
        assertNull(SongExternalMetadataRepository.parseWikiSummary(disambigSummary))
    }

    @Test
    fun amazonMusicImporter_parseCsvHandlesQuotedCommasAndEscapedQuotes() {
        val csv =
            "TrackName,ArtistName,PlaylistName\n" +
                "\"Hello, World\",\"Artist \"\"A\"\"\",\"Road Trip\"\n" +
                "Plain Track,Solo Artist,"

        val rows = AmazonMusicImporter.parseCsv(csv)
        assertEquals(3, rows.size)
        assertEquals(listOf("TrackName", "ArtistName", "PlaylistName"), rows[0])
        assertEquals(listOf("Hello, World", "Artist \"A\"", "Road Trip"), rows[1])
        assertEquals(listOf("Plain Track", "Solo Artist", ""), rows[2])
    }

    @Test
    fun podcastsAndExternalStreamBypass_identifyFeedUrlsAndBypassKeys() {
        assertTrue(PodcastsRepository.looksLikeFeedUrl("https://feeds.simplecast.com/54nAGcIl.rss"))
        assertTrue(PodcastsRepository.looksLikeFeedUrl("https://example.org/show/feed/"))
        assertFalse(PodcastsRepository.looksLikeFeedUrl("https://music.youtube.com/watch?v=abc"))

        assertTrue(ExternalStreamBypassRegistry.isBypassMediaKey("radio:123"))
        assertTrue(ExternalStreamBypassRegistry.isBypassMediaKey("subsonic:456"))
        assertTrue(ExternalStreamBypassRegistry.isBypassMediaKey("pod:abc"))
        assertTrue(ExternalStreamBypassRegistry.isBypassMediaKey("book:item/track.mp3"))
        assertFalse(ExternalStreamBypassRegistry.isBypassMediaKey("dQw4w9WgXcQ"))
        assertFalse(ExternalStreamBypassRegistry.isBypassMediaKey(null))
    }
}
