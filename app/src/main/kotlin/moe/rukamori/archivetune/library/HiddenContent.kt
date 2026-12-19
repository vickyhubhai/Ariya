/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Hidden songs and artists adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.library

import android.content.Context
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.constants.HiddenContentKey
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.home.intelligence.ListenRecord
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.models.ArtistItem
import moe.rukamori.archivetune.innertube.models.PlaylistItem
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.YTItem
import moe.rukamori.archivetune.utils.dataStore
import java.util.Locale

/** A song marked "Not interested": kept out of suggestions, still playable. */
@Serializable
data class HiddenSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String? = null,
    val hiddenAt: Long = 0,
)

/** An artist marked "Don't play": every song credited to them is kept out of suggestions. */
@Serializable
data class HiddenArtist(
    val name: String,
    val browseId: String? = null,
    val hiddenAt: Long = 0,
) {
    val key: String get() = HiddenList.normalize(name)
}

/**
 * What the user asked not to be suggested. Applied only where the app picks
 * songs on its own: autoplay and radio, Daily Mixes and the song shelves on
 * Home. Playlists, Liked songs, downloads and albums are the user's own
 * choices and are never filtered, and a hidden song tapped directly still plays.
 */
data class HiddenList(
    val songs: List<HiddenSong> = emptyList(),
    val artists: List<HiddenArtist> = emptyList(),
) {
    private val songIds: Set<String> by lazy { songs.mapTo(HashSet()) { it.videoId } }
    private val artistIds: Set<String> by lazy { artists.mapNotNullTo(HashSet()) { it.browseId } }
    private val artistKeys: Set<String> by lazy { artists.mapTo(HashSet()) { it.key } }

    val isEmpty: Boolean get() = songs.isEmpty() && artists.isEmpty()

    fun hidesSong(videoId: String?): Boolean = videoId != null && videoId in songIds

    /** Whether any artist on a credit line is hidden. */
    fun hidesArtist(artist: String?, artistId: String? = null): Boolean {
        if (artists.isEmpty()) return false
        if (artistId != null && artistId in artistIds) return true
        if (artist.isNullOrBlank()) return false
        if (normalize(artist) in artistKeys) return true
        return artistNames(artist).any { normalize(it) in artistKeys }
    }

    fun hides(videoId: String?, artist: String?, artistId: String? = null): Boolean =
        hidesSong(videoId) || hidesArtist(artist, artistId)

    fun hides(song: Song): Boolean =
        hidesSong(song.id) || song.artists.any { hidesArtist(it.name, it.id) }

    fun songs(list: List<Song>): List<Song> = if (isEmpty) list else list.filterNot(::hides)

    /** Only song cards are checked on suggestion shelves; album/playlist cards open. */
    fun hides(item: YTItem): Boolean =
        when (item) {
            is SongItem -> hidesSong(item.id) || item.artists.any { artist -> hidesArtist(artist.name, artist.id) }
            else -> false
        }

    fun items(list: List<YTItem>): List<YTItem> = if (isEmpty) list else list.filterNot(::hides)

    fun songs(list: List<Song>, artistName: (Song) -> String): List<Song> =
        if (isEmpty) {
            list
        } else {
            list.filterNot { song -> hidesSong(song.id) || hidesArtist(artistName(song)) }
        }

    /** Listening history rows, so Daily Mixes don't build around hidden songs. */
    fun records(records: List<ListenRecord>): List<ListenRecord> =
        if (isEmpty) {
            records
        } else {
            records.filterNot { record -> hidesSong(record.songId) || hidesArtist(record.artist) }
        }

    companion object {
        val EMPTY = HiddenList()

        private val LIST = Regex("""\s*(?:,|·|\s\(?feat\.?\s|\s\(?ft\.\s|\s\(?featuring\s)\s*""", RegexOption.IGNORE_CASE)
        private val AMPERSAND = Regex("""\s*&\s*""")
        private val LOOSE = Regex("""\s+(?:x|and|with)\s+""", RegexOption.IGNORE_CASE)

        fun artistNames(line: String): List<String> {
            val listed = line.split(LIST).map { it.trim().trimEnd(')') }.filter(String::isNotBlank)
            val joined = listed.flatMap { it.split(AMPERSAND) }
            val loose = joined.flatMap { it.split(LOOSE) }
            return (listed + joined + loose).map(String::trim).filter(String::isNotEmpty).distinct()
        }

        fun mainArtist(line: String): String =
            line.substringBefore(",")
                .substringBefore(" & ")
                .substringBefore(" feat")
                .substringBefore(" ft.")
                .substringBefore(" x ")
                .trim()

        fun normalize(name: String): String =
            name.trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ").removePrefix("the ")
    }
}

