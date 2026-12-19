/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Radio Browser directory client adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.radio

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata.MEDIA_TYPE_MUSIC
import androidx.media3.common.MimeTypes
import com.ariya.music.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import moe.rukamori.archivetune.models.MediaMetadata
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class RadioStation(
    val uuid: String,
    val name: String,
    val streamUrl: String,
    val favicon: String? = null,
    val homepage: String? = null,
    val tags: List<String> = emptyList(),
    val country: String? = null,
    val countryCode: String? = null,
    val codec: String? = null,
    val bitrate: Int = 0,
    val hls: Boolean = false,
) {
    val mediaId: String
        get() = "$RADIO_MEDIA_ID_PREFIX$uuid"

    val isCustom: Boolean
        get() = uuid.startsWith(CUSTOM_PREFIX)

    val frequency: String?
        get() = extractFrequency(name)

    val details: String
        get() =
            listOfNotNull(
                frequency,
                "Custom stream".takeIf { isCustom },
                codec?.takeIf { it.isNotBlank() && !it.equals("UNKNOWN", ignoreCase = true) },
                bitrate.takeIf { it > 0 }?.let { "$it kbps" },
                country?.takeIf { it.isNotBlank() },
                tags.take(3).joinToString(", ").takeIf { it.isNotBlank() },
            ).joinToString(" · ")

    fun toMediaMetadata(): MediaMetadata {
        val subtitle = frequency ?: details.ifBlank { "Live Radio" }
        return MediaMetadata(
            id = mediaId,
            title = name,
            artists = listOf(MediaMetadata.Artist(id = null, name = subtitle)),
            duration = -1,
            thumbnailUrl = favicon?.takeIf { it.isNotBlank() },
        )
    }

    fun toMediaItem(): MediaItem {
        LiveRadioRepository.registerPlayableStreamUrl(streamUrl)
        val meta = toMediaMetadata()
        val builder =
            MediaItem
                .Builder()
                .setMediaId(mediaId)
                .setUri(streamUrl)
                .setCustomCacheKey(mediaId)
                .setTag(meta)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata
                        .Builder()
                        .setTitle(name)
                        .setSubtitle(meta.artists.firstOrNull()?.name)
                        .setArtist(meta.artists.firstOrNull()?.name)
                        .setArtworkUri(favicon?.takeIf { it.isNotBlank() }?.toUri())
                        .setIsPlayable(true)
                        .setMediaType(MEDIA_TYPE_MUSIC)
                        .setExtras(Bundle())
                        .build(),
                )
        if (hls) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return builder.build()
    }

    companion object {
        const val RADIO_MEDIA_ID_PREFIX = "radio:"
        private const val CUSTOM_PREFIX = "custom-"
        private val DECIMAL_FM = Regex("""(?<![\d.])(8[7-9]|9\d|10[0-8])[.,](\d)(?![\d.])""")
        private val WHOLE_FM = Regex("""(?<![\d.])(8[7-9]|9\d|10[0-8])\s?(?:FM|MHz)\b""", RegexOption.IGNORE_CASE)

        internal fun extractFrequency(name: String): String? =
            DECIMAL_FM.find(name)?.let { "${it.groupValues[1]}.${it.groupValues[2]} FM" }
                ?: WHOLE_FM.find(name)?.let { "${it.groupValues[1]} FM" }
    }
}

@Serializable
private data class SavedRadioState(
    val favorites: List<RadioStation> = emptyList(),
    val recent: List<RadioStation> = emptyList(),
)

