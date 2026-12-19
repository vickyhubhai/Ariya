// Ariya (2026) | YumaPlayer (2026) | GPL-3.0 License

package moe.rukamori.archivetune.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LikeSourceResolverTest {
    @Test
    fun isSpotifyIdRejectsYoutubeAndLocalIds() {
        assertFalse(LikeSourceResolver.isSpotifyId("dQw4w9WgXcQ"))
        assertFalse(LikeSourceResolver.isSpotifyId("local-abc123"))
        assertFalse(LikeSourceResolver.isSpotifyId("4iV5W9uYEdYUVa79Axb7Rh", isLocal = true))
        assertFalse(LikeSourceResolver.isSpotifyId(null))
        assertFalse(LikeSourceResolver.isSpotifyId(""))
    }

    @Test
    fun isSpotifyIdAcceptsSpotifyTrackIdsAndUris() {
        assertTrue(LikeSourceResolver.isSpotifyId("4iV5W9uYEdYUVa79Axb7Rh"))
        assertTrue(LikeSourceResolver.isSpotifyId("spotify:track:4iV5W9uYEdYUVa79Axb7Rh"))
    }
}
