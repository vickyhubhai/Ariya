/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Smart playlist data source adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.db.entities.codecLabel
import moe.rukamori.archivetune.download.DownloadUtil
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Turns this device's Room history, likes and downloads into smart playlist facts. */
@Singleton
class SmartPlaylistFactsSource
    @Inject
    constructor(
        private val database: MusicDatabase,
        private val downloadUtil: DownloadUtil,
    ) {
        val facts: Flow<SmartPlaylistFacts> =
            combine(
                database.events(),
                database.likedSongsByRowIdAsc(),
                database.allSongs(),
                downloadUtil.completedDownloadIds,
                database.allPlaylistSongMapsForDownloads(),
            ) { events, liked, allSongs, completedIds, playlistMaps ->
                val songsById = allSongs.associateBy { it.id }
                val downloaded = completedIds.mapNotNull { songsById[it] }
                SmartPlaylistFacts(
                    history =
                        events.map { event ->
                            SmartPlaylistPlay(
                                song = event.song.toSmartPlaylistSong(),
                                playedAtMs = event.event.timestamp.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                            )
                        },
                    liked = liked.map { it.song.toSmartPlaylistSong() },
                    downloaded = downloaded.map { it.song.toSmartPlaylistSong() },
                    losslessIds =
                        downloaded
                            .filter { it.format?.bitsPerSample != null || it.format?.codecLabel() == "FLAC" }
                            .mapTo(HashSet()) { it.id },
                    playlistSongs = playlistMaps.mapNotNull { songsById[it.songId]?.song?.toSmartPlaylistSong() },
                )
            }
    }

internal fun SongEntity.toSmartPlaylistSong(artist: String = "") =
    SmartPlaylistSong(
        id = id,
        title = title,
        artist = artist,
        albumId = albumId,
        albumName = albumName,
        thumbnailUrl = thumbnailUrl,
        durationSec = duration,
        explicit = explicit,
    )

internal fun Song.toSmartPlaylistSong() = song.toSmartPlaylistSong(artists.joinToString(", ") { it.name })
