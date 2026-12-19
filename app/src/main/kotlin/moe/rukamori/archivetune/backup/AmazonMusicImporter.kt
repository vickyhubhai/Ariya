/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Amazon Music GDPR archive importer adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.db.entities.PlaylistEntity
import moe.rukamori.archivetune.db.entities.PlaylistSongMap
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.models.toMediaMetadata
import java.io.BufferedReader
import java.io.InputStreamReader
import java.time.LocalDateTime
import java.util.zip.ZipInputStream

data class AmazonImportSummary(
    val playlists: Int = 0,
    val playlistSongs: Int = 0,
    val likedSongs: Int = 0,
    val artists: Int = 0,
)

object AmazonMusicImporter {
    data class ParsedTrack(
        val title: String,
        val artist: String,
    )

    suspend fun importArchive(
        context: Context,
        uri: Uri,
        database: MusicDatabase,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<AmazonImportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val csvEntries = readArchiveEntries(context, uri)
                require(csvEntries.isNotEmpty()) { "No CSV files found in archive" }

                val playlists = LinkedHashMap<String, MutableList<ParsedTrack>>()
                val likes = mutableListOf<ParsedTrack>()
                val artists = linkedSetOf<String>()

                csvEntries.forEach { (name, content) ->
                    val lower = name.lowercase()
                    val rows = parseCsv(content)
                    if (rows.size < 2) return@forEach
                    val header = rows.first().map { it.lowercase().trim() }
                    val titleIdx = header.indexOfFirst { it in setOf("trackname", "track_name", "title", "song", "name") }
                    val artistIdx = header.indexOfFirst { it in setOf("artistname", "artist_name", "artist") }
                    val playlistIdx = header.indexOfFirst { it in setOf("playlistname", "playlist_name", "playlist") }

                    when {
                        "artist" in lower && artistIdx >= 0 && titleIdx < 0 -> {
                            rows.drop(1).mapNotNull { it.getOrNull(artistIdx)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                                .forEach(artists::add)
                        }
                        titleIdx >= 0 -> {
                            rows.drop(1).forEach { cols ->
                                val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
                                val artist = if (artistIdx >= 0) cols.getOrNull(artistIdx)?.trim().orEmpty() else ""
                                if (title.isBlank()) return@forEach
                                val track = ParsedTrack(title = title, artist = artist)
                                val plName = if (playlistIdx >= 0) cols.getOrNull(playlistIdx)?.trim() else null
                                when {
                                    !plName.isNullOrBlank() -> playlists.getOrPut(plName) { mutableListOf() }.add(track)
                                    "playlist" in lower -> {
                                        val fallbackName = name.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Amazon Playlist" }
                                        playlists.getOrPut(fallbackName) { mutableListOf() }.add(track)
                                    }
                                    "like" in lower || "favorite" in lower || "library" in lower -> likes += track
                                    else -> likes += track
                                }
                            }
                        }
                    }
                }

                val totalLookups = playlists.values.sumOf { it.size } + likes.size + artists.size
                var done = 0
                var importedPlaylists = 0
                var importedPlaylistSongs = 0
                var importedLikes = 0
                var importedArtists = 0

                playlists.forEach { (playlistName, tracks) ->
                    val matchedSongs = mutableListOf<SongItem>()
                    tracks.forEach { t ->
                        matchSongOnYouTube(t.title, t.artist)?.let { matchedSongs += it }
                        done++
                        onProgress(done, totalLookups)
                    }
                    if (matchedSongs.isNotEmpty()) {
                        database.withTransaction {
                            val entity = PlaylistEntity(name = playlistName)
                            insert(entity)
                            matchedSongs.forEachIndexed { idx, songItem ->
                                val meta = songItem.toMediaMetadata()
                                insert(meta)
                                insert(
                                    PlaylistSongMap(
                                        songId = songItem.id,
                                        playlistId = entity.id,
                                        position = idx,
                                    ),
                                )
                            }
                        }
                        importedPlaylists++
                        importedPlaylistSongs += matchedSongs.size
                    }
                }

                likes.forEach { t ->
                    val matched = matchSongOnYouTube(t.title, t.artist)
                    if (matched != null) {
                        database.withTransaction {
                            insert(matched.toMediaMetadata())
                            val existing = getSongByIdBlocking(matched.id)
                            if (existing != null) {
                                update(existing.song.copy(liked = true, likedDate = existing.song.likedDate ?: LocalDateTime.now()))
                            }
                        }
                        importedLikes++
                    }
                    done++
                    onProgress(done, totalLookups)
                }

                artists.forEach { artistName ->
                    val found =
                        YouTube
                            .search(query = artistName, filter = YouTube.SearchFilter.FILTER_ARTIST, useAccountContext = false)
                            .getOrNull()
                            ?.items
                            ?.filterIsInstance<ArtistItem>()
                            ?.firstOrNull()
                    if (found != null) {
                        database.withTransaction {
                            val existing = getArtistById(found.id)
                            val updated =
                                (existing ?: ArtistEntity(id = found.id, name = found.title, thumbnailUrl = found.thumbnail, channelId = found.channelId))
                                    .copy(bookmarkedAt = LocalDateTime.now())
                            upsert(updated)
                        }
                        importedArtists++
                    }
                    done++
                    onProgress(done, totalLookups)
                }

                AmazonImportSummary(
                    playlists = importedPlaylists,
                    playlistSongs = importedPlaylistSongs,
                    likedSongs = importedLikes,
                    artists = importedArtists,
                )
            }
        }

    private suspend fun matchSongOnYouTube(
        title: String,
        artist: String,
    ): SongItem? {
        val query = "$title $artist".trim()
        return YouTube
            .search(query = query, filter = YouTube.SearchFilter.FILTER_SONG, useAccountContext = false)
            .getOrNull()
            ?.items
            ?.filterIsInstance<SongItem>()
            ?.firstOrNull()
    }

    private fun readArchiveEntries(
        context: Context,
        uri: Uri,
    ): List<Pair<String, String>> {
        val entries = mutableListOf<Pair<String, String>>()
        val stream = context.contentResolver.openInputStream(uri) ?: return emptyList()
        stream.use { input ->
            val name = uri.lastPathSegment.orEmpty().lowercase()
            val isZip = name.endsWith(".zip") || context.contentResolver.getType(uri)?.contains("zip") == true
            if (isZip) {
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && entry.name.endsWith(".csv", ignoreCase = true)) {
                            val text = BufferedReader(InputStreamReader(zip, Charsets.UTF_8)).readText()
                            entries += entry.name to text
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } else {
                entries += (uri.lastPathSegment ?: "import.csv") to BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }
        }
        return entries
    }

    internal fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        text.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val row = mutableListOf<String>()
            val cell = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            cell.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == ',' && !inQuotes -> {
                        row += cell.toString()
                        cell.clear()
                    }
                    else -> cell.append(ch)
                }
                i++
            }
            row += cell.toString()
            rows += row
        }
        return rows
    }
}
