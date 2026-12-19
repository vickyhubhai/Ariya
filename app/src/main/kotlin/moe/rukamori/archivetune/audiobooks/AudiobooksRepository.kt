/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | LibriVox / Internet Archive audiobooks client adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.audiobooks

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata.MEDIA_TYPE_AUDIO_BOOK
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.resolvers.ExternalStreamBypassRegistry
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class AudiobookItem(
    val id: String,
    val title: String,
    val author: String,
    val runtime: String? = null,
) {
    val coverUrl: String
        get() = "https://archive.org/services/img/$id"
}

data class AudiobookChapter(
    val id: String,
    val number: Int,
    val title: String,
    val durationMs: Long,
)

data class AudiobookPageData(
    val book: AudiobookItem,
    val description: String?,
    val chapters: List<AudiobookChapter>,
)

data class AudiobookProgress(
    val bookId: String,
    val chapterId: String,
    val positionMs: Long,
    val updatedAt: Long,
    val title: String,
    val author: String,
)

@Singleton
class AudiobooksRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private val httpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()

        private val _progress = MutableStateFlow(loadProgress())
        val progress: StateFlow<Map<String, AudiobookProgress>> = _progress.asStateFlow()

        private fun loadProgress(): Map<String, AudiobookProgress> =
            runCatching {
                val arr = JSONArray(prefs.getString("progress", "[]"))
                (0 until arr.length())
                    .map { arr.getJSONObject(it) }
                    .associate { o ->
                        o.getString("book") to
                            AudiobookProgress(
                                bookId = o.getString("book"),
                                chapterId = o.getString("chapter"),
                                positionMs = o.getLong("pos"),
                                updatedAt = o.getLong("at"),
                                title = o.optString("title"),
                                author = o.optString("author"),
                            )
                    }
            }.getOrDefault(emptyMap())

        fun markChapterPlayed(
            chapter: AudiobookChapter,
            book: AudiobookItem,
        ) {
            val updated =
                (_progress.value + (book.id to AudiobookProgress(book.id, chapter.id, 0L, System.currentTimeMillis(), book.title, book.author)))
                    .values
                    .sortedByDescending { it.updatedAt }
                    .take(MAX_BOOKS)
                    .associateBy { it.bookId }
            _progress.value = updated
            val arr = JSONArray()
            updated.values.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("book", p.bookId)
                        .put("chapter", p.chapterId)
                        .put("pos", p.positionMs)
                        .put("at", p.updatedAt)
                        .put("title", p.title)
                        .put("author", p.author),
                )
            }
            prefs.edit { putString("progress", arr.toString()) }
        }

        suspend fun search(
            query: String?,
            page: Int = 1,
        ): List<AudiobookItem> =
            withContext(Dispatchers.IO) {
                val q =
                    buildString {
                        append("collection:$COLLECTION AND mediatype:audio")
                        query
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                            ?.let { text ->
                                val clean = text.replace(Regex("""[^\p{L}\p{N}\s'-]"""), " ").trim()
                                if (clean.isNotEmpty()) append(" AND (title:($clean) OR creator:($clean))")
                            }
                    }
                val url =
                    "$ARCHIVE/advancedsearch.php"
                        .toHttpUrl()
                        .newBuilder()
                        .addQueryParameter("q", q)
                        .addQueryParameter("fl[]", "identifier")
                        .addQueryParameter("fl[]", "title")
                        .addQueryParameter("fl[]", "creator")
                        .addQueryParameter("fl[]", "runtime")
                        .addQueryParameter("sort[]", "downloads desc")
                        .addQueryParameter("rows", PAGE_SIZE.toString())
                        .addQueryParameter("page", page.toString())
                        .addQueryParameter("output", "json")
                        .build()
                val docs = JSONObject(get(url.toString())).getJSONObject("response").getJSONArray("docs")
                (0 until docs.length()).mapNotNull { parseBook(docs.getJSONObject(it)) }
            }

        suspend fun loadBook(id: String): AudiobookPageData =
            withContext(Dispatchers.IO) {
                val root = JSONObject(get("$ARCHIVE/metadata/${Uri.encode(id)}"))
                val meta = root.getJSONObject("metadata")
                val book =
                    AudiobookItem(
                        id = id,
                        title = cleanTitle(textField(meta, "title")).ifEmpty { id },
                        author = cleanAuthor(textField(meta, "creator")),
                        runtime = textField(meta, "runtime").ifEmpty { null },
                    )
                AudiobookPageData(
                    book = book,
                    description = textField(meta, "description").ifEmpty { null }?.let(::stripHtml),
                    chapters = parseChapters(id, root.getJSONArray("files")),
                )
            }

        fun toMediaItem(
            chapter: AudiobookChapter,
            book: AudiobookItem,
        ): MediaItem {
            val streamUrl = streamUrlOf(chapter.id)
            ExternalStreamBypassRegistry.register(streamUrl)
            val meta =
                MediaMetadata(
                    id = chapter.id,
                    title = chapter.title,
                    artists = listOf(MediaMetadata.Artist(id = null, name = book.author)),
                    duration = (chapter.durationMs / 1000L).toInt().takeIf { it > 0 } ?: -1,
                    thumbnailUrl = book.coverUrl,
                    album = MediaMetadata.Album(id = book.id, title = book.title),
                )
            return MediaItem
                .Builder()
                .setMediaId(chapter.id)
                .setUri(streamUrl)
                .setCustomCacheKey(chapter.id)
                .setTag(meta)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata
                        .Builder()
                        .setTitle(chapter.title)
                        .setSubtitle(book.author)
                        .setArtist(book.author)
                        .setAlbumTitle(book.title)
                        .setArtworkUri(book.coverUrl.toUri())
                        .setIsPlayable(true)
                        .setMediaType(MEDIA_TYPE_AUDIO_BOOK)
                        .setExtras(Bundle())
                        .build(),
                ).build()
        }

        internal fun parseChapters(
            bookId: String,
            files: JSONArray,
        ): List<AudiobookChapter> {
            val all = (0 until files.length()).map { files.getJSONObject(it) }
            val format = FORMATS.firstOrNull { f -> all.any { it.optString("format") == f } } ?: return emptyList()
            return all
                .filter { it.optString("format") == format }
                .mapIndexed { index, obj ->
                    val track = obj.optString("track").substringBefore('/').toIntOrNull() ?: (index + 1)
                    AudiobookChapter(
                        id = "$PREFIX$bookId/${obj.optString("name")}",
                        number = track,
                        title = obj.optString("title").ifBlank { "Chapter $track" },
                        durationMs = parseLength(obj.optString("length")),
                    )
                }.sortedWith(compareBy<AudiobookChapter> { it.number }.thenBy { it.id })
        }

        internal fun parseLength(text: String): Long {
            text.toDoubleOrNull()?.let { return (it * 1000).toLong() }
            val parts = text.split(':').mapNotNull { it.toLongOrNull() }
            return when (parts.size) {
                3 -> ((parts[0] * 60 + parts[1]) * 60 + parts[2]) * 1000
                2 -> (parts[0] * 60 + parts[1]) * 1000
                else -> 0L
            }
        }

        internal fun cleanAuthor(raw: String): String {
            val first = raw.split(';').first().replace(Regex("""\s*\(.*?\)"""), "").trim()
            val parts = first.split(',').map { it.trim() }
            return if (parts.size == 2 && !parts[1].contains(' ')) "${parts[1]} ${parts[0]}" else first.ifEmpty { "LibriVox" }
        }

        private fun streamUrlOf(chapterId: String): String {
            val rest = chapterId.removePrefix(PREFIX)
            val item = rest.substringBefore('/')
            val file = rest.substringAfter('/')
            return "$ARCHIVE/download/${Uri.encode(item)}/${file.split('/').joinToString("/") { Uri.encode(it) }}"
        }

        private fun parseBook(doc: JSONObject): AudiobookItem? {
            val id = doc.optString("identifier").ifBlank { return null }
            val title = cleanTitle(textField(doc, "title")).ifBlank { return null }
            return AudiobookItem(
                id = id,
                title = title,
                author = cleanAuthor(textField(doc, "creator")),
                runtime = textField(doc, "runtime").ifEmpty { null },
            )
        }

        private fun textField(
            obj: JSONObject,
            key: String,
        ): String =
            when (val value = obj.opt(key)) {
                is JSONArray -> (0 until value.length()).joinToString(", ") { value.optString(it) }
                null, JSONObject.NULL -> ""
                else -> value.toString()
            }

        private fun cleanTitle(title: String): String =
            title.replace(Regex(""",?\s+by\s+[^,]+$""", RegexOption.IGNORE_CASE), "").trim()

        private fun stripHtml(html: String): String =
            html
                .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("<[^>]+>"), "")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .trim()

        private fun get(url: String): String =
            httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Internet Archive HTTP ${response.code}")
                response.body.string()
            }

        companion object {
            const val PREFIX = "book:"
            private const val PREFS_NAME = "ariya_audiobooks"
            private const val COLLECTION = "librivoxaudio"
            private const val ARCHIVE = "https://archive.org"
            private const val PAGE_SIZE = 30
            private const val MAX_BOOKS = 50
            private val FORMATS = listOf("128Kbps MP3", "VBR MP3", "64Kbps MP3")
        }
    }
