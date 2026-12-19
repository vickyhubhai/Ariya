/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.download.AudioTagWriter
import moe.rukamori.archivetune.download.Fmp4IndexBuilder
import moe.rukamori.archivetune.download.Mp4EncryptionScanner
import moe.rukamori.archivetune.download.Mp4FlacRemuxer
import moe.rukamori.archivetune.download.WebmOpusRemuxer
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Exports a completely cached track from Media3 [Cache] into user-accessible storage under
 * `Music/Ariya/`, remuxing container formats when appropriate (`mp4-flac` -> `.flac`,
 * `webm-opus` -> `.opus`, finalizing fMP4 seeking indexes) and embedding tags via [AudioTagWriter].
 */
@UnstableApi
object PlaybackMediaCacheExporter {
    private const val TAG = "CacheExporter"

    data class ExportMetadata(
        val title: String,
        val artist: String,
        val album: String? = null,
        val artworkUrl: String? = null,
        val artworkFallbackUrl: String? = null,
        val lyrics: String? = null,
        val year: String? = null,
        val durationMs: Long = 0L,
    )

    suspend fun exportCachedTrack(
        context: Context,
        cache: Cache,
        cacheKey: String,
        audioTagWriter: AudioTagWriter,
        metadata: ExportMetadata,
    ): Uri? = withContext(Dispatchers.IO) {
        val totalLength =
            run {
                val spans = cache.getCachedSpans(cacheKey).sortedBy { it.position }
                if (spans.isEmpty()) return@withContext null
                spans.maxOf { it.position + it.length }
            }

        if (!cache.isCached(cacheKey, 0L, totalLength)) {
            Timber.tag(TAG).d("Cache key %s is not fully cached (%d bytes)", cacheKey, totalLength)
            return@withContext null
        }

        val spans = cache.getCachedSpans(cacheKey).filter { it.isCached }.sortedBy { it.position }
        if (spans.isEmpty()) return@withContext null

        val stagingDir = File(context.cacheDir, "cache_export").apply { mkdirs() }
        val rawFile = File(stagingDir, "export_${cacheKey.hashCode()}.raw")
        val convertedFiles = mutableListOf<File>(rawFile)

        try {
            if (!assembleSpans(spans, totalLength, rawFile)) return@withContext null
            if (Mp4EncryptionScanner.isEncrypted(rawFile)) {
                Timber.tag(TAG).w("Refusing to export DRM-encrypted payload for %s", cacheKey)
                return@withContext null
            }

            var finalFile = rawFile
            var ext = audioTagWriter.detectAudioContainerExtension(finalFile) ?: "m4a"

            if (ext == "m4a" && Mp4FlacRemuxer.isMp4Flac(finalFile)) {
                val flacOut = File(stagingDir, "${rawFile.nameWithoutExtension}.flac")
                convertedFiles += flacOut
                if (Mp4FlacRemuxer.remux(finalFile, flacOut)) {
                    finalFile = flacOut
                    ext = "flac"
                }
            } else if (ext == "webm") {
                val opusOut = File(stagingDir, "${rawFile.nameWithoutExtension}.opus")
                convertedFiles += opusOut
                if (WebmOpusRemuxer.remux(finalFile, opusOut)) {
                    finalFile = opusOut
                    ext = "ogg"
                }
            }

            if (ext == "m4a" && Fmp4IndexBuilder.isFragmentedMp4(finalFile)) {
                Fmp4IndexBuilder.finalizeFmp4(finalFile, metadata.durationMs)
            }

            runCatching {
                audioTagWriter.embedMetadata(
                    audioFile = finalFile,
                    title = metadata.title,
                    artist = metadata.artist,
                    album = metadata.album,
                    artworkUrl = metadata.artworkUrl,
                    artworkFallbackUrl = metadata.artworkFallbackUrl,
                    lyrics = metadata.lyrics,
                    year = metadata.year,
                    requireFlac = (ext == "flac"),
                )
            }

            writeToMediaStore(
                contentResolver = context.contentResolver,
                sourceFile = finalFile,
                fileName = sanitizeFileName("${metadata.artist} - ${metadata.title}.$ext"),
                mimeType = mimeTypeForExtension(ext),
            )
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "Failed to export cached track %s", cacheKey)
            null
        } finally {
            convertedFiles.forEach { runCatching { it.delete() } }
        }
    }

    private fun assembleSpans(spans: List<CacheSpan>, totalLength: Long, dest: File): Boolean {
        var expectedPos = 0L
        FileOutputStream(dest).buffered().use { out ->
            val buf = ByteArray(64 * 1024)
            for (span in spans) {
                if (span.position > expectedPos) return false
                val file = span.file ?: return false
                val skip = expectedPos - span.position
                val readable = (span.length - skip).coerceAtLeast(0L)
                if (readable <= 0L) continue
                FileInputStream(file).use { input ->
                    var skipped = 0L
                    while (skipped < skip) {
                        val s = input.skip(skip - skipped)
                        if (s <= 0) break
                        skipped += s
                    }
                    var remaining = readable
                    while (remaining > 0L) {
                        val read = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        remaining -= read
                        expectedPos += read
                    }
                }
            }
            out.flush()
        }
        return expectedPos >= totalLength && dest.length() > 0L
    }

    private fun writeToMediaStore(
        contentResolver: ContentResolver,
        sourceFile: File,
        fileName: String,
        mimeType: String,
    ): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Ariya")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            val ok = runCatching {
                contentResolver.openOutputStream(uri)?.buffered()?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    out.flush()
                } ?: error("Null OutputStream for $uri")
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                true
            }.getOrDefault(false)
            if (!ok) {
                runCatching { contentResolver.delete(uri, null, null) }
                return null
            }
            return uri
        }
        @Suppress("DEPRECATION")
        val legacyDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), "Ariya").apply {
            mkdirs()
        }
        val destFile = File(legacyDir, fileName)
        FileInputStream(sourceFile).use { input ->
            FileOutputStream(destFile).use { out -> input.copyTo(out) }
        }
        return Uri.fromFile(destFile)
    }

    private fun mimeTypeForExtension(ext: String): String = when (ext) {
        "flac" -> "audio/flac"
        "m4a" -> "audio/mp4"
        "ogg", "opus" -> "audio/ogg"
        "webm" -> "audio/webm"
        "mp3" -> "audio/mpeg"
        else -> "audio/*"
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "track" }
}
