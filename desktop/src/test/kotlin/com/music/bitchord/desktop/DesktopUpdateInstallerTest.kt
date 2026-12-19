package com.music.bitchord.desktop

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * A download is only a download until the release's own checksum matches. These use a local HTTP
 * server so the bytes, the checksum file and the failure cases are all under the test's control.
 */
class DesktopUpdateInstallerTest {

    private val body = "Ariya installer bytes".toByteArray()
    private val assetName = "Ariya-Eclipse-v1.4.0-Windows-x64-Setup.exe"

    @Test
    fun `a matching checksum produces a ready installer`() = runBlocking {
        val server = server()
        val destination = Files.createTempDirectory("ariya-update")
        try {
            serve(server, "/asset", body)
            serve(server, "/SHA256SUMS.txt", checksums(assetName to sha256(body)))
            val update = update(
                downloadUrl = url(server, "/asset"),
                checksumUrl = url(server, "/SHA256SUMS.txt"),
            )

            val result = DesktopUpdateInstaller.downloadAndVerify(update, destination)
            val ready = assertIs<DesktopUpdateResult.Ready>(result)
            assertEquals(DesktopUpdateDelivery.WINDOWS_INSTALLER, ready.delivery)
            assertEquals(assetName, ready.file.fileName.toString())
            assertEquals(body.toList(), Files.readAllBytes(ready.file).toList())
        } finally {
            server.stop(0)
            destination.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a mismatched checksum deletes the download and never marks it ready`() = runBlocking {
        val server = server()
        val destination = Files.createTempDirectory("ariya-update")
        try {
            serve(server, "/asset", body)
            serve(server, "/SHA256SUMS.txt", checksums(assetName to sha256("something else".toByteArray())))
            val update = update(
                downloadUrl = url(server, "/asset"),
                checksumUrl = url(server, "/SHA256SUMS.txt"),
            )

            val result = DesktopUpdateInstaller.downloadAndVerify(update, destination)
            val failed = assertIs<DesktopUpdateResult.Failed>(result)
            assertTrue("did not match" in failed.message, failed.message)
            assertFalse(Files.exists(destination.resolve(assetName)))
            assertFalse(Files.exists(destination.resolve(".$assetName.part")))
            assertEquals(0, Files.list(destination).use { it.count() })
        } finally {
            server.stop(0)
            destination.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a checksum file without this asset stops before downloading it`() = runBlocking {
        val server = server()
        val destination = Files.createTempDirectory("ariya-update")
        val assetHits = AtomicInteger()
        try {
            serve(server, "/asset", body, hits = assetHits)
            serve(server, "/SHA256SUMS.txt", checksums("some-other-file.exe" to sha256(body)))
            val update = update(
                downloadUrl = url(server, "/asset"),
                checksumUrl = url(server, "/SHA256SUMS.txt"),
            )

            val result = DesktopUpdateInstaller.downloadAndVerify(update, destination)
            val failed = assertIs<DesktopUpdateResult.Failed>(result)
            assertTrue("does not list" in failed.message, failed.message)
            assertEquals(0, assetHits.get())
            assertEquals(0, Files.list(destination).use { it.count() })
        } finally {
            server.stop(0)
            destination.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a release without a checksum file is not downloaded`() = runBlocking {
        val destination = Files.createTempDirectory("ariya-update")
        try {
            val update = update(
                downloadUrl = "http://127.0.0.1:1/asset",
                checksumUrl = null,
            )
            val result = DesktopUpdateInstaller.downloadAndVerify(update, destination)
            val failed = assertIs<DesktopUpdateResult.Failed>(result)
            assertTrue("no checksum" in failed.message, failed.message)
            assertEquals(0, Files.list(destination).use { it.count() })
        } finally {
            destination.toFile().deleteRecursively()
        }
    }

    @Test
    fun `an asset name that would escape the update folder is refused`() = runBlocking {
        val destination = Files.createTempDirectory("ariya-update")
        try {
            val result = DesktopUpdateInstaller.downloadAndVerify(
                update(downloadUrl = "http://127.0.0.1:1/asset", checksumUrl = null)
                    .copy(assetName = "../evil.exe"),
                destination,
            )
            assertIs<DesktopUpdateResult.Failed>(result)
            assertFalse(Files.exists(destination.parent.resolve("evil.exe")))
        } finally {
            destination.toFile().deleteRecursively()
        }
    }

    @Test
    fun `a previously verified file is reused without another download`() = runBlocking {
        val server = server()
        val destination = Files.createTempDirectory("ariya-update")
        val assetHits = AtomicInteger()
        try {
            Files.write(destination.resolve(assetName), body)
            serve(server, "/asset", body, hits = assetHits)
            serve(server, "/SHA256SUMS.txt", checksums(assetName to sha256(body)))
            val update = update(
                downloadUrl = url(server, "/asset"),
                checksumUrl = url(server, "/SHA256SUMS.txt"),
            )

            val result = DesktopUpdateInstaller.downloadAndVerify(update, destination)
            assertIs<DesktopUpdateResult.Ready>(result)
            assertEquals(0, assetHits.get())
        } finally {
            server.stop(0)
            destination.toFile().deleteRecursively()
        }
    }

    @Test
    fun `an HTTP failure is reported and leaves nothing behind`() = runBlocking {
        val server = server()
        val destination = Files.createTempDirectory("ariya-update")
        try {
            serve(server, "/asset", "no".toByteArray(), code = 503)
            serve(server, "/SHA256SUMS.txt", checksums(assetName to sha256(body)))
            val update = update(
                downloadUrl = url(server, "/asset"),
                checksumUrl = url(server, "/SHA256SUMS.txt"),
            )

            val result = DesktopUpdateInstaller.downloadAndVerify(update, destination)
            val failed = assertIs<DesktopUpdateResult.Failed>(result)
            assertTrue("HTTP 503" in failed.message, failed.message)
            assertEquals(0, Files.list(destination).use { it.count() })
        } finally {
            server.stop(0)
            destination.toFile().deleteRecursively()
        }
    }

    @Test
    fun `launch refuses a file that is no longer on disk`() {
        val destination = Files.createTempDirectory("ariya-update")
        try {
            val result = DesktopUpdateInstaller.launch(
                DesktopUpdateResult.Ready(
                    destination.resolve("missing-Setup.exe"),
                    DesktopUpdateDelivery.WINDOWS_INSTALLER,
                ),
            )
            assertTrue(result.isFailure)
        } finally {
            destination.toFile().deleteRecursively()
        }
    }

    @Test
    fun `each artifact opens the way its platform expects`() {
        assertEquals(
            DesktopUpdateDelivery.WINDOWS_INSTALLER,
            DesktopUpdateInstaller.deliveryFor("Ariya-Windows-Setup.exe"),
        )
        assertEquals(
            DesktopUpdateDelivery.MACOS_DISK_IMAGE,
            DesktopUpdateInstaller.deliveryFor("Ariya-macOS-arm64.dmg"),
        )
        assertEquals(DesktopUpdateDelivery.MANUAL, DesktopUpdateInstaller.deliveryFor("Ariya-Linux-x64.deb"))
        assertEquals(DesktopUpdateDelivery.MANUAL, DesktopUpdateInstaller.deliveryFor("Ariya-Linux-x64.tar.gz"))
    }

    private fun server(): HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).also {
        it.start()
    }

    private fun url(server: HttpServer, path: String): String =
        "http://127.0.0.1:${server.address.port}$path"

    private fun serve(
        server: HttpServer,
        path: String,
        bytes: ByteArray,
        code: Int = 200,
        hits: AtomicInteger? = null,
    ) {
        server.createContext(path) { exchange ->
            hits?.incrementAndGet()
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    private fun checksums(vararg entries: Pair<String, String>): ByteArray =
        entries.joinToString("\n") { (name, digest) -> "$digest  $name" }.toByteArray()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun update(downloadUrl: String, checksumUrl: String?) = DesktopUpdateChecker.UpdateInfo(
        version = "1.4.0",
        releaseUrl = "https://example.invalid/releases/tag/v1.4.0",
        assetName = assetName,
        downloadUrl = downloadUrl,
        checksumUrl = checksumUrl,
        notes = null,
    )
}
