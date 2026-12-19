/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by Ac Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.genius

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeniusTest {
    private val searchJson = """
        {"response":{"sections":[{"type":"song","hits":[
          {"result":{"title":"Dracula","artist_names":"Tame Impala",
           "url":"https://genius.com/Tame-impala-dracula-lyrics","path":"/Tame-impala-dracula-lyrics"}},
          {"result":{"title":"Dracula (JENNIE Remix)","artist_names":"Tame Impala & JENNIE",
           "url":"https://genius.com/Tame-impala-and-jennie-dracula-remix-lyrics",
           "path":"/Tame-impala-and-jennie-dracula-remix-lyrics"}},
          {"result":{"title":"Dracula (Tradução em Português)","artist_names":"Tame Impala",
           "url":"https://genius.com/Tame-impala-dracula-traducao-lyrics",
           "path":"/Tame-impala-dracula-traducao-lyrics"}}
        ]}]}}
    """.trimIndent()

    private val sampleHtml = """
        <!DOCTYPE html>
        <html><body>
          <div data-lyrics-container="true" class="Lyrics__Container">
            <div data-exclude-from-selection="true" class="LyricsHeader__Container">
              <button>523 Contributors</button>
              <div class="SongBioPreview__Container">Song Bio</div>
            </div>
            [Intro]<br>
            Is this the real life?<br>
            Is this just fantasy?<br>
            <br>
            [Verse 1]<br>
            Mama, just killed a man<br>
            15You might also like<br>
          </div>
          <div data-lyrics-container="true" class="Lyrics__Container">
            [Chorus]<br>
            Mama, life had just begun<br>
            42Embed
          </div>
        </body></html>
    """.trimIndent()

    @Test
    fun picksTheExactSongAndNotTheTranslation() {
        assertEquals(
            "https://genius.com/Tame-impala-dracula-lyrics",
            Genius.bestUrl(searchJson, "Dracula", "Tame Impala"),
        )
    }

    @Test
    fun aRemixNeedsItsVersionWord() {
        assertEquals(
            "https://genius.com/Tame-impala-and-jennie-dracula-remix-lyrics",
            Genius.bestUrl(searchJson, "Dracula (JENNIE Remix)", "Tame Impala, JENNIE"),
        )
        assertNull(Genius.bestUrl(searchJson, "Dracula", "Someone Else"))
    }

    @Test
    fun parsesCleanLyricsAndSections() {
        val lyrics = Genius.parseHtml(sampleHtml)
        assertNotNull(lyrics)
        assertTrue(lyrics!!.contains("[Intro]"))
        assertTrue(lyrics.contains("Is this the real life?"))
        assertTrue(lyrics.contains("[Chorus]"))
        assertFalse(lyrics.contains("Contributors"))
        assertFalse(lyrics.contains("You might also like"))
        assertFalse(lyrics.contains("Embed"))
    }

    @Test
    fun stripsArtifactsAndUnicodeSpaces() {
        val cleaned = Genius.stripArtifacts("Some line\u00A0here\n12You might also like\nAnother line\n345Embed")
        assertFalse(cleaned.contains("You might also like"))
        assertFalse(cleaned.contains("Embed"))
        assertTrue(cleaned.contains("Some line here"))
    }
}
