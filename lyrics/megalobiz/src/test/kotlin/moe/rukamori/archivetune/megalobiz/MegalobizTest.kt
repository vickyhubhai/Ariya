/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.megalobiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Megalobiz page parsing and candidate matching. Pure; no network. The fixtures
 * mirror the shapes of a megalobiz.com search-results page and an LRC page.
 */
class MegalobizTest {
    private val searchHtml = """
        <html><body>
          <a href="/lrc/maker/download/Queen-Bohemian-Rhapsody-1975.lrc">Bohemian Rhapsody</a>
          <a href="/lrc/maker/download/Queen-You%27ve-Got-All-Your-Friends.lrc">You're Got All Your Friends</a>
          <a href="/lrc/maker/other/Queen-Bohemian-Rhapsody-Tabloid">Not a download link</a>
        </body></html>
    """.trimIndent()

    private val pageHtml = """
        <html><body>
          <span id="lrc_bohemian_rhapsody_details">
            [00:00.00]Bohemian Rhapsody<br>
            [00:20.15]Is this the real life?<br>
            [00:24.80]Is this just fantasy?
          </span>
        </body></html>
    """.trimIndent()

    @Test
    fun readsOnlyDownloadLinksFromTheSearchPage() {
        val links = Megalobiz.searchLinks(searchHtml)
        assertEquals(2, links.size)
        assertEquals("/lrc/maker/download/Queen-Bohemian-Rhapsody-1975.lrc", links.first().path)
        assertEquals("Bohemian Rhapsody", links.first().label)
    }

    @Test
    fun picksTheLinkThatNamesTheRecording() {
        val link = Megalobiz.pickLink(Megalobiz.searchLinks(searchHtml), "Bohemian Rhapsody", "Queen")
        assertNotNull(link)
        assertTrue(link!!.path.contains("Bohemian-Rhapsody"))
    }

    @Test
    fun refusesANameThatIsNotTheRequestedSong() {
        assertNull(Megalobiz.pickLink(Megalobiz.searchLinks(searchHtml), "A Night at the Opera", "Queen"))
    }

    @Test
    fun fallsBackToTheCreditSlugWhenTheLabelCarriesNoTitle() {
        val slugOnly = MegalobizSearchLink("/lrc/maker/download/Queen-Bohemian-Rhapsody-1975.lrc", "")
        assertTrue(Megalobiz.namesRecording(slugOnly, "Bohemian Rhapsody"))
    }

    @Test
    fun matchesAcrossCaseAccentsAndVersionSuffixes() {
        assertTrue(names("Bohemian Rhapsody (1991 Remaster)", "Bohemian Rhapsody"))
        assertTrue(names("Céline Dion - My Heart Will Go On", "My Heart Will Go On"))
        assertTrue(names("MY HEART WILL GO ON", "My Heart Will Go On (Theme from Titanic)"))
        assertFalse(names("Somebody Else", "Bohemian Rhapsody"))
    }

    @Test
    fun prefersTheResultThatAlsoNamesTheArtist() {
        val links =
            listOf(
                MegalobizSearchLink("/lrc/maker/download/Someone-Else-Cover.lrc", "Bohemian Rhapsody"),
                MegalobizSearchLink("/lrc/maker/download/Queen-Bohemian-Rhapsody-1975.lrc", "Bohemian Rhapsody"),
            )
        val picked = Megalobiz.pickLink(links, "Bohemian Rhapsody", "Queen")
        assertNotNull(picked)
        assertTrue(picked!!.path.contains("Queen-"))
    }

    @Test
    fun stillUsesTheTitleMatchWhenNothingCreditsTheArtist() {
        val links = listOf(MegalobizSearchLink("/lrc/maker/download/Bohemian-Rhapsody.lrc", "Bohemian Rhapsody"))
        assertNotNull(Megalobiz.pickLink(links, "Bohemian Rhapsody", "Queen"))
    }

    private fun names(
        label: String,
        title: String,
    ): Boolean = Megalobiz.namesRecording(MegalobizSearchLink("/lrc/maker/download/x.lrc", label), title)

    @Test
    fun liftsAndUnescapesTheLrcFromTheDetailsSpan() {
        val lrc = Megalobiz.extractLrc(pageHtml)
        assertTrue(lrc.contains("[00:20.15]Is this the real life?"))
        assertEquals(3, lrc.lines().count { it.isNotBlank() })
    }

    @Test
    fun decodesEntitiesInTheLrcBody() {
        val page =
            """<span id="lrc_x_details">[00:01.00]Don&#39;t stop me now<br>[00:02.00]I&#39;m a shooting star</span>"""
        val lrc = Megalobiz.extractLrc(page)
        assertTrue(lrc.contains("Don't stop me now"))
        assertTrue(lrc.contains("I'm a shooting star"))
    }

    @Test
    fun requiresARecognisableLyricsBody() {
        assertTrue(Megalobiz.hasLyrics("[00:01.00]Some line"))
        assertTrue(Megalobiz.hasLyrics("plain lyric line"))
        assertFalse(Megalobiz.hasLyrics(""))
        assertFalse(Megalobiz.hasLyrics("[00:01.00]"))
        assertFalse(Megalobiz.hasLyrics("[ti:Title]\n[ar:Artist]\n[al:Album]"))
    }
}