@Singleton
class LiveRadioRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = true
            }
        private val httpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build()

        private val storageFile: File by lazy { File(context.filesDir, "ariya_live_radio.json") }

        @Volatile
        private var currentServer: String? = null

        private val _favorites = MutableStateFlow<List<RadioStation>>(emptyList())
        val favorites: StateFlow<List<RadioStation>> = _favorites.asStateFlow()

        private val _recent = MutableStateFlow<List<RadioStation>>(emptyList())
        val recent: StateFlow<List<RadioStation>> = _recent.asStateFlow()

        init {
            ioScope.launch { loadPersisted() }
        }

        private fun loadPersisted() {
            val file = storageFile
            if (!file.exists()) return
            runCatching {
                val parsed = json.decodeFromString(SavedRadioState.serializer(), file.readText())
                _favorites.value = parsed.favorites.distinctBy { it.uuid }
                _recent.value = parsed.recent.distinctBy { it.uuid }.take(MAX_RECENT)
            }.onFailure { error ->
                Timber.tag(TAG).w(error, "Failed reading persisted radio stations")
            }
        }

        fun toggleFavorite(station: RadioStation): Boolean {
            val isCurrentlyFavorite = _favorites.value.any { it.uuid == station.uuid }
            _favorites.value =
                if (isCurrentlyFavorite) {
                    _favorites.value.filterNot { it.uuid == station.uuid }
                } else {
                    listOf(station) + _favorites.value.filterNot { it.uuid == station.uuid }
                }
            persistAsync()
            return !isCurrentlyFavorite
        }

        fun addCustomStation(
            name: String,
            streamUrl: String,
        ): RadioStation {
            val trimmedUrl = streamUrl.trim()
            val station =
                RadioStation(
                    uuid = "custom-${UUID.randomUUID()}",
                    name = name.trim().ifBlank { "Custom Radio" },
                    streamUrl = trimmedUrl,
                    hls = trimmedUrl.contains(".m3u8", ignoreCase = true),
                )
            _favorites.value = listOf(station) + _favorites.value.filterNot { it.uuid == station.uuid }
            persistAsync()
            return station
        }

        fun recordPlayed(station: RadioStation) {
            registerPlayableStreamUrl(station.streamUrl)
            _recent.value = (listOf(station) + _recent.value.filterNot { it.uuid == station.uuid }).take(MAX_RECENT)
            persistAsync()
            if (station.isCustom) return
            ioScope.launch {
                runCatching {
                    val clickUrl = buildUrl("json/url/${station.uuid}")
                    executeGet(clickUrl)
                }
            }
        }

        suspend fun fetchPopular(limit: Int = DEFAULT_LIMIT): List<RadioStation> =
            fetchStations(
                buildUrl("json/stations/topclick/$limit") {
                    addQueryParameter("hidebroken", "true")
                },
            )

        suspend fun fetchInCountry(
            countryCode: String,
            limit: Int = DEFAULT_LIMIT,
        ): List<RadioStation> =
            fetchStations(
                buildUrl("json/stations/bycountrycodeexact/${countryCode.uppercase()}") {
                    addQueryParameter("limit", limit.toString())
                    addQueryParameter("hidebroken", "true")
                    addQueryParameter("order", "clickcount")
                    addQueryParameter("reverse", "true")
                },
            )

        suspend fun fetchByTag(
            tag: String,
            limit: Int = DEFAULT_LIMIT,
        ): List<RadioStation> =
            fetchStations(
                buildUrl("json/stations/bytagexact/$tag") {
                    addQueryParameter("limit", limit.toString())
                    addQueryParameter("hidebroken", "true")
                    addQueryParameter("order", "clickcount")
                    addQueryParameter("reverse", "true")
                },
            )

        suspend fun search(
            query: String,
            limit: Int = DEFAULT_LIMIT,
        ): List<RadioStation> =
            fetchStations(
                buildUrl("json/stations/search") {
                    addQueryParameter("name", query.trim())
                    addQueryParameter("limit", limit.toString())
                    addQueryParameter("hidebroken", "true")
                    addQueryParameter("order", "clickcount")
                    addQueryParameter("reverse", "true")
                },
            )

        private suspend fun fetchStations(url: HttpUrl): List<RadioStation> =
            withContext(Dispatchers.IO) {
                parseStations(executeGet(url))
            }

        private suspend fun buildUrl(
            path: String,
            query: HttpUrl.Builder.() -> Unit = {},
        ): HttpUrl {
            val host = currentServer ?: pickHealthyMirror()
            return HttpUrl
                .Builder()
                .scheme("https")
                .host(host)
                .apply {
                    path.split('/').forEach { segment ->
                        if (segment.isNotEmpty()) addPathSegment(segment)
                    }
                }.apply(query)
                .build()
        }

        private suspend fun pickHealthyMirror(): String =
            withContext(Dispatchers.IO) {
                for (host in SERVERS.shuffled()) {
                    val reachable =
                        runCatching {
                            httpClient.newCall(buildRequest("https://$host/json/stats".toHttpUrl())).execute().use { it.isSuccessful }
                        }.getOrDefault(false)
                    if (reachable) {
                        currentServer = host
                        return@withContext host
                    }
                }
                throw IOException("Radio Browser directory unreachable")
            }

        private fun executeGet(url: HttpUrl): String =
            httpClient.newCall(buildRequest(url)).execute().use { response ->
                if (!response.isSuccessful) {
                    currentServer = null
                    throw IOException("Radio Browser HTTP ${response.code}")
                }
                response.body.string()
            }

        private fun buildRequest(url: HttpUrl): Request =
            Request
                .Builder()
                .url(url)
                .header("User-Agent", "Ariya/${BuildConfig.VERSION_NAME}")
                .build()

        internal fun parseStations(body: String): List<RadioStation> {
            val array = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return emptyList()
            return array
                .mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    val uuid = (obj["stationuuid"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                    val stream =
                        ((obj["url_resolved"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                            ?: (obj["url"] as? JsonPrimitive)?.contentOrNull)
                            ?.takeIf { isValidStreamUrl(it) } ?: return@mapNotNull null
                    val name =
                        (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                            ?: return@mapNotNull null
                    RadioStation(
                        uuid = uuid,
                        name = name,
                        streamUrl = stream,
                        favicon = (obj["favicon"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("http") },
                        homepage = (obj["homepage"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("http") },
                        tags =
                            (obj["tags"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                                .split(',')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() },
                        country = (obj["country"] as? JsonPrimitive)?.contentOrNull,
                        countryCode = (obj["countrycode"] as? JsonPrimitive)?.contentOrNull,
                        codec = (obj["codec"] as? JsonPrimitive)?.contentOrNull,
                        bitrate = (obj["bitrate"] as? JsonPrimitive)?.intOrNull ?: 0,
                        hls = (obj["hls"] as? JsonPrimitive)?.intOrNull == 1,
                    )
                }.distinctBy { it.uuid }
        }

        private fun persistAsync() {
            val snapshot = SavedRadioState(favorites = _favorites.value, recent = _recent.value)
            ioScope.launch {
                runCatching {
                    val file = storageFile
                    file.parentFile?.mkdirs()
                    val tmp = File(file.parentFile, "${file.name}.tmp")
                    tmp.writeText(json.encodeToString(SavedRadioState.serializer(), snapshot))
                    tmp.renameTo(file)
                }
            }
        }

        companion object {
            private const val TAG = "LiveRadio"
            private const val DEFAULT_LIMIT = 60
            private const val MAX_RECENT = 40
            private val SERVERS =
                listOf(
                    "de1.api.radio-browser.info",
                    "de2.api.radio-browser.info",
                    "fi1.api.radio-browser.info",
                    "nl1.api.radio-browser.info",
                )

            val GENRE_TAGS =
                listOf(
                    "lofi",
                    "pop",
                    "jazz",
                    "electronic",
                    "bollywood",
                    "chillout",
                    "classical",
                    "rock",
                    "ambient",
                    "hiphop",
                    "synthwave",
                    "news",
                )

            private val registeredStreamUrls = ConcurrentHashMap.newKeySet<String>()

            fun registerPlayableStreamUrl(url: String) {
                if (url.isNotBlank()) registeredStreamUrls.add(url)
            }

            fun isRegisteredRadioUri(uri: Uri): Boolean = registeredStreamUrls.contains(uri.toString())

            fun isValidStreamUrl(url: String): Boolean {
                val trimmed = url.trim()
                return (trimmed.startsWith("http://") || trimmed.startsWith("https://")) &&
                    trimmed.length > 10 &&
                    ' ' !in trimmed
            }
        }
    }
