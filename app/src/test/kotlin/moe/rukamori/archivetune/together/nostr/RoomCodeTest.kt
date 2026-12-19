/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together tests
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.together.nostr

import moe.rukamori.archivetune.ui.screens.together.CodeEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomCodeTest {
    private val sample = RoomCode.parse("K7QX-M2PA-9DTE")!!

    @Test
    fun ariyaAndOpentuneAndWebLinksOpenSameRoom() {
        assertEquals(sample, RoomCode.parse(sample.link))
        assertEquals(sample, RoomCode.find("Listen with me\n${sample.link}"))
        assertEquals(sample, RoomCode.parse(sample.appLink))
        assertEquals(sample, RoomCode.find("Listen with me\n${sample.appLink}"))
        assertEquals(sample, RoomCode.parse("opentune://together/${sample.raw}"))
        assertEquals(sample, RoomCode.parse("k7qx m2pa 9dte"))
    }

    @Test
    fun refusesInvalidLinksAndHosts() {
        assertNull(RoomCode.parse("https://evil.test/together/${sample.raw}"))
        assertNull(RoomCode.parse("https://vickyhubhai.github.io.evil.test/Ariya/together/#code=${sample.raw}"))
        assertNull(RoomCode.parse("${sample.appLink}AAAA"))
        assertNull(RoomCode.parse("https://vickyhubhai.github.io/Ariya/together/"))
    }

    @Test
    fun roomKeyWrapUnwrapAndSeal() {
        val hostKeys = Schnorr.generateKeyPair()
        val guestKeys = Schnorr.generateKeyPair()
        val otherKeys = Schnorr.generateKeyPair()
        val key = RoomKey.random(sample.tag)
        val wrapped = key.wrapFor(hostKeys.first, guestKeys.second)
        assertNotNull(wrapped)

        val unwrapped = RoomKey.unwrap(wrapped!!, guestKeys.first, hostKeys.second, sample.tag)
        assertNotNull(unwrapped)
        val sealed = key.seal("secret-msg")
        assertEquals("secret-msg", unwrapped!!.open(sealed))

        // Unrelated key pair cannot unwrap
        assertNull(RoomKey.unwrap(wrapped, otherKeys.first, hostKeys.second, sample.tag))
    }

    @Test
    fun codeEntryCleansInputAndDetectsInvalidChars() {
        val pasted = CodeEntry.accept("", sample.link)
        assertEquals(sample.raw, pasted.raw)
        assertFalse(pasted.rejected)

        val badChar = CodeEntry.accept("K7Q", "K7Q0")
        assertEquals("K7Q", badChar.raw)
        assertTrue(badChar.rejected)

        assertNotEquals("", CodeEntry.pretty(sample.raw))
        assertEquals("K7QX-M2PA-9DTE", CodeEntry.pretty(sample.raw))
    }
}
