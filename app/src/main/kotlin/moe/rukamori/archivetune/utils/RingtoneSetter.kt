/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.utils

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.download.SafDirectoryManager
import moe.rukamori.archivetune.download.sanitizeFileName
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A song as the phone's ringtone, notification or alarm sound (ported from
 * OpenTune's Ringtones, adapted to Ariya's local/FLAC download layout).
 *
 * A local MediaStore song is used where it is. A downloaded FLAC lives in the
 * public Music tree (or a user-picked SAF folder), so a copy is published to
 * `Ringtones/Ariya`, marked as a ringtone rather than music so it doesn't turn
 * up in music apps. Media3 (lossy) cache downloads have no stable file path
 * and are not offered.
 */
object RingtoneSetter {

    enum class Kind(val type: Int, val column: String) {
        RINGTONE(RingtoneManager.TYPE_RINGTONE, MediaStore.Audio.Media.IS_RINGTONE),
        NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION, MediaStore.Audio.Media.IS_NOTIFICATION),
        ALARM(RingtoneManager.TYPE_ALARM, MediaStore.Audio.Media.IS_ALARM),
    }

    /** Android only lets an app change the default sounds after this grant. */
    fun allowed(context: Context): Boolean = Settings.System.canWrite(context)

    /** The readable audio [Song] can be made a sound from, or null when it has none on-device. */
    suspend fun findSource(context: Context, song: Song): Uri? = withContext(Dispatchers.IO) {
        if (song.song.isLocal) {
            // Local songs are stored under their MediaStore content URI.
            runCatching { Uri.parse(song.id) }.getOrNull()
                ?.takeIf { it.scheme == "content" }
        } else if (song.song.dateDownload != null) {
            findDownloadedFlac(context, song)
        } else {
            null
        }
    }

    suspend fun canUse(context: Context, song: Song): Boolean = findSource(context, song) != null

    /** Sets [song] as the default sound of [kind]; returns the URI it was set from. */
    suspend fun set(context: Context, song: Song, kind: Kind): Uri = withContext(Dispatchers.IO) {
        val source = findSource(context, song) ?: error("No on-device audio for this song")
        val uri = if (song.song.isLocal) {
            source
        } else {
            publish(context, song, source, kind)
        }
        RingtoneManager.setActualDefaultRingtoneUri(context, kind.type, uri)
        uri
    }

    private suspend fun findDownloadedFlac(context: Context, song: Song): Uri? {
        val artist = song.artists.firstOrNull()?.name.orEmpty()
        val album = song.album?.title ?: song.song.albumName.orEmpty()
        val normalizedArtist = sanitizeFileName(artist.ifBlank { "Unknown Artist" })
        val normalizedAlbum = sanitizeFileName(album)
        val fileName = "${sanitizeFileName(song.title)}.flac"

        val treeUriString = context.dataStore.getAsync(
            moe.rukamori.archivetune.constants.DownloadLocationUriKey, "",
        )
        if (treeUriString.isNotEmpty()) {
            val manager = SafDirectoryManager(context)
            val albumDir = manager.getOrCreateAlbumDirectory(
                Uri.parse(treeUriString), normalizedArtist, normalizedAlbum,
            )
            return albumDir?.findFile(fileName)?.takeIf { it.exists() }?.uri
        }

        @Suppress("DEPRECATION")
        val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
        val candidates = listOf(
            File(File(File(musicDir, "Ariya"), normalizedArtist), normalizedAlbum),
            File(File(File(musicDir, "YumaPlayer"), normalizedArtist), normalizedAlbum),
        )
        return candidates
            .map { File(it, fileName) }
            .firstOrNull { it.exists() }
            ?.let { Uri.fromFile(it) }
    }

    private fun publish(context: Context, song: Song, source: Uri, kind: Kind): Uri {
        val name = fileName(song)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.TITLE, song.title)
            put(MediaStore.Audio.Media.ARTIST, song.artists.firstOrNull()?.name.orEmpty())
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/flac")
            put(MediaStore.Audio.Media.IS_MUSIC, 0)
            put(kind.column, 1)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            existing(context, collection, name)?.let { uri ->
                resolver.update(uri, ContentValues().apply { put(kind.column, 1) }, null, null)
                return uri
            }
            values.put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_RINGTONES}/Ariya")
            values.put(MediaStore.Audio.Media.IS_PENDING, 1)
            val uri = resolver.insert(collection, values) ?: error("Couldn't add the ringtone")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    resolver.openInputStream(source)?.use { it.copyTo(out) }
                        ?: error("Couldn't read the song file")
                } ?: error("Couldn't write the ringtone")
                resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            return uri
        }
        // Android 9 and older: write the copy to shared storage (needs the
        // storage permission, which the first-set flow surfaces as needed).
        @Suppress("DEPRECATION")
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES),
            "Ariya",
        ).apply { mkdirs() }
        val target = File(dir, name)
        if (!target.exists()) {
            context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } ?: error("Couldn't read the song file")
        }
        @Suppress("DEPRECATION")
        values.put(MediaStore.Audio.Media.DATA, target.absolutePath)
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        return existing(context, collection, name)
            ?: resolver.insert(collection, values)
            ?: error("Couldn't add the ringtone")
    }

    @android.annotation.SuppressLint("Recycle") // closed by use below
    private fun existing(context: Context, collection: Uri, name: String): Uri? {
        val cursor = context.contentResolver.query(
            collection,
            arrayOf(MediaStore.Audio.Media._ID),
            "${MediaStore.Audio.Media.DISPLAY_NAME} = ?",
            arrayOf(name),
            null,
        ) ?: return null
        return cursor.use { c ->
            if (c.moveToFirst()) ContentUris.withAppendedId(collection, c.getLong(0)) else null
        }
    }

    /** "Artist - Title.flac", with characters file systems refuse taken out. */
    internal fun fileName(song: Song): String {
        val artist = song.artists.firstOrNull()?.name.orEmpty()
        val base = listOf(artist, song.title)
            .filter { it.isNotBlank() }
            .joinToString(" - ")
            .ifBlank { song.id }
        return sanitizeFileName(base).take(120) + ".flac"
    }
}
