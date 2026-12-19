/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.download

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.ariya.music.R
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.constants.DownloadLocationUriKey
import moe.rukamori.archivetune.constants.FlacDownloadQualityKey
import moe.rukamori.archivetune.constants.FlacQuality
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.db.entities.LyricsEntity
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.lossless.FlacStreamInfo
import moe.rukamori.archivetune.lossless.FlacStreamInfoProbe
import moe.rukamori.archivetune.playback.resolvers.StreamUrl
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.getAsync
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.time.LocalDateTime
import java.util.Locale

class FlacDownloadWorker(
    private val context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val safDirectoryManager = SafDirectoryManager(context)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val songId = inputData.getString("songId") ?: return@withContext Result.failure()
        val title = inputData.getString("title") ?: return@withContext Result.failure()
        val artist = inputData.getString("artist")?.ifBlank { "Unknown Artist" } ?: "Unknown Artist"
        val album = inputData.getString("album").orEmpty()

        createNotificationChannel()
        runCatching { setForeground(createForegroundInfo(title, progressPercent = null)) }

        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            FlacDownloaderEntryPoint::class.java,
        )

        val song = entryPoint.database().song(songId).first() ?: Song(
            song = SongEntity(
                id = songId,
                title = title,
                albumName = album.takeIf { it.isNotBlank() },
            ),
            artists = listOf(ArtistEntity(id = artist, name = artist)),
        )

        val treeUriString = context.dataStore.getAsync(DownloadLocationUriKey, "")
        val fileName = "${sanitizeFileName(title)}.flac"

        // Check if a valid FLAC file already exists at target destination.
        val existingSavedPath = findExistingValidFlac(treeUriString, artist, album, fileName)
        if (existingSavedPath != null) {
            FlacDownloader.cleanupTempFiles(context, songId)
            upsertDownloadTimestamp(entryPoint, song.song)
            FlacDownloader.updateState(
                FlacDownloadProgress(
                    songId = songId,
                    title = title,
                    status = FlacDownloadStatus.COMPLETED,
                    savedPath = existingSavedPath,
                ),
            )
            return@withContext Result.success()
        }

        val quality = context.dataStore
            .getAsync(FlacDownloadQualityKey, FlacQuality.HI_RES.name)
            .toEnum(FlacQuality.HI_RES)

        FlacDownloader.updateState(
            FlacDownloadProgress(
                songId = songId,
                title = title,
                status = FlacDownloadStatus.RESOLVING,
            ),
        )

        val partFile = FlacDownloader.tempPartFile(context, songId)
        val stagingFile = File(partFile.parentFile, "${partFile.name}.verified.flac")
        var cleanupStaging = true

        try {
            var candidates = entryPoint.losslessStreamResolver().resolveCandidates(song, quality)
            if (candidates.isEmpty()) {
                val msg = "FLAC source unavailable for \"$title\". Try Standard download instead."
                FlacDownloader.updateState(
                    FlacDownloadProgress(
                        songId = songId,
                        title = title,
                        status = FlacDownloadStatus.FAILED,
                        failureReason = FlacDownloadFailureReason.SOURCE_UNAVAILABLE,
                        errorMessage = msg,
                    ),
                )
                showDownloadError(title, msg)
                return@withContext Result.failure()
            }

            val transferOutcome = downloadWithFallback(
                songId = songId,
                title = title,
                song = song,
                quality = quality,
                initialCandidates = candidates,
                partFile = partFile,
                stagingFile = stagingFile,
                entryPoint = entryPoint,
            )

            val transfer = transferOutcome.getOrNull()
            if (transfer == null) {
                val error = transferOutcome.exceptionOrNull()
                val failure = error as? FlacTransferException
                val isRetryable = failure?.kind?.isRetryable == true
                if (isRetryable && runAttemptCount < MAX_WORKER_RETRIES) {
                    Timber.tag(TAG).w(error, "Retryable FLAC failure for %s (attempt %d)", songId, runAttemptCount)
                    FlacDownloader.updateState(
                        FlacDownloadProgress(
                            songId = songId,
                            title = title,
                            status = FlacDownloadStatus.QUEUED,
                            failureReason = mapFailureReason(failure?.kind),
                            errorMessage = "Retrying after network error…",
                        ),
                    )
                    return@withContext Result.retry()
                }
                if (failure?.kind == FlacTransferFailureKind.INVALID_PAYLOAD ||
                    failure?.kind == FlacTransferFailureKind.AUTH_FAILED
                ) {
                    FlacDownloader.cleanupTempFiles(context, songId)
                }
                val reason = mapFailureReason(failure?.kind)
                val message = readableErrorMessage(failure, title)
                FlacDownloader.updateState(
                    FlacDownloadProgress(
                        songId = songId,
                        title = title,
                        status = FlacDownloadStatus.FAILED,
                        failureReason = reason,
                        errorMessage = message,
                    ),
                )
                showDownloadError(title, message)
                return@withContext Result.failure()
            }

            val qualityLabel = formatQualityLabel(transfer.result.streamInfo)

            FlacDownloader.updateState(
                FlacDownloadProgress(
                    songId = songId,
                    title = title,
                    status = FlacDownloadStatus.TAGGING,
                    bytesDownloaded = transfer.result.totalBytes,
                    totalBytes = transfer.result.totalBytes,
                    qualityLabel = qualityLabel,
                ),
            )

            val cachedLyrics = runCatching {
                entryPoint
                    .database()
                    .getLyricsById(songId)
                    ?.lyrics
                    ?.takeIf { it.isNotBlank() && it != LyricsEntity.LYRICS_NOT_FOUND }
            }.getOrNull()

            runCatching {
                entryPoint.audioTagWriter().embedMetadata(
                    audioFile = transfer.result.file,
                    title = title,
                    artist = artist,
                    album = album.takeIf { it.isNotBlank() },
                    artworkUrl = song.song.thumbnailUrl,
                    artworkFallbackUrl = transfer.candidate.coverArtUrl,
                    lyrics = cachedLyrics,
                    year = song.song.year?.toString(),
                    requireFlac = true,
                )
            }

            FlacDownloader.updateState(
                FlacDownloadProgress(
                    songId = songId,
                    title = title,
                    status = FlacDownloadStatus.SAVING,
                    bytesDownloaded = transfer.result.file.length(),
                    totalBytes = transfer.result.file.length(),
                    qualityLabel = qualityLabel,
                ),
            )

            val savedPath = commitToStorage(
                sourceFile = transfer.result.file,
                treeUriString = treeUriString,
                artist = artist,
                album = album,
                title = title,
                fileName = fileName,
            )

            if (savedPath == null) {
                val msg = "Unable to write FLAC file to storage"
                FlacDownloader.updateState(
                    FlacDownloadProgress(
                        songId = songId,
                        title = title,
                        status = FlacDownloadStatus.FAILED,
                        failureReason = FlacDownloadFailureReason.STORAGE_ERROR,
                        errorMessage = msg,
                    ),
                )
                showDownloadError(title, msg)
                return@withContext Result.failure()
            }

            upsertDownloadTimestamp(entryPoint, song.song)
            FlacDownloader.cleanupTempFiles(context, songId)
            cleanupStaging = false

            FlacDownloader.updateState(
                FlacDownloadProgress(
                    songId = songId,
                    title = title,
                    status = FlacDownloadStatus.COMPLETED,
                    bytesDownloaded = transfer.result.file.length(),
                    totalBytes = transfer.result.file.length(),
                    qualityLabel = qualityLabel,
                    savedPath = savedPath,
                ),
            )

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    context.getString(R.string.flac_download_saved, savedPath),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            Result.success()
        } catch (ce: CancellationException) {
            FlacDownloader.clearState(songId)
            throw ce
        } catch (t: Throwable) {
            Timber.tag(TAG).e(t, "Unexpected FLAC worker failure for %s", songId)
            val msg = t.message ?: context.getString(R.string.flac_download_failed)
            FlacDownloader.updateState(
                FlacDownloadProgress(
                    songId = songId,
                    title = title,
                    status = FlacDownloadStatus.FAILED,
                    failureReason = FlacDownloadFailureReason.NETWORK_ERROR,
                    errorMessage = msg,
                ),
            )
            showDownloadError(title, msg)
            Result.failure()
        } finally {
            if (cleanupStaging) {
                runCatching { stagingFile.delete() }
            }
            safDirectoryManager.clearCache()
        }
    }

    private data class CandidateTransfer(
        val candidate: StreamUrl,
        val result: FlacTransferResult,
    )

    private suspend fun downloadWithFallback(
        songId: String,
        title: String,
        song: Song,
        quality: FlacQuality,
        initialCandidates: List<StreamUrl>,
        partFile: File,
        stagingFile: File,
        entryPoint: FlacDownloaderEntryPoint,
    ): kotlin.Result<CandidateTransfer> {
        val engine = entryPoint.flacTransferEngine()
        var lastError: Throwable? = null
        var refreshedForExpiry = false

        var index = 0
        var candidates = initialCandidates
        while (index < candidates.size) {
            val candidate = candidates[index]
            var lastNotificationUpdateMs = 0L
            try {
                runCatching { stagingFile.delete() }
                val result = engine.downloadFlac(
                    url = candidate.url,
                    headers = candidate.requestHeaders,
                    destinationFile = stagingFile,
                    partFile = partFile,
                ) { progress ->
                    val label = formatCandidateQualityLabel(candidate)
                    FlacDownloader.updateState(
                        FlacDownloadProgress(
                            songId = songId,
                            title = title,
                            status = FlacDownloadStatus.DOWNLOADING,
                            bytesDownloaded = progress.bytesDownloaded,
                            totalBytes = progress.totalBytes,
                            speedBytesPerSec = progress.speedBytesPerSec,
                            qualityLabel = label,
                        ),
                    )
                    val now = System.currentTimeMillis()
                    if (now - lastNotificationUpdateMs >= 450L) {
                        lastNotificationUpdateMs = now
                        val pct = if (progress.totalBytes > 0L) {
                            ((progress.bytesDownloaded * 100L) / progress.totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            null
                        }
                        setProgressAsync(
                            Data.Builder()
                                .putLong("bytesDownloaded", progress.bytesDownloaded)
                                .putLong("totalBytes", progress.totalBytes)
                                .putLong("speedBytesPerSec", progress.speedBytesPerSec)
                                .build(),
                        )
                        runCatching { setForegroundAsync(createForegroundInfo(title, pct)) }
                    }
                }
                return kotlin.Result.success(CandidateTransfer(candidate, result))
            } catch (ce: CancellationException) {
                throw ce
            } catch (fte: FlacTransferException) {
                lastError = fte
                Timber.tag(TAG).w(
                    "Candidate %s failed (%s, http=%s): %s",
                    candidate.origin,
                    fte.kind,
                    fte.httpCode,
                    fte.message,
                )
                if (fte.kind == FlacTransferFailureKind.URL_EXPIRED && !refreshedForExpiry) {
                    refreshedForExpiry = true
                    val fresh = entryPoint.losslessStreamResolver().resolveCandidates(song, quality)
                    if (fresh.isNotEmpty()) {
                        candidates = fresh
                        index = 0
                        continue
                    }
                }
            } catch (t: Throwable) {
                lastError = t
                Timber.tag(TAG).w(t, "Candidate %s unexpected error", candidate.origin)
            }
            index++
        }
        return kotlin.Result.failure(
            lastError ?: FlacTransferException(
                kind = FlacTransferFailureKind.NETWORK_ERROR,
                message = "All FLAC download candidates failed",
            ),
        )
    }

    private suspend fun findExistingValidFlac(
        treeUriString: String,
        artist: String,
        album: String,
        fileName: String,
    ): String? {
        if (treeUriString.isNotEmpty()) {
            val treeUri = Uri.parse(treeUriString)
            val albumDir = safDirectoryManager.getOrCreateAlbumDirectory(treeUri, artist, album) ?: return null
            val existing = albumDir.findFile(fileName) ?: return null
            if (!existing.exists() || existing.length() < 1024L) return null
            val valid = runCatching {
                context.contentResolver.openInputStream(existing.uri)?.use { stream ->
                    FlacStreamInfoProbe.probe(stream) != null
                } ?: false
            }.getOrDefault(false)
            return if (valid) existing.uri.path ?: fileName else null
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relWithSlash = FlacDownloader.buildRelativeMusicPath(artist, album)
            val relWithoutSlash = relWithSlash.trimEnd('/')
            val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.SIZE)
            val selection =
                "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND (${MediaStore.Audio.Media.RELATIVE_PATH} = ? OR ${MediaStore.Audio.Media.RELATIVE_PATH} = ?)"
            val args = arrayOf(fileName, relWithSlash, relWithoutSlash)
            runCatching {
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                        val size = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE))
                        if (size >= 1024L) {
                            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                            val valid = context.contentResolver.openInputStream(uri)?.use {
                                FlacStreamInfoProbe.probe(it) != null
                            } ?: false
                            if (valid) return "$relWithSlash$fileName"
                        }
                    }
                }
            }
            return null
        }

        @Suppress("DEPRECATION")
        val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        val file = File(File(File(musicDir, "Ariya"), sanitizeFileName(artist)), sanitizeFileName(album))
            .let { File(it, fileName) }
        if (!file.isFile || file.length() < 1024L) return null
        val valid = runCatching { FileInputStream(file).use { FlacStreamInfoProbe.probe(it) != null } }.getOrDefault(false)
        return if (valid) file.absolutePath else null
    }

    private suspend fun commitToStorage(
        sourceFile: File,
        treeUriString: String,
        artist: String,
        album: String,
        title: String,
        fileName: String,
    ): String? {
        if (treeUriString.isNotEmpty()) {
            val treeUri = Uri.parse(treeUriString)
            val albumDir = safDirectoryManager.getOrCreateAlbumDirectory(treeUri, artist, album) ?: return null
            val existing = albumDir.findFile(fileName)
            if (existing != null && existing.exists()) {
                existing.delete()
            }
            val docFile = albumDir.createFile("audio/flac", fileName)
                ?: albumDir.createFile("application/octet-stream", fileName)
                ?: return null
            return try {
                val out = context.contentResolver.openOutputStream(docFile.uri)
                    ?: throw IOException("Unable to open SAF output stream")
                out.use { output ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(output, 128 * 1024)
                    }
                    output.flush()
                }
                docFile.uri.path ?: fileName
            } catch (t: Throwable) {
                Timber.tag(TAG).w(t, "SAF write failed for %s", fileName)
                runCatching { docFile.delete() }
                null
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return saveToMediaStore(sourceFile, artist, album, title, fileName)
        }

        @Suppress("DEPRECATION")
        val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        val albumDir = File(File(File(musicDir, "Ariya"), sanitizeFileName(artist)), sanitizeFileName(album))
        if (!albumDir.exists() && !albumDir.mkdirs()) return null
        val destFile = File(albumDir, fileName)
        val tmpDest = File(albumDir, "$fileName.tmp")
        return try {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(tmpDest).use { output ->
                    input.copyTo(output, 128 * 1024)
                    output.flush()
                }
            }
            if (destFile.exists()) destFile.delete()
            if (!tmpDest.renameTo(destFile)) {
                throw IOException("Failed to rename ${tmpDest.name} -> ${destFile.name}")
            }
            destFile.absolutePath
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "Legacy storage write failed for %s", fileName)
            runCatching { tmpDest.delete() }
            null
        }
    }

    private fun saveToMediaStore(
        sourceFile: File,
        artist: String,
        album: String,
        title: String,
        fileName: String,
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val relativePath = FlacDownloader.buildRelativeMusicPath(artist, album)
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/flac")
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.ARTIST, artist)
            if (album.isNotBlank()) {
                put(MediaStore.Audio.Media.ALBUM, album)
            }
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val itemUri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val out = resolver.openOutputStream(itemUri) ?: throw IOException("MediaStore openOutputStream returned null")
            out.use { output ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(output, 128 * 1024)
                }
                output.flush()
            }
            val done = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            resolver.update(itemUri, done, null, null)
            "$relativePath$fileName"
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "MediaStore write failed for %s", fileName)
            runCatching { resolver.delete(itemUri, null, null) }
            null
        }
    }

    private suspend fun upsertDownloadTimestamp(
        entryPoint: FlacDownloaderEntryPoint,
        fallbackSong: SongEntity,
    ) {
        runCatching {
            val latest = entryPoint.database().song(fallbackSong.id).first()?.song ?: fallbackSong
            entryPoint.database().upsert(latest.copy(dateDownload = LocalDateTime.now()))
        }.onFailure { err ->
            Timber.tag(TAG).w(err, "Failed to update DB dateDownload for %s", fallbackSong.id)
        }
    }

    private fun formatCandidateQualityLabel(candidate: StreamUrl): String? {
        val bits = candidate.bitsPerSample
        val rate = candidate.sampleRateHz
        if (bits != null && rate != null && rate > 0) {
            val khz = if (rate % 1000 == 0) "${rate / 1000}" else String.format(Locale.US, "%.1f", rate / 1000.0)
            return "$bits-bit / $khz kHz"
        }
        return candidate.codec?.takeIf { it.isNotBlank() }?.uppercase(Locale.US)
    }

    private fun formatQualityLabel(info: moe.rukamori.archivetune.lossless.FlacStreamInfo): String {
        val khz = if (info.sampleRateHz % 1000 == 0) {
            "${info.sampleRateHz / 1000}"
        } else {
            String.format(Locale.US, "%.1f", info.sampleRateHz / 1000.0)
        }
        return "${info.bitsPerSample}-bit / $khz kHz"
    }

    private fun mapFailureReason(kind: FlacTransferFailureKind?): FlacDownloadFailureReason = when (kind) {
        FlacTransferFailureKind.AUTH_FAILED -> FlacDownloadFailureReason.AUTH_FAILED
        FlacTransferFailureKind.URL_EXPIRED -> FlacDownloadFailureReason.URL_EXPIRED
        FlacTransferFailureKind.RATE_LIMITED -> FlacDownloadFailureReason.RATE_LIMITED
        FlacTransferFailureKind.INVALID_PAYLOAD -> FlacDownloadFailureReason.INVALID_PAYLOAD
        FlacTransferFailureKind.NETWORK_ERROR,
        FlacTransferFailureKind.HTTP_ERROR,
        null -> FlacDownloadFailureReason.NETWORK_ERROR
    }

    private fun readableErrorMessage(failure: FlacTransferException?, title: String): String = when (failure?.kind) {
        FlacTransferFailureKind.AUTH_FAILED -> "Authentication required/expired in Lossless settings."
        FlacTransferFailureKind.URL_EXPIRED -> "FLAC download link expired before completion."
        FlacTransferFailureKind.RATE_LIMITED -> "Lossless provider rate-limited requests. Try again shortly."
        FlacTransferFailureKind.INVALID_PAYLOAD -> "Source returned non-FLAC/corrupted audio for \"$title\"."
        FlacTransferFailureKind.HTTP_ERROR -> "HTTP ${failure.httpCode ?: ""} error while downloading FLAC.".trim()
        FlacTransferFailureKind.NETWORK_ERROR -> failure.message ?: "Network error while downloading FLAC."
        null -> context.getString(R.string.flac_download_failed)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(
                    "download",
                    context.getString(R.string.downloading),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    private fun hasPostNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun showDownloadError(title: String, message: String) {
        if (!hasPostNotificationPermission()) return
        createNotificationChannel()
        val notification =
            NotificationCompat.Builder(context, "download")
                .setContentTitle(context.getString(R.string.flac_download_failed))
                .setContentText("$title: $message")
                .setSmallIcon(R.drawable.error)
                .build()
        runCatching { NotificationManagerCompat.from(context).notify(title.hashCode(), notification) }
    }

    private fun createForegroundInfo(title: String, progressPercent: Int?): ForegroundInfo {
        val builder = NotificationCompat.Builder(context, "download")
            .setContentTitle(context.getString(R.string.downloading))
            .setContentText(title)
            .setSmallIcon(R.drawable.download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (progressPercent != null) {
            builder.setProgress(100, progressPercent, false)
        } else {
            builder.setProgress(100, 0, true)
        }
        val notification = builder.build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                title.hashCode(),
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(title.hashCode(), notification)
        }
    }

    companion object {
        private const val TAG = "FlacDownloadWorker"
        private const val MAX_WORKER_RETRIES = 3
    }
}
