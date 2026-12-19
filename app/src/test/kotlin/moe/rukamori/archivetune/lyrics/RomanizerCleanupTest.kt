package moe.rukamori.archivetune.lyrics

import moe.rukamori.archivetune.lyrics.language.Romanizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RomanizerCleanupTest {
    @Test
    fun `collapseJapaneseGaps removes spaces only between Japanese characters`() {
        val input = "繰 り 返す 出会い love song と 別 れ"
        assertEquals("繰り返す出会い love song と別れ", Romanizer.collapseJapaneseGaps(input))
    }

    @Test
    fun `cleanCombiningArtifacts removes dotted circles and converts aspirate modifiers`() {
        val noisy = "k\u02B0a\u0303na \u25CCn\u0323 p\u02B7"
        val cleaned = Romanizer.cleanCombiningArtifacts(noisy)
        assertFalse(cleaned.contains('\u25CC'))
        assertEquals("khana n pw", cleaned)
    }
}
