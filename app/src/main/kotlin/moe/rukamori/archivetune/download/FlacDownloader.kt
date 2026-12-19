/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.download

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.ariya.music.R
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.constants.DownloadLocationUriKey
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.getAsync
import java.io.File
import java.util.concurrent.TimeUnit

enum class FlacDownloadStatus {
    QUEUED,
    RESOLVING,
    DOWNLOADING,
    TAGGING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

enum class FlacDownloadFailureReason {
    SOURCE_UNAVAILABLE,
    AUTH_FAILED,
    URL_EXPIRED,
    RATE_LIMITED,
    INVALID_PAYLOAD,
    STORAGE_ERROR,
    NETWORK_ERROR,
}

data class FlacDownloadProgress(
    val songId: String,
    val title: String,
    val status: FlacDownloadStatus,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val qualityLabel: String? = null,
    val savedPath: String? = null,
    val failureReason: FlacDownloadFailureReason? = null,
    val errorMessage: String? = null,
) {
    val progressFraction: Float?
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}

data class FlacBatchTrack(
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
)

object FlacDownloader {
    private val _states = MutableStateFlow<Map<String, FlacDownloadProgress>>(emptyMap())
    val states: StateFlow<Map<String, FlacDownloadProgress>> = _states.asStateFlow()

    internal fun updateState(progress: FlacDownloadProgress) {
        _states.update { current -> current + (progress.songId to progress) }
    }

    internal fun clearState(songId: String) {
        _states.update { current -> current - songId }
    }

    internal fun workName(songId: String): String = "flac_download_$songId"

    internal fun tempPartFile(context: Context, songId: String): File {
        val dir = File(context.cacheDir, "flac_parts").apply { mkdirs() }
        val key = "${songId.hashCode().toUInt().toString(16)}_${songId.length}"
        return File(dir, "flac_$key.part")
    }

    internal fun cleanupTempFiles(context: Context, songId: String) {
        val partFile = tempPartFile(context, songId)
        val idxFile = File(partFile.parentFile, "${partFile.name}.idx")
        val stagingFile = File(partFile.parentFile, "${partFile.name}.verified.flac")
        val remuxFile = File(partFile.parentFile, "${partFile.name}.remux.flac")
        runCatching { partFile.delete() }
        runCatching { idxFile.delete() }
        runCatching { stagingFile.delete() }
        runCatching { remuxFile.delete() }
    }

