/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Podcast Directory & RSS XML Feeds client adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.podcasts

import android.content.Context
import android.os.Bundle
import android.util.Base64
import android.util.Xml
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE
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
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.resolvers.ExternalStreamBypassRegistry
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class PodcastShow(
    val id: String,
    val title: String,
    val author: String = "",
    val thumbnailUrl: String? = null,
    val description: String? = null,
    val feedUrl: String,
)

@Serializable
data class PodcastEpisode(
    val id: String,
    val title: String,
    val audioUrl: String,
    val published: String? = null,
    val durationText: String? = null,
    val durationSec: Int = -1,
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val showTitle: String = "",
    val showAuthor: String = "",
)

data class PodcastShowPage(
    val show: PodcastShow,
    val episodes: List<PodcastEpisode>,
)

@Serializable
private data class SavedPodcastsState(
    val subscriptions: List<PodcastShow> = emptyList(),
)

@Singleton
class PodcastsRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        private val httpClient =
            OkHttpClient
                .Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
        private val storageFile: File by lazy { File(context.filesDir, "ariya_podcasts.json") }
        private val cachedFeeds = ConcurrentHashMap<String, Pair<Long, PodcastShowPage>>()

        private val _subscriptions = MutableStateFlow<List<PodcastShow>>(emptyList())
        val subscriptions: StateFlow<List<PodcastShow>> = _subscriptions.asStateFlow()

        init {
            ioScope.launch {
                val file = storageFile
                if (file.exists()) {
                    runCatching {
                        json.decodeFromString(SavedPodcastsState.serializer(), file.readText())
                    }.getOrNull()?.let { saved ->
                        _subscriptions.value = saved.subscriptions.distinctBy { it.id }
                    }
                }
            }
        }

        fun toggleSubscription(show: PodcastShow): Boolean {
            val active = _subscriptions.value.any { it.id == show.id }
            _subscriptions.value =
                if (active) {
                    _subscriptions.value.filterNot { it.id == show.id }
                } else {
                    listOf(show) + _subscriptions.value.filterNot { it.id == show.id }
                }
            val snapshot = SavedPodcastsState(_subscriptions.value)
            ioScope.launch {
                runCatching {
                    storageFile.parentFile?.mkdirs()
                    val tmp = File(storageFile.parentFile, "${storageFile.name}.tmp")
                    tmp.writeText(json.encodeToString(SavedPodcastsState.serializer(), snapshot))
                    tmp.renameTo(storageFile)
                }
            }
            return !active
        }

        suspend fun searchShows(query: String): List<PodcastShow> =
            withContext(Dispatchers.IO) {
                val trimmed = query.trim()
                if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                    val page = loadFeed(showIdFromUrl(trimmed), fresh = true)
                    return@withContext listOf(page.show)
                }
                val region = YouTube.locale.gl.takeIf { it.length == 2 } ?: Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
                val searchTerm = trimmed.ifBlank { "music podcast" }
                val url =
                    DIRECTORY_URL
                        .toHttpUrl()
                        .newBuilder()
                        .addQueryParameter("media", "podcast")
                        .addQueryParameter("entity", "podcast")
                        .addQueryParameter("limit", "30")
                        .addQueryParameter("country", region.lowercase(Locale.ROOT))
                        .addQueryParameter("term", searchTerm)
                        .build()
                parseDirectory(executeGet(url.toString()))
            }

        suspend fun loadFeed(
            showId: String,
            fresh: Boolean = false,
        ): PodcastShowPage =
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                cachedFeeds[showId]?.takeIf { !fresh && now - it.first < CACHE_TTL_MS }?.let { return@withContext it.second }
                val feedUrl = feedUrlFromId(showId)
                val xml = executeGet(feedUrl)
                val page = parseRssFeed(xml, feedUrl) ?: throw IOException("Unsupported podcast RSS feed")
                cachedFeeds[showId] = now to page
                page
            }

        fun toMediaItem(episode: PodcastEpisode): MediaItem {
            ExternalStreamBypassRegistry.register(episode.audioUrl)
            val meta =
                MediaMetadata(
                    id = episode.id,
                    title = episode.title,
                    artists = listOf(MediaMetadata.Artist(id = null, name = episode.showAuthor.ifBlank { episode.showTitle })),
                    duration = episode.durationSec,
                    thumbnailUrl = episode.thumbnailUrl,
                    album = episode.showTitle.takeIf { it.isNotBlank() }?.let { MediaMetadata.Album(id = "", title = it) },
                )
            return MediaItem
                .Builder()
                .setMediaId(episode.id)
                .setUri(episode.audioUrl)
                .setCustomCacheKey(episode.id)
                .setTag(meta)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata
                        .Builder()
                        .setTitle(episode.title)
                        .setSubtitle(episode.showTitle)
                        .setArtist(episode.showAuthor.ifBlank { episode.showTitle })
                        .setArtworkUri(episode.thumbnailUrl?.toUri())
                        .setIsPlayable(true)
                        .setMediaType(MEDIA_TYPE_PODCAST_EPISODE)
                        .setExtras(Bundle())
                        .build(),
                ).build()
        }

        internal fun parseDirectory(body: String): List<PodcastShow> {
            val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull() ?: return emptyList()
            return (0 until results.length())
                .mapNotNull { i ->
                    val r = results.optJSONObject(i) ?: return@mapNotNull null
                    val feed = r.optString("feedUrl").takeIf { it.startsWith("http") } ?: return@mapNotNull null
                    val title = r.optString("collectionName").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    PodcastShow(
                        id = showIdFromUrl(feed),
                        title = title,
                        author = r.optString("artistName"),
                        thumbnailUrl = r.optString("artworkUrl600").ifBlank { r.optString("artworkUrl100") }.ifBlank { null },
                        feedUrl = feed,
                    )
                }.distinctBy { it.id }
        }

        internal fun parseRssFeed(
            xml: String,
            feedUrl: String,
        ): PodcastShowPage? {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))

            var inChannel = false
            var inItem = false
            var showTitle = ""
            var showAuthor = ""
            var showDesc = ""
            var showArt: String? = null

            var epTitle = ""
            var epAudio: String? = null
            var epDate: String? = null
            var epDuration: String? = null
            var epDesc: String? = null
            var epArt: String? = null
            val episodes = mutableListOf<PodcastEpisode>()

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.lowercase(Locale.ROOT)
                        when {
                            tag == "channel" -> inChannel = true
                            tag == "item" -> {
                                inItem = true
                                epTitle = ""
                                epAudio = null
                                epDate = null
                                epDuration = null
                                epDesc = null
                                epArt = null
                            }
                            tag == "enclosure" && inItem -> {
                                val type = parser.getAttributeValue(null, "type").orEmpty().lowercase(Locale.ROOT)
                                val url = parser.getAttributeValue(null, "url")?.trim()
                                if (!url.isNullOrBlank() && (type.isEmpty() || type.startsWith("audio/") || url.contains(".mp3") || url.contains(".m4a"))) {
                                    epAudio = url
                                }
                            }
                            tag == "itunes:image" -> {
                                val href = parser.getAttributeValue(null, "href")?.trim()?.takeIf { it.startsWith("http") }
                                if (inItem) epArt = epArt ?: href else if (inChannel) showArt = showArt ?: href
                            }
                            inItem && tag == "title" -> epTitle = safeNextText(parser)
                            inItem && tag == "pubdate" -> epDate = safeNextText(parser)
                            inItem && tag == "itunes:duration" -> epDuration = safeNextText(parser)
                            inItem && (tag == "description" || tag == "itunes:summary") -> if (epDesc.isNullOrBlank()) epDesc = safeNextText(parser)
                            inChannel && !inItem && tag == "title" -> if (showTitle.isBlank()) showTitle = safeNextText(parser)
                            inChannel && !inItem && (tag == "itunes:author" || tag == "author") -> if (showAuthor.isBlank()) showAuthor = safeNextText(parser)
                            inChannel && !inItem && (tag == "description" || tag == "itunes:summary") -> if (showDesc.isBlank()) showDesc = safeNextText(parser)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name.equals("item", ignoreCase = true) && inItem) {
                            val audio = epAudio
                            if (!audio.isNullOrBlank() && epTitle.isNotBlank()) {
                                val cleanArt = epArt ?: showArt
                                val sec = parseDurationSeconds(epDuration)
                                episodes +=
                                    PodcastEpisode(
                                        id = episodeIdFromUrl(audio),
                                        title = epTitle.trim(),
                                        audioUrl = audio,
                                        published = epDate?.substringBeforeLast(" +")?.substringBeforeLast(" GMT")?.trim(),
                                        durationText = epDuration?.takeIf { it.isNotBlank() },
                                        durationSec = sec,
                                        description = epDesc?.replace(Regex("<[^>]+>"), "")?.trim(),
                                        thumbnailUrl = cleanArt,
                                        showTitle = showTitle,
                                        showAuthor = showAuthor,
                                    )
                            }
                            inItem = false
                        }
                    }
                }
                event = parser.next()
            }

            if (showTitle.isBlank() && episodes.isEmpty()) return null
            val show =
                PodcastShow(
                    id = showIdFromUrl(feedUrl),
                    title = showTitle.ifBlank { "Podcast" },
                    author = showAuthor,
                    thumbnailUrl = showArt,
                    description = showDesc.replace(Regex("<[^>]+>"), "").trim().ifBlank { null },
                    feedUrl = feedUrl,
                )
            return PodcastShowPage(
                show = show,
                episodes = episodes.take(MAX_EPISODES),
            )
        }

        private fun safeNextText(parser: XmlPullParser): String =
            runCatching { parser.nextText().orEmpty() }.getOrDefault("")

        private fun parseDurationSeconds(raw: String?): Int {
            val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return -1
            text.toIntOrNull()?.let { return it }
            val parts = text.split(':').mapNotNull { it.toIntOrNull() }
            return when (parts.size) {
                3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
                2 -> parts[0] * 60 + parts[1]
                else -> -1
            }
        }

        private fun executeGet(url: String): String =
            httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Podcast HTTP ${response.code}")
                response.body.string()
            }

        companion object {
            const val SHOW_PREFIX = "rss:"
            const val EPISODE_PREFIX = "pod:"
            private const val DIRECTORY_URL = "https://itunes.apple.com/search"
            private const val CACHE_TTL_MS = 15 * 60_000L
            private const val MAX_EPISODES = 250

            val TOPICS =
                listOf(
                    "Music history",
                    "Technology",
                    "Comedy",
                    "True crime",
                    "Science",
                    "News",
                    "Business",
                    "Gaming",
                )

            fun showIdFromUrl(feedUrl: String): String =
                SHOW_PREFIX + Base64.encodeToString(feedUrl.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

            fun feedUrlFromId(showId: String): String =
                String(Base64.decode(showId.removePrefix(SHOW_PREFIX), Base64.URL_SAFE), Charsets.UTF_8)

            fun episodeIdFromUrl(audioUrl: String): String =
                EPISODE_PREFIX + Base64.encodeToString(audioUrl.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

            fun looksLikeFeedUrl(value: String): Boolean {
                val u = value.trim().toHttpUrlOrNull() ?: return false
                val path = u.encodedPath.lowercase(Locale.ROOT).trimEnd('/')
                return path.endsWith(".rss") || path.endsWith(".xml") || path.endsWith("/rss") || path.endsWith("/feed")
            }
        }
    }
