/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | OpenSubsonic / Navidrome / Airsonic client adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.subsonic

import android.content.Context
import android.os.Bundle
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata.MEDIA_TYPE_MUSIC
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.resolvers.ExternalStreamBypassRegistry
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class SubsonicServerConfig(
    val url: String,
    val user: String,
    val token: String,
    val salt: String,
    val serverType: String?,
)

data class SubsonicSong(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val coverId: String?,
    val durationSec: Int,
    val suffix: String?,
    val bitRate: Int?,
)

data class SubsonicAlbum(
    val id: String,
    val name: String,
    val artist: String,
    val artistId: String?,
    val coverId: String?,
    val songCount: Int,
    val year: Int?,
)

data class SubsonicArtist(
    val id: String,
    val name: String,
    val coverId: String?,
    val albumCount: Int,
)

data class SubsonicPlaylist(
    val id: String,
    val name: String,
    val songCount: Int,
    val coverId: String?,
)

data class SubsonicSearchResults(
    val artists: List<SubsonicArtist>,
    val albums: List<SubsonicAlbum>,
    val songs: List<SubsonicSong>,
)

@Singleton
class SubsonicRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private val json = Json { ignoreUnknownKeys = true }
        private val httpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()

        private val _server = MutableStateFlow(readSavedServer())
        val server: StateFlow<SubsonicServerConfig?> = _server.asStateFlow()

        init {
            activeRepository = this
        }

        private fun readSavedServer(): SubsonicServerConfig? {
            val url = prefs.getString(K_URL, null) ?: return null
            val user = prefs.getString(K_USER, null) ?: return null
            val token = prefs.getString(K_TOKEN, null) ?: return null
            val salt = prefs.getString(K_SALT, null) ?: return null
            return SubsonicServerConfig(url, user, token, salt, prefs.getString(K_TYPE, null))
        }

        suspend fun connect(
            address: String,
            user: String,
            password: String,
        ): Result<SubsonicServerConfig> =
            withContext(Dispatchers.IO) {
                runCatching {
                    val salt = randomSalt()
                    val token = md5(password + salt)
                    val candidates = baseUrls(address)
                    require(candidates.isNotEmpty()) { "Invalid server address" }
                    var lastError: Throwable? = null
                    for (base in candidates) {
                        val trial = SubsonicServerConfig(base, user.trim(), token, salt, null)
                        val ping = runCatching { call(trial, "ping") }
                        if (ping.isSuccess) {
                            val body = ping.getOrThrow()
                            val connected = trial.copy(serverType = body["type"].string())
                            prefs.edit {
                                putString(K_URL, connected.url)
                                putString(K_USER, connected.user)
                                putString(K_TOKEN, connected.token)
                                putString(K_SALT, connected.salt)
                                putString(K_TYPE, connected.serverType)
                            }
                            _server.value = connected
                            return@runCatching connected
                        }
                        lastError = ping.exceptionOrNull()
                    }
                    throw lastError ?: IOException("Couldn't reach Subsonic server")
                }
            }

        fun disconnect() {
            prefs.edit { clear() }
            _server.value = null
        }

        suspend fun getAlbums(
            type: String = "newest",
            size: Int = 40,
        ): List<SubsonicAlbum> =
            get("getAlbumList2", "type" to type, "size" to size.toString())["albumList2"]
                .obj()["album"]
                .list()
                .map(::parseAlbum)

        suspend fun getAlbum(id: String): Pair<SubsonicAlbum, List<SubsonicSong>> {
            val albumObj = get("getAlbum", "id" to id)["album"].obj()
            return parseAlbum(albumObj) to albumObj["song"].list().map(::parseSong)
        }

        suspend fun getArtists(): List<SubsonicArtist> =
            get("getArtists")["artists"]
                .obj()["index"]
                .list()
                .flatMap { it.obj()["artist"].list() }
                .map(::parseArtist)

        suspend fun getArtist(id: String): Pair<SubsonicArtist, List<SubsonicAlbum>> {
            val artistObj = get("getArtist", "id" to id)["artist"].obj()
            return parseArtist(artistObj) to artistObj["album"].list().map(::parseAlbum)
        }

        suspend fun getPlaylists(): List<SubsonicPlaylist> =
            get("getPlaylists")["playlists"].obj()["playlist"].list().map(::parsePlaylist)

        suspend fun getPlaylist(id: String): Pair<SubsonicPlaylist, List<SubsonicSong>> {
            val playlistObj = get("getPlaylist", "id" to id)["playlist"].obj()
            return parsePlaylist(playlistObj) to playlistObj["entry"].list().map(::parseSong)
        }

        suspend fun search(query: String): SubsonicSearchResults {
            val res =
                get(
                    "search3",
                    "query" to query,
                    "artistCount" to "10",
                    "albumCount" to "20",
                    "songCount" to "50",
                )["searchResult3"].obj()
            return SubsonicSearchResults(
                artists = res["artist"].list().map(::parseArtist),
                albums = res["album"].list().map(::parseAlbum),
                songs = res["song"].list().map(::parseSong),
            )
        }

        suspend fun getRandomSongs(size: Int = 40): List<SubsonicSong> =
            get("getRandomSongs", "size" to size.toString())["randomSongs"].obj()["song"].list().map(::parseSong)

        fun streamUrlForSong(songId: String): String? {
            val config = _server.value ?: return null
            val rawId = songId.removePrefix(PREFIX)
            val built = buildUrl(config, "stream", "id" to rawId, "format" to "raw").toString()
            ExternalStreamBypassRegistry.register(built)
            return built
        }

        fun coverUrl(
            coverId: String?,
            size: Int = 600,
        ): String? {
            val config = _server.value ?: return null
            val cleanCover = coverId?.takeIf { it.isNotBlank() } ?: return null
            return buildUrl(config, "getCoverArt", "id" to cleanCover, "size" to size.toString()).toString()
        }

        fun toMediaItem(song: SubsonicSong): MediaItem {
            val mediaId = "$PREFIX${song.id}"
            val resolvedStreamUrl = streamUrlForSong(mediaId) ?: ""
            val resolvedCover = coverUrl(song.coverId)
            val meta =
                MediaMetadata(
                    id = mediaId,
                    title = song.title,
                    artists = listOf(MediaMetadata.Artist(id = null, name = song.artist.ifBlank { "Unknown" })),
                    duration = song.durationSec,
                    thumbnailUrl = resolvedCover,
                    album = song.album?.let { MediaMetadata.Album(id = "", title = it) },
                )
            return MediaItem
                .Builder()
                .setMediaId(mediaId)
                .setUri(resolvedStreamUrl.ifBlank { mediaId })
                .setCustomCacheKey(mediaId)
                .setTag(meta)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata
                        .Builder()
                        .setTitle(song.title)
                        .setSubtitle(song.artist)
                        .setArtist(song.artist)
                        .setAlbumTitle(song.album)
                        .setArtworkUri(resolvedCover?.toUri())
                        .setIsPlayable(true)
                        .setMediaType(MEDIA_TYPE_MUSIC)
                        .setExtras(Bundle())
                        .build(),
                ).build()
        }

        private suspend fun get(
            method: String,
            vararg params: Pair<String, String>,
        ): JsonObject =
            withContext(Dispatchers.IO) {
                val config = _server.value ?: throw IOException("No Subsonic server connected")
                call(config, method, *params)
            }

        private fun call(
            config: SubsonicServerConfig,
            method: String,
            vararg params: Pair<String, String>,
        ): JsonObject {
            val request = Request.Builder().url(buildUrl(config, method, *params)).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Server HTTP ${response.code}")
                return parseResponse(response.body.string())
            }
        }

        internal fun parseResponse(text: String): JsonObject {
            val root =
                runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                    ?: throw IOException("Invalid Subsonic JSON response")
            val body = root["subsonic-response"].obj()
            if (body["status"].string() != "ok") {
                val err = body["error"].obj()
                val message = err["message"].string() ?: "Subsonic request failed"
                throw IOException(if (err["code"].int() == 40) "Wrong username or password" else message)
            }
            return body
        }

        internal fun buildUrl(
            config: SubsonicServerConfig,
            method: String,
            vararg params: Pair<String, String>,
        ): HttpUrl {
            val base = config.url.toHttpUrlOrNull() ?: throw IOException("Invalid server address")
            return base
                .newBuilder()
                .addPathSegment("rest")
                .addPathSegment(method)
                .addQueryParameter("u", config.user)
                .addQueryParameter("t", config.token)
                .addQueryParameter("s", config.salt)
                .addQueryParameter("v", API_VERSION)
                .addQueryParameter("c", CLIENT_NAME)
                .addQueryParameter("f", "json")
                .apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }
                .build()
        }

        internal fun baseUrls(address: String): List<String> {
            val trimmed = address.trim().trimEnd('/')
            if (trimmed.isEmpty()) return emptyList()
            val tries = if ("://" in trimmed) listOf(trimmed) else listOf("https://$trimmed", "http://$trimmed")
            return tries.mapNotNull { it.toHttpUrlOrNull()?.toString()?.trimEnd('/') }
        }

        private fun parseSong(e: JsonElement): SubsonicSong {
            val o = e.obj()
            return SubsonicSong(
                id = o["id"].string().orEmpty(),
                title = o["title"].string().orEmpty(),
                artist = o["artist"].string().orEmpty(),
                album = o["album"].string(),
                coverId = o["coverArt"].string(),
                durationSec = o["duration"].int() ?: -1,
                suffix = o["suffix"].string(),
                bitRate = o["bitRate"].int(),
            )
        }

        private fun parseAlbum(e: JsonElement): SubsonicAlbum {
            val o = e.obj()
            return SubsonicAlbum(
                id = o["id"].string().orEmpty(),
                name = o["name"].string() ?: o["title"].string().orEmpty(),
                artist = o["artist"].string().orEmpty(),
                artistId = o["artistId"].string(),
                coverId = o["coverArt"].string(),
                songCount = o["songCount"].int() ?: 0,
                year = o["year"].int(),
            )
        }

        private fun parseArtist(e: JsonElement): SubsonicArtist {
            val o = e.obj()
            return SubsonicArtist(
                id = o["id"].string().orEmpty(),
                name = o["name"].string().orEmpty(),
                coverId = o["coverArt"].string(),
                albumCount = o["albumCount"].int() ?: 0,
            )
        }

        private fun parsePlaylist(e: JsonElement): SubsonicPlaylist {
            val o = e.obj()
            return SubsonicPlaylist(
                id = o["id"].string().orEmpty(),
                name = o["name"].string().orEmpty(),
                songCount = o["songCount"].int() ?: 0,
                coverId = o["coverArt"].string(),
            )
        }

        private fun JsonElement?.obj(): JsonObject = this as? JsonObject ?: JsonObject(emptyMap())

        private fun JsonElement?.list(): List<JsonElement> =
            when (this) {
                is JsonArray -> this
                is JsonObject -> listOf(this)
                else -> emptyList()
            }

        private fun JsonElement?.string(): String? = (this as? JsonPrimitive)?.contentOrNull

        private fun JsonElement?.int(): Int? = (this as? JsonPrimitive)?.intOrNull

        private fun md5(text: String): String =
            MessageDigest
                .getInstance("MD5")
                .digest(text.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        private fun randomSalt(): String {
            val bytes = ByteArray(12).also { SecureRandom().nextBytes(it) }
            return bytes.joinToString("") { "%02x".format(it) }
        }

        companion object {
            const val PREFIX = "subsonic:"
            private const val PREFS_NAME = "ariya_subsonic"
            private const val API_VERSION = "1.16.1"
            private const val CLIENT_NAME = "Ariya"
            private const val K_URL = "url"
            private const val K_USER = "user"
            private const val K_TOKEN = "token"
            private const val K_SALT = "salt"
            private const val K_TYPE = "type"

            @Volatile
            private var activeRepository: SubsonicRepository? = null

            fun resolveStreamUrl(mediaId: String): String? =
                activeRepository?.streamUrlForSong(mediaId)
        }
    }
