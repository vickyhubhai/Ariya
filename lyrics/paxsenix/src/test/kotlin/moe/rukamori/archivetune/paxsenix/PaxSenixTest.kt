/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.paxsenix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pure parsing tests: the routes themselves need the user's own key, so nothing
 * here reaches the network.
 */
class PaxSenixTest {
    @Before
    fun clearKey() {
        PaxSenix.setApiKey(null)
    }

    @Test
    fun `an unconfigured key fails instead of inventing a fallback`() {
        assertFalse("the provider must be inert without a key", PaxSenix.hasApiKey())

        val failure = PaxSenix.missingKeyFailure()

        assertTrue(
            "the message must say what to configure, got: ${failure.message}",
            failure.message?.contains("API key") == true,
        )
    }

    @Test
    fun `setApiKey normalizes what settings stored`() {
        PaxSenix.setApiKey("  Bearer secret-token  ")

        assertTrue(PaxSenix.hasApiKey())
        PaxSenix.setApiKey("")
        assertFalse("an empty key must leave the provider inert", PaxSenix.hasApiKey())
    }

    @Test
    fun `normalizeApiKey drops a pasted bearer prefix`() {
        assertEquals("abc", normalizeApiKey("Bearer abc"))
        assertEquals("abc", normalizeApiKey("bearer   abc "))
        assertEquals("abc", normalizeApiKey("abc"))
        assertEquals("", normalizeApiKey("   "))
    }

    @Test
    fun `unwrapContent lifts a document out of the gateway envelope`() {
        val ttml = "<tt xml:lang=\"en\"><body><div><p begin=\"0:01.00\">hello</p></div></body></tt>"

        assertEquals(ttml, PaxSenix.unwrapContent("""{"ttml":"${ttml.escape()}"}"""))
        assertEquals(ttml, PaxSenix.unwrapContent("""{"data":{"lyrics":"${ttml.escape()}"}}"""))
    }

    @Test
    fun `unwrapContent returns a bare document unchanged`() {
        val lrc = "[00:01.00] hello\n[00:04.00] world"

        assertEquals(lrc, PaxSenix.unwrapContent(lrc))
    }

    @Test
    fun `lyricsFrom rejects an error envelope`() {
        assertNull(PaxSenix.lyricsFrom("""{"isError":true,"lyrics":"[00:01.00] nope"}"""))
        assertNull(PaxSenix.lyricsFrom("""{"ok":false,"ttml":"<tt><body><p>x</p></body></tt>"}"""))
        assertNull(PaxSenix.lyricsFrom("""{"error":"quota exceeded"}"""))
    }

    @Test
    fun `lyricsFrom rejects a body with nothing sayable`() {
        assertNull(PaxSenix.lyricsFrom("[ti:Everlong]\n[ar:Foo Fighters]\n[by:someone]"))
        assertNull(PaxSenix.lyricsFrom("[00:01.00]\n[00:04.00]"))
        assertNull(PaxSenix.lyricsFrom("[00:01.00][by:someone]\n[00:04.00][ti:Everlong]"))
        assertNull(PaxSenix.lyricsFrom(""))
    }

    @Test
    fun `hasLyricText accepts lrc, ttml and plain text`() {
        assertTrue(PaxSenix.hasLyricText("[00:01.00] hello"))
        assertTrue(PaxSenix.hasLyricText("<tt><body><p begin=\"0:01.00\">hello</p></body></tt>"))
        assertTrue(PaxSenix.hasLyricText("just a plain line"))
    }

    @Test
    fun `hasLyricText rejects markup that is not a lyrics document`() {
        assertFalse(PaxSenix.hasLyricText("<html><body>Rate limited</body></html>"))
        assertFalse(PaxSenix.hasLyricText("<tt><body><div><p></p></div></body></tt>"))
    }

    @Test
    fun `bestCandidateId picks the recording matching title, artist and duration`() {
        val search =
            """
            {"data":{"track":{
              "data":[
                {"id":"wrong","attributes":{"name":"Everlong","artistName":"Taylor Swift","durationInMillis":248000}},
                {"id":"right","attributes":{"name":"Everlong","artistName":"Foo Fighters","durationInMillis":250500}}
              ]
            }}}
            """.trimIndent()

        assertEquals("right", PaxSenix.bestCandidateId(search, "Everlong", "Foo Fighters", 250_000L))
    }

    @Test
    fun `bestCandidateId refuses a weak match`() {
        val search = """{"data":[{"id":"x","name":"Smells Like Teen Spirit","artistName":"Nirvana"}]}"""

        assertNull(PaxSenix.bestCandidateId(search, "Everlong", "Foo Fighters", 250_000L))
    }

    /**
     * The regression BitChord documented: `lyrics/lrcget` answers with several
     * recordings, and reading the array as one document concatenates them, so each
     * song's timestamps restart at zero and the lines repeat out of sync.
     */
    @Test
    fun `pickDocument keeps a single candidate instead of concatenating them`() {
        val raw =
            """
            {"lyrics":[
              {"attributes":{"name":"Other","artistName":"Someone"},
               "lyrics":"[00:00.00] not this\n[00:05.00] song"},
              {"attributes":{"name":"Everlong","artistName":"Foo Fighters","durationInMillis":248000},
               "lyrics":"[00:00.00] hello\n[00:05.00] world"}
            ]}
            """.trimIndent()

        val chosen = PaxSenix.pickDocument(raw, "Everlong", "Foo Fighters", 250_000L)

        assertEquals("[00:00.00] hello\n[00:05.00] world", chosen)
        assertFalse("candidates were concatenated", chosen!!.contains("not this"))
    }

    @Test
    fun `pickDocument falls back to a single document response`() {
        val raw = """{"ttml":"<tt><body><p begin=\"0:01.00\">hello</p></body></tt>"}"""

        assertEquals(
            "<tt><body><p begin=\"0:01.00\">hello</p></body></tt>",
            PaxSenix.pickDocument(raw, "Everlong", "Foo Fighters", 0L),
        )
    }

    @Test
    fun `lineTimestamps reads minute, second and fraction widths`() {
        assertEquals(listOf(61_230L, 65_000L, 67_250L), PaxSenix.lineTimestamps("[1:01.230] a\n[01:05] b\n[01:07.25] c"))
    }

    /** A JSON string body has to be escaped to sit inside an envelope. */
    private fun String.escape(): String = replace("\\", "\\\\").replace("\"", "\\\"")
}
