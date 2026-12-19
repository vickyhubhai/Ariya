/*
 * Ariya (2026) | InnerTube getMediaInfo regression tests
 */

package moe.rukamori.archivetune.innertube

import kotlinx.coroutines.runBlocking
import moe.rukamori.archivetune.innertube.models.YouTubeClient
import org.junit.Assert.assertEquals
import org.junit.Test

class InnerTubeMediaInfoTest {

    @Test
    fun `WEB next uses www youtube com rather than music youtube com`() {
        assertEquals(
            "https://www.youtube.com/youtubei/v1/next",
            YouTubeClient.WEB.requestApiUrl("next"),
        )
        assertEquals(
            "https://music.youtube.com/youtubei/v1/next",
            YouTubeClient.WEB_REMIX.requestApiUrl("next"),
        )
    }

    @Test
    fun `WEB client origin and referer match youtube com`() =
        runBlocking {
            assertEquals("https://www.youtube.com", YouTubeClient.WEB.requestOrigin())
            assertEquals("https://www.youtube.com/", YouTubeClient.WEB.requestReferer())
        }
}
