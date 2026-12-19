/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.models

import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_OMV
import moe.rukamori.archivetune.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_UGC
import moe.rukamori.archivetune.ui.utils.resize
import java.io.Serializable
import java.time.LocalDateTime

@Immutable
data class MediaMetadata(
    val id: String,
    val title: String,
    val artists: List<Artist>,
    val duration: Int,
    val thumbnailUrl: String? = null,
    val album: Album? = null,
    val setVideoId: String? = null,
    val spotifyTrackId: String? = null,
    val isrc: String? = null,
    val explicit: Boolean = false,
    val liked: Boolean = false,
    val likedDate: LocalDateTime? = null,
    val inLibrary: LocalDateTime? = null,
    val isMusicVideo: Boolean = false,
) : Serializable {
    companion object {
        private const val serialVersionUID = 1L
    }

    data class Artist(
        val id: String?,
        val name: String,
        val thumbnailUrl: String? = null,
    ) : Serializable {
        companion object {
            private const val serialVersionUID = 1L
        }
    }

    data class Album(
        val id: String,
        val title: String,
    ) : Serializable {
        companion object {
            private const val serialVersionUID = 1L
        }
    }

    fun toSongEntity() =
        SongEntity(
            id = id,
            title = title.cleanMojibake(),
            duration = duration,
            thumbnailUrl = thumbnailUrl,
            albumId = album?.id,
            albumName = album?.title?.cleanMojibake(),
            isrc = isrc,
            explicit = explicit,
            liked = liked,
            likedDate = likedDate,
            inLibrary = inLibrary,
        )
}

private fun String.cleanMojibake(): String {
    if (isEmpty()) return this
    var result = this
    if (result.contains("â") || result.contains("Ã") || result.contains("&amp;")) {
        result = result
            .replace("•", "•")
            .replace("’", "’")
            .replace("‘", "‘")
            .replace("–", "–")
            .replace("—", "—")
            .replace("“", "“")
            .replace("”", "”")
            .replace("…", "…")
            .replace("â€", "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
    }
    return result
}

fun MediaMetadata.toSong() =
    Song(
        song = toSongEntity(),
        artists = artists.map {
            moe.rukamori.archivetune.db.entities.ArtistEntity(
                id = it.id ?: moe.rukamori.archivetune.db.entities.ArtistEntity.generateArtistId(),
                name = it.name.cleanMojibake(),
                thumbnailUrl = it.thumbnailUrl,
            )
        },
        album = album?.let {
            moe.rukamori.archivetune.db.entities.AlbumEntity(
                id = it.id,
                title = it.title.cleanMojibake(),
                songCount = 0,
                duration = 0,
            )
        },
    )

fun Song.toMediaMetadata() =
    MediaMetadata(
        id = song.id,
        title = song.title.cleanMojibake(),
        artists =
            artists.map {
                MediaMetadata.Artist(
                    id = it.id,
                    name = it.name.cleanMojibake(),
                    thumbnailUrl = it.thumbnailUrl,
                )
            },
        duration = song.duration,
        thumbnailUrl = song.thumbnailUrl,
        album =
            album?.let {
                MediaMetadata.Album(
                    id = it.id,
                    title = it.title.cleanMojibake(),
                )
            } ?: song.albumId?.let { albumId ->
                MediaMetadata.Album(
                    id = albumId,
                    title = song.albumName.orEmpty().cleanMojibake(),
                )
            },
        isrc = song.isrc,
        explicit = song.explicit,
    )

fun SongItem.toMediaMetadata() =
    MediaMetadata(
        id = id,
        title = title.cleanMojibake(),
        artists =
            artists.map {
                MediaMetadata.Artist(
                    id = it.id,
                    name = it.name.cleanMojibake(),
                    thumbnailUrl = null,
                )
            },
        duration = duration ?: -1,
        thumbnailUrl = thumbnail.resize(1080, 1080),
        album =
            album?.let {
                MediaMetadata.Album(
                    id = it.id,
                    title = it.name.cleanMojibake(),
                )
            },
        explicit = explicit,
        setVideoId = setVideoId,
        isMusicVideo =
            endpoint?.watchEndpointMusicSupportedConfigs?.watchEndpointMusicConfig?.musicVideoType in
                listOf(MUSIC_VIDEO_TYPE_OMV, MUSIC_VIDEO_TYPE_UGC),
    )
