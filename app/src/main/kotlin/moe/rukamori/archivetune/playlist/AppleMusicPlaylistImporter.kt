/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playlist

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.db.entities.AlbumEntity
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException

/**
 * Parses public Apple Music playlist pages (`music.apple.com/.../playlist/...`) without requiring an
 * Apple Music Developer token, extracting title and tracklist (`serialized-server-data` JSON with
 * OpenGraph/HTML fallback) for YouTube Music matching in Ariya.
 */
object AppleMusicPlaylistImporter {
    private const val TAG = "AppleMusicImporter"

    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    private val APPLE_MUSIC_URL_REGEX = Regex(
        """https?://(?:(?:classical|beta)\.)?music\.apple\.com/[^\s"'<>]+/(?:playlist|album)/[^\s"'<>]+""",
        RegexOption.IGNORE_CASE,
    )

    private val SERIALIZED_SERVER_DATA_REGEX = Regex(
        """<script[^>]*id\s*=\s*["']serialized-server-data["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    private val OG_TITLE_REGEX = Regex(
        """<meta[^>]*property\s*=\s*["']og:title["'][^>]*content\s*=\s*["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )

    private val HTML_TRACK_REGEX = Regex(
        """class\s*=\s*["'][^"']*songs-list-row__song-name[^"']*["'][^>]*>([^<]+)<""",
        RegexOption.IGNORE_CASE,
    )

    private val HTML_ARTIST_REGEX = Regex(
        """class\s*=\s*["'][^"']*songs-list-row__by-line[^"']*["'][^>]*>(.*?)</div>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )

    data class ImportedTrack(
        val title: String,
        val artist: String,
        val album: String? = null,
    )

    data class ImportedPlaylist(
        val title: String,
        val tracks: List<ImportedTrack>,
    ) {
        fun toAriyaSongs(): List<Song> =
            tracks.map { track ->
                Song(
                    song = SongEntity(
                        id = "",
                        title = track.title,
                        albumName = track.album,
                    ),
                    artists = track.artist
                        .split(',', '&', ';')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .ifEmpty { listOf(track.artist.trim()) }
                        .filter { it.isNotEmpty() }
                        .map { ArtistEntity(id = "", name = it) }
                        .ifEmpty { listOf(ArtistEntity(id = "", name = "")) },
                    album =
                        track.album?.takeIf { it.isNotBlank() }?.let {
                            AlbumEntity(id = "", title = it, songCount = 1, duration = 0)
                        },
                )
            }
    }

    fun isAppleMusicUrl(raw: String): Boolean = APPLE_MUSIC_URL_REGEX.containsMatchIn(raw.trim())

    suspend fun fetchPlaylist(
        rawUrl: String,
        okHttpClient: OkHttpClient = OkHttpClient(),
    ): ImportedPlaylist = withContext(Dispatchers.IO) {
        val url = APPLE_MUSIC_URL_REGEX.find(rawUrl.trim())?.value
            ?: throw IllegalArgumentException("Enter a valid Apple Music playlist or album URL.")

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val html = okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Apple Music page returned HTTP ${response.code}")
            }
            response.body.string()
        }

        val parsed = parsePage(html)
        if (parsed.tracks.isEmpty()) {
            Timber.tag(TAG).w("No tracks parsed from Apple Music URL %s", url)
        }
        parsed
    }

    fun parsePage(html: String): ImportedPlaylist {
        var playlistTitle = OG_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?.let(::unescapeHtml)
            ?.removeSuffix("on Apple Music")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Apple Music Playlist"

        val tracks = mutableListOf<ImportedTrack>()
        val seenKeys = HashSet<String>()

        SERIALIZED_SERVER_DATA_REGEX.findAll(html).forEach { match ->
            val rawJson = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (rawJson.isNotEmpty()) {
                runCatching {
                    val root: Any = if (rawJson.startsWith("[")) JSONArray(rawJson) else JSONObject(rawJson)
                    val extractedTitle = extractPlaylistTitle(root)
                    if (!extractedTitle.isNullOrBlank()) {
                        playlistTitle = extractedTitle
                    }
                    collectSerializedTracks(root, tracks, seenKeys)
                }
            }
        }

        if (tracks.isEmpty()) {
            val songTitles = HTML_TRACK_REGEX.findAll(html)
                .mapNotNull { it.groupValues.getOrNull(1)?.let(::unescapeHtml)?.trim() }
                .filter { it.isNotEmpty() }
                .toList()
            val byLines = HTML_ARTIST_REGEX.findAll(html)
                .map { m ->
                    m.groupValues[1].replace(Regex("<[^>]+>"), " ")
                        .let(::unescapeHtml)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                }
                .toList()
            songTitles.forEachIndexed { idx, title ->
                val artist = byLines.getOrNull(idx).orEmpty()
                val key = "${title.lowercase()}|${artist.lowercase()}"
                if (seenKeys.add(key)) {
                    tracks += ImportedTrack(title = title, artist = artist)
                }
            }
        }

        return ImportedPlaylist(title = playlistTitle, tracks = tracks)
    }

    private fun extractPlaylistTitle(node: Any?): String? {
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = extractPlaylistTitle(node.opt(i))
                    if (!found.isNullOrBlank()) return found
                }
            }
            is JSONObject -> {
                val title = node.optString("title").trim()
                val itemKind = node.optString("itemKind")
                if (title.isNotBlank() && (itemKind == "playlist" || itemKind == "album" || node.has("subtitleLinks"))) {
                    return title
                }
                val seoTitle = node.optString("seoTitle").trim()
                if (seoTitle.isNotBlank()) return seoTitle
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = extractPlaylistTitle(node.opt(keys.next()))
                    if (!found.isNullOrBlank()) return found
                }
            }
        }
        return null
    }

    private fun collectSerializedTracks(
        node: Any?,
        out: MutableList<ImportedTrack>,
        seenKeys: MutableSet<String>,
    ) {
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectSerializedTracks(node.opt(i), out, seenKeys)
                }
            }
            is JSONObject -> {
                val title = node.optString("title").trim()
                val artistName = node.optString("artistName").trim().ifEmpty {
                    node.optJSONArray("subtitleLinks")?.optJSONObject(0)?.optString("title")?.trim().orEmpty()
                }
                val hasTrackMarkers =
                    node.has("trackNumber") ||
                        node.has("duration") ||
                        node.optString("itemKind").equals("song", ignoreCase = true) ||
                        node.optString("kind").equals("song", ignoreCase = true) ||
                        node.optString("contentDescriptor").contains("song", ignoreCase = true)

                if (title.isNotBlank() && artistName.isNotBlank() && hasTrackMarkers) {
                    val album = node.optString("albumName").trim().takeIf { it.isNotEmpty() }
                    val dedupKey = "${title.lowercase()}|${artistName.lowercase()}"
                    if (seenKeys.add(dedupKey)) {
                        out += ImportedTrack(title = title, artist = artistName, album = album)
                    }
                }

                val keys = node.keys()
                while (keys.hasNext()) {
                    collectSerializedTracks(node.opt(keys.next()), out, seenKeys)
                }
            }
        }
    }

    private fun unescapeHtml(raw: String): String =
        raw.replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
}
