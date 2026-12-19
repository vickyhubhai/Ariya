package com.music.bitchord.desktop

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.concurrent.TimeUnit

internal enum class DesktopUpdateDelivery {
    WINDOWS_INSTALLER,
    MACOS_DISK_IMAGE,

    /** A `.deb`, tarball or zip the user installs themselves. */
    MANUAL,
}

internal sealed interface DesktopUpdateResult {
    data class Ready(val file: Path, val delivery: DesktopUpdateDelivery) : DesktopUpdateResult
    data class Failed(val message: String) : DesktopUpdateResult
}

/**
 * Downloads one release asset, verifies it against the checksum the same release published, and
 * only then offers to open it.
 *
 * Windows runs the verified installer. macOS opens the verified disk image so Gatekeeper can do
 * its own check before anything is dragged into Applications. Linux only reveals the verified
 * `.deb`/tarball: Ariya cannot install a package as the user, and replacing a running app behind
 * the package manager's back is worse than asking the user to install it.
 */
internal object DesktopUpdateInstaller {

    private const val MAX_CHECKSUM_BYTES = 256L * 1024
    private const val MAX_ASSET_BYTES = 2L * 1024 * 1024 * 1024

    private val client: OkHttpClient = DesktopDownloadHttp.client.newBuilder()
        .callTimeout(15, TimeUnit.MINUTES)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun deliveryFor(assetName: String): DesktopUpdateDelivery = when {
        assetName.endsWith("Setup.exe", ignoreCase = true) -> DesktopUpdateDelivery.WINDOWS_INSTALLER
        assetName.endsWith(".dmg", ignoreCase = true) -> DesktopUpdateDelivery.MACOS_DISK_IMAGE
        else -> DesktopUpdateDelivery.MANUAL
    }

    /** Where a verified update is kept when the user has no Downloads folder. */
    fun updateDirectory(): Path {
        val downloads = Path.of(System.getProperty("user.home"), "Downloads")
        val directory = if (Files.isDirectory(downloads)) downloads else DesktopPaths.data.resolve("updates")
        Files.createDirectories(directory)
        return directory
    }

    suspend fun downloadAndVerify(
        update: DesktopUpdateChecker.UpdateInfo,
        destination: Path = updateDirectory(),
        http: OkHttpClient = client,
        onProgress: (downloaded: Long, total: Long?) -> Unit = { _, _ -> },
    ): DesktopUpdateResult = withContext(Dispatchers.IO) {
        val safeName = safeName(update.assetName)
            ?: return@withContext DesktopUpdateResult.Failed("The release's file name is not safe to save.")
        val target = destination.resolve(safeName)
        var temporary: Path? = null
        try {
            Files.createDirectories(destination)
            val checksumUrl = update.checksumUrl
                ?: return@withContext DesktopUpdateResult.Failed(
                    "This release has no checksum file, so Ariya will not run its download. " +
                        "Open the release page and verify the file yourself.",
                )
            val checksums = fetchText(http, checksumUrl, MAX_CHECKSUM_BYTES)
            val expected = DesktopUpdateChecksums.expected(checksums, update.assetName)
                ?: return@withContext DesktopUpdateResult.Failed(
                    "The release's checksum file does not list ${update.assetName}.",
                )

            // A previous attempt may already have the exact verified file.
            if (Files.isRegularFile(target) && DesktopUpdateChecksums.sha256(target) == expected) {
                return@withContext DesktopUpdateResult.Ready(target, deliveryFor(update.assetName))
            }

            val part = destination.resolve(".$safeName.part")
            temporary = part
            download(http, update, part, onProgress)
            val actual = DesktopUpdateChecksums.sha256(part)
            if (actual != expected) {
                Files.deleteIfExists(part)
                return@withContext DesktopUpdateResult.Failed(
                    "The downloaded file did not match the release's SHA-256 checksum. It was deleted.",
                )
            }
            Files.move(part, target, StandardCopyOption.REPLACE_EXISTING)
            temporary = null
            DesktopUpdateResult.Ready(target, deliveryFor(update.assetName))
        } catch (cancelled: CancellationException) {
            runCatching { temporary?.let(Files::deleteIfExists) }
            throw cancelled
        } catch (failure: Exception) {
            runCatching { temporary?.let(Files::deleteIfExists) }
            DesktopTrackLog.log("update: install preparation failed: ${failure.message}")
            DesktopUpdateResult.Failed(failure.message ?: "The update could not be downloaded.")
        }
    }

    /**
     * Opens the verified file in the way the platform expects. Nothing here runs before
     * [downloadAndVerify] has returned [DesktopUpdateResult.Ready].
     */
    fun launch(ready: DesktopUpdateResult.Ready): Result<Unit> = runCatching {
        check(Files.isRegularFile(ready.file)) { "The verified file is no longer on disk." }
        when (ready.delivery) {
            DesktopUpdateDelivery.WINDOWS_INSTALLER ->
                ProcessBuilder(ready.file.toString()).start()

            DesktopUpdateDelivery.MACOS_DISK_IMAGE ->
                DesktopExternalLinks.openFile(ready.file.toFile()).getOrThrow()

            DesktopUpdateDelivery.MANUAL ->
                DesktopExternalLinks.reveal(ready.file.toFile()).getOrThrow()
        }
    }

    private fun safeName(assetName: String): String? = runCatching {
        val name = Path.of(assetName).fileName?.toString() ?: return@runCatching null
        name.takeIf { it == assetName && it.isNotBlank() && it != "." && it != ".." }
    }.getOrNull()

    private fun download(
        http: OkHttpClient,
        update: DesktopUpdateChecker.UpdateInfo,
        destination: Path,
        onProgress: (Long, Long?) -> Unit,
    ) {
        val request = Request.Builder()
            .url(update.downloadUrl)
            .header("User-Agent", "AriyaDesktop/${DesktopUpdateChecker.currentVersion}")
            .header("Accept", "application/octet-stream")
            .header("Accept-Encoding", "identity")
            .build()
        onProgress(0, null)
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException(httpMessage(response.code))
            val body = response.body
            val total = body.contentLength().takeIf { it > 0 }
            if (total != null && total > MAX_ASSET_BYTES) {
                throw IllegalStateException("The release file is unexpectedly large.")
            }
            var downloaded = 0L
            Files.newOutputStream(
                destination,
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING,
            ).use { output ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        downloaded += read
                        if (downloaded > MAX_ASSET_BYTES) {
                            throw IllegalStateException("The release file is unexpectedly large.")
                        }
                        output.write(buffer, 0, read)
                        onProgress(downloaded, total)
                    }
                }
            }
            if (downloaded == 0L) throw IllegalStateException("The download contained no bytes.")
            onProgress(downloaded, total)
        }
    }

    private fun fetchText(http: OkHttpClient, url: String, limit: Long): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "AriyaDesktop/${DesktopUpdateChecker.currentVersion}")
            .header("Accept", "text/plain")
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException(httpMessage(response.code))
            val body = response.body
            if (body.contentLength() > limit) throw IllegalStateException("The checksum file is unexpectedly large.")
            val bytes = body.byteStream().use { it.readNBytes((limit + 1).toInt()) }
            if (bytes.size > limit) throw IllegalStateException("The checksum file is unexpectedly large.")
            return String(bytes, StandardCharsets.UTF_8)
        }
    }

    private fun httpMessage(code: Int): String = when (code) {
        403, 429 -> "GitHub refused the download (HTTP $code). Try again later."
        else -> "The download failed (HTTP $code)."
    }
}
