package com.music.bitchord.desktop

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The two things the Maloja port can be asked about without a server answering: what an address
 * becomes, and what a listen looks like on the wire.
 *
 * The requests themselves are left alone — they are three HTTP calls whose behaviour belongs to
 * whoever runs the server. What is checked here is the part the app decides on its own, which is
 * also the part that fails silently: an address assembled wrongly asks the wrong machine for a key,
 * and a body assembled wrongly gets a listen refused.
 */
class DesktopMalojaTest {

    @Test
    fun `an address typed as a plain hostname still becomes a server`() {
        // The way people write the host of something they run: no scheme, and often a trailing
        // slash from a browser's address bar.
        assertEquals("https://music.example.com", DesktopMaloja.normalizeServer("music.example.com"))
        assertEquals("https://music.example.com", DesktopMaloja.normalizeServer("  music.example.com/  "))
        assertEquals("https://music.example.com/maloja", DesktopMaloja.normalizeServer("music.example.com/maloja/"))
    }

    @Test
    fun `a scheme the listener chose is not overwritten`() {
        // A server on the same machine is http and has a port; assuming https there would send a
        // key to a port that is not listening rather than to the one that is.
        assertEquals("http://localhost:4201", DesktopMaloja.normalizeServer("http://localhost:4201"))
        assertEquals("https://music.example.com", DesktopMaloja.normalizeServer("https://music.example.com"))
    }

    @Test
    fun `nothing typed stays nothing, so the dialog can refuse it`() {
        assertEquals("", DesktopMaloja.normalizeServer("   "))
        assertEquals("", DesktopMaloja.normalizeServer("/"))
    }

    @Test
    fun `a server that says nothing about itself is named by its address`() {
        assertEquals("music.example.com", DesktopMaloja.hostOf("https://music.example.com"))
        assertEquals("music.example.com", DesktopMaloja.hostOf("https://music.example.com/maloja"))
        assertEquals("localhost:4201", DesktopMaloja.hostOf("http://localhost:4201"))
        // An address with no scheme is what a hand-edited preference can hold; the whole of it is
        // better than showing nothing beside the switch.
        assertEquals("music.example.com", DesktopMaloja.hostOf("music.example.com"))
    }

    @Test
    fun `a listen carries the artists as a list and the numbers as numbers`() {
        val body = DesktopMaloja.scrobbleBody(
            key = "mlj-key",
            artist = "Autechre",
            title = "Gnonce",
            album = "NTS Sessions",
            lengthSeconds = 314L,
            timeSeconds = 1_700_000_000L,
        )
        assertEquals("mlj-key", body.string("key"))
        assertEquals(
            listOf("Autechre"),
            (body.getValue("artists") as JsonArray).map { (it as JsonPrimitive).content },
        )
        assertEquals("Gnonce", body.string("title"))
        assertEquals("NTS Sessions", body.string("album"))
        // Numbers go as numbers. A Maloja server that is handed "314" as text has been told the
        // track is three hundred and fourteen characters long, and says so.
        listOf("length" to "314", "time" to "1700000000").forEach { (field, expected) ->
            val value = body.getValue(field) as JsonPrimitive
            assertFalse(value.isString, "$field went as text")
            assertEquals(expected, value.content, field)
        }
    }

    @Test
    fun `an album nobody named is left off rather than sent empty`() {
        // An empty album and no album are different answers to a server that files listens by
        // release, and a provider that knows nothing about one has not earned the first.
        listOf<String?>(null, "", "   ").forEach { album ->
            val body = DesktopMaloja.scrobbleBody("k", "a", "t", album, 1L, 2L)
            assertNull(body["album"], "$album was sent as an album")
            // Everything the server needs to file the listen is still there.
            assertEquals("t", body.string("title"))
        }
    }

    @Test
    fun `an incomplete setup is refused before anything is sent`() {
        // Both halves are needed, and the refusal happens on the way in — a dialog that let an
        // empty key through would then be asking a server for a listen under no credentials.
        assertRefused(DesktopMaloja.normalizeServer(""), "key")
        assertRefused("https://music.example.com", "   ")
    }

    private fun assertRefused(server: String, key: String) {
        val result = runBlocking { DesktopMaloja.link(server, key) }
        assertFalse(result.isSuccess, "$server / $key should not have linked")
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}