    fun downloadFlac(
        context: Context,
        songId: String,
        title: String,
        artist: String,
        album: String,
        forceReplace: Boolean = false,
    ) {
        if (songId.isBlank()) return
        val normalizedArtist = artist.ifBlank { "Unknown Artist" }
        val data =
            Data.Builder()
                .putString("songId", songId)
                .putString("title", title.ifBlank { songId })
                .putString("artist", normalizedArtist)
                .putString("album", album)
                .build()

        val constraints =
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

        val request =
            OneTimeWorkRequestBuilder<FlacDownloadWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .setInputData(data)
                .build()

        updateState(
            FlacDownloadProgress(
                songId = songId,
                title = title.ifBlank { songId },
                status = FlacDownloadStatus.QUEUED,
            ),
        )

        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(songId),
            if (forceReplace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun downloadFlacBatch(
        context: Context,
        tracks: List<FlacBatchTrack>,
        forceReplace: Boolean = false,
    ) {
        if (tracks.isEmpty()) return
        val seen = HashSet<String>(tracks.size)
        var queuedCount = 0
        tracks.forEach { track ->
            if (track.songId.isNotBlank() && seen.add(track.songId)) {
                downloadFlac(
                    context = context,
                    songId = track.songId,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    forceReplace = forceReplace,
                )
                queuedCount++
            }
        }
        if (queuedCount > 0) {
            Toast.makeText(
                context,
                context.getString(R.string.downloading) + " ($queuedCount FLAC)",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun cancelFlac(context: Context, songId: String) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(workName(songId))
        cleanupTempFiles(context, songId)
        val prev = _states.value[songId]
        if (prev != null) {
            updateState(
                prev.copy(
                    status = FlacDownloadStatus.CANCELLED,
                    speedBytesPerSec = 0L,
                    errorMessage = null,
                    failureReason = null,
                ),
            )
        }
        clearState(songId)
    }

    fun deleteFlac(
        context: Context,
        songId: String,
        title: String,
        artist: String,
        album: String,
    ) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(workName(songId))
        workManager.pruneWork()
        clearState(songId)

        CoroutineScope(Dispatchers.IO).launch {
            cleanupTempFiles(context, songId)
            val treeUriString = context.dataStore.getAsync(DownloadLocationUriKey, "")
            val fileName = "${sanitizeFileName(title)}.flac"
            val normalizedArtist = sanitizeFileName(artist.ifBlank { "Unknown Artist" })
            val normalizedAlbum = sanitizeFileName(album)
            var deleted = false
            var targetPath = ""

            if (treeUriString.isNotEmpty()) {
                val treeUri = Uri.parse(treeUriString)
                val safDirectoryManager = SafDirectoryManager(context)
                val albumDir = safDirectoryManager.getOrCreateAlbumDirectory(treeUri, normalizedArtist, normalizedAlbum)
                if (albumDir != null) {
                    val existingFile = albumDir.findFile(fileName)
                    if (existingFile != null && existingFile.exists()) {
                        targetPath = existingFile.uri.path ?: fileName
                        deleted = existingFile.delete()
                    }
                }
                safDirectoryManager.clearCache()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val mediaDeletedPath = deleteFromMediaStore(
                        context = context,
                        artistFolder = normalizedArtist,
                        albumFolder = normalizedAlbum,
                        fileName = fileName,
                    )
                    if (mediaDeletedPath != null) {
                        deleted = true
                        targetPath = mediaDeletedPath
                    }
                }
                if (!deleted) {
                    @Suppress("DEPRECATION")
                    val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                    val ariyaFile = File(File(File(musicDir, "Ariya"), normalizedArtist), normalizedAlbum)
                        .let { File(it, fileName) }
                    val legacyFile = File(File(File(musicDir, "YumaPlayer"), normalizedArtist), normalizedAlbum)
                        .let { File(it, fileName) }
                    val targetFile = if (ariyaFile.exists()) ariyaFile else legacyFile
                    if (targetFile.exists()) {
                        targetPath = targetFile.absolutePath
                        deleted = targetFile.delete()
                    }
                }
            }

            if (deleted) {
                runCatching {
                    val entryPoint = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        FlacDownloaderEntryPoint::class.java,
                    )
                    val existingSong = entryPoint.database().song(songId).first()?.song
                    if (existingSong != null && existingSong.dateDownload != null) {
                        entryPoint.database().update(existingSong.copy(dateDownload = null))
                    }
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.flac_download_deleted, targetPath),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    fun formatProgressSummary(progress: FlacDownloadProgress): String = when (progress.status) {
        FlacDownloadStatus.QUEUED -> "Queued for FLAC download…"
        FlacDownloadStatus.RESOLVING -> "Resolving lossless source…"
        FlacDownloadStatus.DOWNLOADING -> buildList {
            if (progress.totalBytes > 0L) {
                val pct = ((progress.bytesDownloaded * 100L) / progress.totalBytes).coerceIn(0L, 100L)
                add("$pct% · ${formatMegabytes(progress.bytesDownloaded)} / ${formatMegabytes(progress.totalBytes)} MB")
            } else if (progress.bytesDownloaded > 0L) {
                add("${formatMegabytes(progress.bytesDownloaded)} MB")
            }
            if (progress.speedBytesPerSec > 0L) {
                add(formatSpeed(progress.speedBytesPerSec))
            }
            progress.qualityLabel?.takeIf { it.isNotBlank() }?.let(::add)
        }.joinToString(" · ").ifBlank { "Downloading FLAC…" }
        FlacDownloadStatus.TAGGING -> "Embedding tags & cover art…"
        FlacDownloadStatus.SAVING -> "Saving verified FLAC…"
        FlacDownloadStatus.COMPLETED -> listOfNotNull(
            progress.qualityLabel?.takeIf { it.isNotBlank() },
            "Tap to delete .flac file",
        ).joinToString(" · ")
        FlacDownloadStatus.FAILED -> progress.errorMessage ?: "FLAC unavailable. Tap to retry."
        FlacDownloadStatus.CANCELLED -> "Cancelled"
    }

    private fun formatMegabytes(bytes: Long): String =
        String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024.0))

    private fun formatSpeed(bytesPerSec: Long): String = if (bytesPerSec >= 1024L * 1024L) {
        String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
    } else {
        "${(bytesPerSec / 1024L).coerceAtLeast(1L)} KB/s"
    }

    internal fun buildRelativeMusicPath(artist: String, album: String): String =
        "${Environment.DIRECTORY_MUSIC}/Ariya/${sanitizeFileName(artist.ifBlank { "Unknown Artist" })}/${sanitizeFileName(album)}/"

    private fun deleteFromMediaStore(
        context: Context,
        artistFolder: String,
        albumFolder: String,
        fileName: String,
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val relWithSlash = "${Environment.DIRECTORY_MUSIC}/Ariya/$artistFolder/$albumFolder/"
        val relWithoutSlash = relWithSlash.trimEnd('/')
        val projection = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME)
        val selection =
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND (${MediaStore.Audio.Media.RELATIVE_PATH} = ? OR ${MediaStore.Audio.Media.RELATIVE_PATH} = ?)"
        val args = arrayOf(fileName, relWithSlash, relWithoutSlash)

        var deletedPath: String? = null
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val itemUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    if (context.contentResolver.delete(itemUri, null, null) > 0) {
                        deletedPath = "$relWithSlash$fileName"
                    }
                }
            }
        }
        return deletedPath
    }
}