@Serializable
private data class HiddenContentData(
    val songs: List<HiddenSong> = emptyList(),
    val artists: List<HiddenArtist> = emptyList(),
)

object HiddenContentJson {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    private val serializer = ListSerializer(HiddenSong.serializer())
    private val artistSerializer = ListSerializer(HiddenArtist.serializer())

    fun decode(raw: String?): HiddenList {
        if (raw.isNullOrBlank()) return HiddenList.EMPTY
        return runCatching {
            val data = json.decodeFromString(HiddenContentData.serializer(), raw)
            HiddenList(data.songs, data.artists)
        }.getOrDefault(HiddenList.EMPTY)
    }

    fun encode(list: HiddenList): String =
        json.encodeToString(HiddenContentData.serializer(), HiddenContentData(list.songs, list.artists))

    fun encodeSongs(songs: List<HiddenSong>): String = json.encodeToString(serializer, songs)

    fun encodeArtists(artists: List<HiddenArtist>): String = json.encodeToString(artistSerializer, artists)
}

/** Keeps hidden songs and artists in DataStore, with a synchronous snapshot for suggestion filters. */
object HiddenContentRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(HiddenList.EMPTY)
    val state: StateFlow<HiddenList> = _state.asStateFlow()

    @Volatile
    var snapshot: HiddenList = HiddenList.EMPTY
        private set

    @Volatile
    private var started = false

    fun init(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }
        val appContext = context.applicationContext
        scope.launch {
            appContext.dataStore.data
                .map { prefs -> HiddenContentJson.decode(prefs[HiddenContentKey]) }
                .distinctUntilChanged()
                .catch { emit(HiddenList.EMPTY) }
                .collect { list ->
                    snapshot = list
                    _state.value = list
                }
        }
    }

    suspend fun update(
        context: Context,
        transform: (HiddenList) -> HiddenList,
    ) {
        mutex.withLock {
            var updated = HiddenList.EMPTY
            context.applicationContext.dataStore.edit { prefs ->
                val current = HiddenContentJson.decode(prefs[HiddenContentKey])
                updated = transform(current)
                prefs[HiddenContentKey] = HiddenContentJson.encode(updated)
            }
            snapshot = updated
            _state.value = updated
        }
    }

    suspend fun hideSong(
        context: Context,
        videoId: String,
        title: String,
        artist: String,
        thumbnailUrl: String?,
    ) {
        val entry = HiddenSong(videoId, title, artist, thumbnailUrl, System.currentTimeMillis())
        update(context) { current ->
            current.copy(songs = listOf(entry) + current.songs.filterNot { it.videoId == videoId })
        }
    }

    suspend fun unhideSong(context: Context, videoId: String) {
        update(context) { current -> current.copy(songs = current.songs.filterNot { it.videoId == videoId }) }
    }

    suspend fun hideArtist(context: Context, name: String, browseId: String?) {
        val entry = HiddenArtist(name, browseId, System.currentTimeMillis())
        update(context) { current ->
            current.copy(artists = listOf(entry) + current.artists.filterNot { it.key == entry.key })
        }
    }

    suspend fun unhideArtist(context: Context, key: String) {
        update(context) { current -> current.copy(artists = current.artists.filterNot { it.key == key }) }
    }
}

fun HiddenList.hidesArtistOf(item: AlbumItem, extraArtistName: String? = null): Boolean =
    hidesArtist(extraArtistName) || item.artists.orEmpty().any { hidesArtist(it.name, it.id) }

fun HiddenList.hidesArtistOf(item: ArtistItem): Boolean = hidesArtist(item.title, item.id)

fun HiddenList.hidesAuthorOf(item: PlaylistItem): Boolean = hidesArtist(item.author?.name, item.author?.id)
