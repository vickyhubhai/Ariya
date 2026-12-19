/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback

import androidx.media3.common.Player
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.playback.discord.*
import org.junit.Assert.assertEquals
import org.junit.Test

class DiscordPresenceLocalIpcPolicyTest {
    private fun testSong(id: String = "song-ipc") =
        Song(
            song =
                SongEntity(
                    id = id,
                    title = "Title",
                    duration = 180,
                    thumbnailUrl = null,
                    albumId = null,
                    albumName = null,
                    liked = false,
                    totalPlayTime = 0,
                ),
            artists = emptyList(),
            album = null,
        )

    @Test
    fun rawDecision_allowsPresenceWithoutTokenWhenLocalIpcAvailable() {
        val result =
            deriveRawDiscordPresenceDecision(
                input =
                    DiscordPresenceInputs(
                        enabled = true,
                        hasToken = false,
                        localIpcAvailable = true,
                        song = testSong(),
                        isPlaying = true,
                        playWhenReady = true,
                        playbackState = Player.STATE_READY,
                        showWhenPaused = false,
                    ),
                semanticState = PlaybackSemanticState.PlayingReady,
            )

        assertEquals(
            DiscordPresenceDecision.Visible(songId = "song-ipc", mode = PresenceMode.Playing),
            result,
        )
    }

    @Test
    fun rawDecision_stillHidesWhenNoTokenAndNoLocalIpc() {
        val result =
            deriveRawDiscordPresenceDecision(
                input =
                    DiscordPresenceInputs(
                        enabled = true,
                        hasToken = false,
                        localIpcAvailable = false,
                        song = testSong(),
                        isPlaying = true,
                        playWhenReady = true,
                        playbackState = Player.STATE_READY,
                        showWhenPaused = false,
                    ),
                semanticState = PlaybackSemanticState.PlayingReady,
            )

        assertEquals(DiscordPresenceDecision.Hidden(HiddenReason.NoToken), result)
    }
}
