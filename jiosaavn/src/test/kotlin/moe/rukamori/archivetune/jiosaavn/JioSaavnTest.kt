/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by Ac Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.jiosaavn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JioSaavnTest {
    private val draculaAlbum =
        JioSaavnSong(
            id = "aDMymG2v",
            title = "Dracula",
            artist = "Tame Impala",
            album = "Deadbeat",
            durationSeconds = 205,
            explicit = false,
            supports320 = true,
            encryptedMediaUrl = "enc1",
            imageUrl = "",
        )
    private val draculaSingle = draculaAlbum.copy(id = "single", album = "Dracula - Single", durationSeconds = 206)
    private val draculaRemix =
        draculaAlbum.copy(
            id = "remix",
            title = "Dracula (JENNIE Remix)",
            artist = "Tame Impala, JENNIE",
            album = "Dracula (Remix) - Single",
            durationSeconds = 210,
        )

    @Test
    fun decryptsTheKnownCdnLink() {
        assertEquals(
            "https://aac.saavncdn.com/592/7c89b30ebdabf6004067a902d3f60da0_96.mp4",
            decryptJioSaavnUrl(
                "ID2ieOjCrwfgWvL5sXl4B1ImC5QfbsDyTMm5T6Ti4EOJZEEJb63SHb8Rfumnwqb2bJoO2NedhhcFXYmjOBUtpRw7tS9a8Gtq",
            ),
        )
    }

    @Test
    fun onlyRewritesTo320WhenTheCatalogueHasOne() {
        val url = "https://aac.saavncdn.com/592/hash_96.mp4"
        assertEquals(
            "https://aac.saavncdn.com/592/hash_320.mp4",
            selectJioSaavnStream(url, supports320 = true, targetKbps = 320)?.url,
        )
        assertEquals(
            url,
            selectJioSaavnStream(url, supports320 = false, targetKbps = 320)?.url,
        )
    }

    @Test
    fun neverLabelsAnUnrecognisedOrUnrewrittenUrlAs320() {
        val unrecognised = "https://aac.saavncdn.com/592/hash.mp4"
        assertNull(selectJioSaavnStream("$unrecognised?x=1", true, 320)?.kbps)
        assertEquals(unrecognised, selectJioSaavnStream(unrecognised, true, 320)?.url)
        assertNull(selectJioSaavnStream("", true, 320))
        assertEquals(
            96,
            selectJioSaavnStream("https://aac.saavncdn.com/592/hash_96.mp4", true, 128)?.kbps,
        )
    }

    @Test
    fun refusesAStreamThatIsNotFromTheSaavnCdn() {
        assertNull(selectJioSaavnStream("https://evil.example/hash_320.mp4", true, 320))
    }

    @Test
    fun keepsQueryParametersWhenRewriting() {
        val url = "https://aac.saavncdn.com/592/hash_96.mp4?token=abc"
        assertEquals(
            "https://aac.saavncdn.com/592/hash_320.mp4?token=abc",
            selectJioSaavnStream(url, true, 320)?.url,
        )
    }

    @Test
    fun matchesTheAlbumCutBeforeTheSingle() {
        val match = bestJioSaavnMatch(listOf(draculaSingle, draculaAlbum), "Dracula", "Tame Impala", 205)
        assertEquals("aDMymG2v", match?.id)
        assertEquals(
            "aDMymG2v",
            bestJioSaavnMatch(
                listOf(draculaSingle, draculaAlbum),
                "Dracula",
                "Tame Impala",
                205,
                "Deadbeat",
            )?.id,
        )
    }

    @Test
    fun doesNotSubstituteARemixForTheAlbumCut() {
        assertNull(bestJioSaavnMatch(listOf(draculaRemix), "Dracula", "Tame Impala", 205))
        assertEquals(
            "remix",
            bestJioSaavnMatch(listOf(draculaRemix), "Dracula (JENNIE Remix)", "Tame Impala, JENNIE", 210)?.id,
        )
    }

    @Test
    fun rejectsADifferentRecordingLength() {
        assertNull(bestJioSaavnMatch(listOf(draculaAlbum), "Dracula", "Tame Impala", 300))
    }
}
