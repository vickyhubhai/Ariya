package com.music.bitchord.desktop

import com.music.bitchord.data.discord.DiscordApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * What the desktop tells Discord about itself and about the track. A wrong OS name breaks the
 * protocol's fingerprint, and a seek that does not change the presence key leaves the progress
 * bar counting toward the wrong point.
 */
class DesktopDiscordPresenceTest {

    @Test
    fun `the three supported desktops get the names Discord knows`() {
        assertEquals("Windows", discordOsName("Windows 11"))
        assertEquals("macOS", discordOsName("Mac OS X"))
        assertEquals("macOS", discordOsName("macOS"))
        assertEquals("Linux", discordOsName("Linux"))
    }

    @Test
    fun `an unknown system is not guessed at`() {
        assertEquals("Unknown", discordOsName("FreeBSD"))
        assertEquals("Unknown", discordOsName(""))
    }

    @Test
    fun `the user agent names the platform rather than one shared Linux label`() {
        val windows = discordUserAgent("Windows")
        val mac = discordUserAgent("macOS")
        val linux = discordUserAgent("Linux")
        assertTrue("Windows NT 10.0; Win64; x64" in windows, windows)
        assertTrue("Macintosh; Intel Mac OS X" in mac, mac)
        assertTrue("X11; Linux x86_64" in linux, linux)
        assertTrue("discord/0.0.83" in windows, windows)
        assertFalse(windows == mac || mac == linux || windows == linux)
    }

    @Test
    fun `a seek changes the presence identity but ordinary progress does not`() {
        val before = DesktopDiscordRpc.presenceKey("video", 200_000, 1f, "Opus 256 kbps", seeks = 3)
        val after = DesktopDiscordRpc.presenceKey("video", 200_000, 1f, "Opus 256 kbps", seeks = 4)
        assertNotEquals(before, after)
        assertEquals(before, DesktopDiscordRpc.presenceKey("video", 200_000, 1f, "Opus 256 kbps", seeks = 3))
    }

    @Test
    fun `a different track, duration, speed or quality is a new presence`() {
        val base = DesktopDiscordRpc.presenceKey("video", 200_000, 1f, null, seeks = 0)
        assertNotEquals(base, DesktopDiscordRpc.presenceKey("other", 200_000, 1f, null, seeks = 0))
        assertNotEquals(base, DesktopDiscordRpc.presenceKey("video", 201_000, 1f, null, seeks = 0))
        assertNotEquals(base, DesktopDiscordRpc.presenceKey("video", 200_000, 1.5f, null, seeks = 0))
        assertNotEquals(base, DesktopDiscordRpc.presenceKey("video", 200_000, 1f, "Opus", seeks = 0))
    }

    @Test
    fun `the timestamps bracket the rest of the track at normal speed`() {
        val (start, end) = DesktopDiscordRpc.presenceTimestamps(
            positionMs = 30_000,
            durationMs = 200_000,
            speed = 1f,
            now = 1_000_000,
        )
        assertEquals(970_000, start)
        assertEquals(1_170_000, end)
    }

    @Test
    fun `playback speed divides the elapsed and remaining wall time`() {
        val (start, end) = DesktopDiscordRpc.presenceTimestamps(
            positionMs = 30_000,
            durationMs = 200_000,
            speed = 2f,
            now = 1_000_000,
        )
        assertEquals(985_000, start)
        assertEquals(1_085_000, end)
    }

    @Test
    fun `a position past the end never produces an end in the past`() {
        val (_, end) = DesktopDiscordRpc.presenceTimestamps(
            positionMs = 250_000,
            durationMs = 200_000,
            speed = 1f,
            now = 1_000_000,
        )
        assertEquals(1_000_000, end)
    }

    @Test
    fun `a zero or negative speed is treated as normal playback`() {
        val normal = DesktopDiscordRpc.presenceTimestamps(30_000, 200_000, 1f, 1_000_000)
        assertEquals(normal, DesktopDiscordRpc.presenceTimestamps(30_000, 200_000, 0f, 1_000_000))
        assertEquals(normal, DesktopDiscordRpc.presenceTimestamps(30_000, 200_000, -2f, 1_000_000))
    }

    @Test
    fun `presence follows whether an Ariya application id was supplied`() {
        // The test build passes no id, so presence must stay off rather than borrow a name.
        assertEquals(DiscordApplication.configured, DesktopDiscordRpc.available)
        if (DiscordApplication.ID.isBlank()) {
            assertFalse(DesktopDiscordRpc.available)
        }
    }
}
