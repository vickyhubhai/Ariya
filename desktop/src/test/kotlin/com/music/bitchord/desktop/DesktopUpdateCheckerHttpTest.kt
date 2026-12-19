package com.music.bitchord.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The GitHub call, not just the metadata parser: a rate limit, a server error, malformed JSON and a
 * timeout must all end in "no update" while a healthy answer still produces one.
 */
class DesktopUpdateCheckerHttpTest {

    @Test
    fun `a healthy release answer becomes an update`() = runBlocking {
        withServer({ exchange -> respond(exchange, 200, RELEASE) }) { url ->
            val update = DesktopUpdateChecker.check(url = url)
            assertNotNull(update)
            assertEquals("1.4.0", update.version)
            assertEquals("https://example.invalid/SHA256SUMS.txt", update.checksumUrl)
            assertEquals("Ariya-Eclipse-v1.4.0-Windows-x64-Setup.exe", update.assetName)
        }
    }

    @Test
    fun `a rate limit is not an update`() = runBlocking {
        withServer({ exchange ->
            respond(
                exchange,
                403,
                """{"message":"API rate limit exceeded"}""",
                mapOf("X-RateLimit-Remaining" to "0", "Retry-After" to "60"),
            )
        }) { url ->
            assertNull(DesktopUpdateChecker.check(url = url))
        }
    }

    @Test
    fun `a server error is not an update`() = runBlocking {
        withServer({ exchange -> respond(exchange, 500, "oops") }) { url ->
            assertNull(DesktopUpdateChecker.check(url = url))
        }
    }

    @Test
    fun `malformed metadata is not an update`() = runBlocking {
        withServer({ exchange -> respond(exchange, 200, "{not-json") }) { url ->
            assertNull(DesktopUpdateChecker.check(url = url))
        }
    }

    @Test
    fun `a JSON array is not a release object`() = runBlocking {
        withServer({ exchange -> respond(exchange, 200, "[]") }) { url ->
            assertNull(DesktopUpdateChecker.check(url = url))
        }
    }

    @Test
    fun `a server that never answers times out instead of hanging the launch`() = runBlocking {
        val socket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val acceptor = Thread {
            runCatching { socket.accept().use { Thread.sleep(2_000) } }
        }.apply {
            isDaemon = true
            start()
        }
        try {
            val impatient = OkHttpClient.Builder()
                .callTimeout(500, TimeUnit.MILLISECONDS)
                .build()
            val update = DesktopUpdateChecker.check(
                http = impatient,
                url = "http://127.0.0.1:${socket.localPort}/latest",
            )
            assertNull(update)
        } finally {
            socket.close()
            acceptor.interrupt()
        }
    }

    private suspend fun withServer(
        handler: (HttpExchange) -> Unit,
        block: suspend (String) -> Unit,
    ) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/latest", handler)
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}/latest")
        } finally {
            server.stop(0)
        }
    }

    private fun respond(
        exchange: HttpExchange,
        code: Int,
        body: String,
        headers: Map<String, String> = emptyMap(),
    ) {
        headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
        val bytes = body.toByteArray()
        exchange.sendResponseHeaders(code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private companion object {
        val RELEASE = """
            {
              "tag_name": "v1.4.0",
              "html_url": "https://github.com/vickyhubhai/Ariya/releases/tag/v1.4.0",
              "prerelease": false,
              "draft": false,
              "body": "Notes",
              "assets": [
                {"name":"Ariya-Eclipse-v1.4.0-Windows-x64-Setup.exe","browser_download_url":"https://example.invalid/windows.exe","state":"uploaded"},
                {"name":"Ariya-Eclipse-v1.4.0-Windows-x64-Portable.zip","browser_download_url":"https://example.invalid/windows.zip","state":"uploaded"},
                {"name":"Ariya-Eclipse-v1.4.0-macOS-arm64.dmg","browser_download_url":"https://example.invalid/macos-arm64.dmg","state":"uploaded"},
                {"name":"Ariya-Eclipse-v1.4.0-macOS-x64.dmg","browser_download_url":"https://example.invalid/macos-x64.dmg","state":"uploaded"},
                {"name":"Ariya-Eclipse-v1.4.0-Linux-x64.deb","browser_download_url":"https://example.invalid/linux.deb","state":"uploaded"},
                {"name":"Ariya-Eclipse-v1.4.0-Linux-x64.tar.gz","browser_download_url":"https://example.invalid/linux.tar.gz","state":"uploaded"},
                {"name":"SHA256SUMS.txt","browser_download_url":"https://example.invalid/SHA256SUMS.txt","state":"uploaded"}
              ]
            }
        """.trimIndent()
    }
}
