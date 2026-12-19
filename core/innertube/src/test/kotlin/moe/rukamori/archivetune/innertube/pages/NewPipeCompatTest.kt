package moe.rukamori.archivetune.innertube.pages

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.utils.Utils

class NewPipeCompatTest {
    @Test
    fun `encodeUrlUtf8 and decodeUrlUtf8 roundtrip without Java 10 Charset overloads`() {
        val sample = "hello world & ? / 日本語 🎵"
        val encoded = Utils.encodeUrlUtf8(sample)
        assertEquals(sample, Utils.decodeUrlUtf8(encoded))
    }

    @Test
    fun `downloader intercepts youtubei next requests locally without hitting network`() {
        val downloader = NewPipeDownloaderImpl(
            proxy = null,
            clientOverride = OkHttpClient.Builder().addInterceptor {
                throw AssertionError("Network should not be reached for /youtubei/v1/next")
            }.build(),
        )
        val response = downloader.execute(
            Request.Builder()
                .post("https://music.youtube.com/youtubei/v1/next?prettyPrint=false", ByteArray(0))
                .build(),
        )
        assertEquals(200, response.responseCode())
        assertTrue(response.responseBody().length >= 50)
    }
}
