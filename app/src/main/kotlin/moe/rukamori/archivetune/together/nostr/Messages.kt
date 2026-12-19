/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together implementation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.together.nostr

import androidx.media3.common.MediaItem
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.db.entities.ArtistEntity
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.SongEntity
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.utils.isLocalMediaId
import moe.rukamori.archivetune.utils.makeTimeString

@Serializable
enum class SpeakMode(val title: String, val description: String) {
    HOST_ONLY("Host only", "Only you can speak. Participants listen only."),
    EVERYONE("Everyone", "All participants can speak and mute/unmute themselves."),
    APPROVED_ONLY("Host-approved participants", "Only participants you approve can speak."),
    ;

    companion object {
        fun parse(raw: String?): SpeakMode =
            entries.firstOrNull { it.name == raw } ?: EVERYONE
    }
}

/** A song as a room passes it around: enough for another phone to play it. */
@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val thumb: String? = null,
    val length: String? = null,
    val album: String? = null,
) {
    fun toSong(): Song = Song(
        song = SongEntity(
            id = id,
            title = title,
            duration = parseLengthSeconds(length),
            thumbnailUrl = thumb,
            albumName = album,
            isLocal = false,
        ),
        artists = artist.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { ArtistEntity(id = "", name = it) },
    )

    fun toMediaItem(): MediaItem = toSong().toMediaItem()

    companion object {
        fun of(song: Song): Track? {
            if (song.song.isLocal || song.id.isBlank() || song.id.isLocalMediaId()) return null
            val durationSec = song.song.duration
            val lengthText = if (durationSec > 0) makeTimeString(durationSec * 1000L) else null
            return Track(
                id = song.id,
                title = song.song.title,
                artist = song.artists.joinToString(", ") { it.name },
                thumb = song.song.thumbnailUrl,
                length = lengthText,
                album = song.album?.title ?: song.song.albumName,
            )
        }

        fun of(metadata: MediaMetadata): Track? {
            if (metadata.id.isBlank() || metadata.id.isLocalMediaId()) return null
            val lengthText = if (metadata.duration > 0) makeTimeString(metadata.duration * 1000L) else null
            return Track(
                id = metadata.id,
                title = metadata.title,
                artist = metadata.artists.joinToString(", ") { it.name },
                thumb = metadata.thumbnailUrl,
                length = lengthText,
                album = metadata.album?.title,
            )
        }

        fun of(item: MediaItem): Track? {
            item.metadata?.let { return of(it) }
            val mediaId = item.mediaId
            if (mediaId.isBlank() || mediaId.isLocalMediaId()) return null
            val md = item.mediaMetadata
            return Track(
                id = mediaId,
                title = md.title?.toString().orEmpty(),
                artist = md.artist?.toString() ?: md.subtitle?.toString().orEmpty(),
                thumb = md.artworkUri?.toString(),
                album = md.albumTitle?.toString(),
            )
        }

        private fun parseLengthSeconds(length: String?): Int {
            if (length.isNullOrBlank()) return -1
            val parts = length.trim().split(":").mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                2 -> parts[0] * 60 + parts[1]
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                else -> -1
            }
        }
    }
}

@Serializable
data class Member(
    val id: String,
    val name: String,
    val host: Boolean = false,
    val canSpeak: Boolean = true,
    val muted: Boolean = false,
    val hostMuted: Boolean = false,
    val speakRequested: Boolean = false,
)

/** Everything said in a room. Sent encrypted; relays never see these. */
@Serializable
sealed interface Msg {
    @Serializable @SerialName("hello") data class Hello(val name: String) : Msg

    @Serializable @SerialName("here") data class Here(val name: String) : Msg

    @Serializable @SerialName("bye") data object Bye : Msg

    @Serializable @SerialName("state")
    data class State(
        val seq: Long,
        val host: String,
        val track: Track? = null,
        val private: Boolean = false,
        val playing: Boolean = false,
        val pos: Long = 0,
        val at: Long = 0,
        val next: List<Track> = emptyList(),
        val members: List<Member> = emptyList(),
        val open: Boolean = false,
        val speakMode: String = SpeakMode.EVERYONE.name,
    ) : Msg

    @Serializable @SerialName("end") data object End : Msg

    @Serializable @SerialName("ping") data class Ping(val c: Long) : Msg

    @Serializable @SerialName("pong") data class Pong(val c: Long, val h: Long, val to: String) : Msg

    @Serializable @SerialName("ask") data class Ask(val action: String, val pos: Long = 0, val track: Track? = null) : Msg

    @Serializable @SerialName("chat") data class Chat(val text: String) : Msg

    // ---- The lobby: sealed with the room code ----

    @Serializable @SerialName("pending") data class Pending(val to: String, val host: String) : Msg

    @Serializable @SerialName("admit") data class Admit(val to: String, val key: String, val epoch: Int, val host: String) : Msg

    @Serializable @SerialName("deny") data class Deny(val to: String, val removed: Boolean = false, val host: String = "") : Msg

    // ---- In the room, sealed with the room key ----

    @Serializable @SerialName("voice")
    data class Voice(
        val id: String,
        val seq: Int,
        val data: String,
        val last: Boolean = false,
        val live: Boolean = false,
        val cfg: String? = null,
        val ms: Long = 0,
    ) : Msg

    companion object {
        fun inLobby(m: Msg) = m is Hello || m is Bye || m is Pending || m is Admit || m is Deny || m is End
        val json = Json { classDiscriminator = "t"; ignoreUnknownKeys = true; encodeDefaults = false }
        fun encode(m: Msg) = json.encodeToString(serializer(), m)
        fun decode(s: String): Msg? = runCatching { json.decodeFromString(serializer(), s) }.getOrNull()
    }
}

internal fun targetPosition(state: Msg.State, localNow: Long, offsetMs: Long): Long =
    if (!state.playing) state.pos else (state.pos + (localNow + offsetMs - state.at)).coerceAtLeast(0)

internal fun clockOffset(sentAt: Long, hostAt: Long, receivedAt: Long): Long = hostAt - (sentAt + (receivedAt - sentAt) / 2)
