/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Wikipedia, MusicBrainz, iTunes & Cross-Platform metadata enrichment adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.metadata

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class WikipediaSongStory(
    val extract: String,
    val pageUrl: String,
)

data class EnrichedTrackMetadata(
    val wikiStory: WikipediaSongStory? = null,
    val isrc: String? = null,
    val releaseDate: String? = null,
    val platformLinks: Map<String, String> = emptyMap(),
)

object SongExternalMetadataRepository {
    private const val WIKI_SEARCH = "https://en.wikipedia.org/w/rest.php/v1/search/page"
    private const val WIKI_SUMMARY = "https://en.wikipedia.org/api/rest_v1/page/summary/"
    private const val MUSICBRAINZ_RECORDING = "https://musicbrainz.org/ws/2/recording/"
    private const val ITUNES_SEARCH = "https://itunes.apple.com/search"

    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

    private val mbGate = Mutex()
    private var lastMbAtMs = 0L

    private val cacheLock = Any()
    private val cache =
        object : LinkedHashMap<String, EnrichedTrackMetadata>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, EnrichedTrackMetadata>?) = size > 64
        }

    suspend fun lookup(
        videoId: String,
        title: String,
        artist: String,
        albumName: String?,
        durationSec: Int,
    ): EnrichedTrackMetadata =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank() || videoId.startsWith("local:") || videoId.startsWith("radio:")) {
                return@withContext EnrichedTrackMetadata()
            }
            synchronized(cacheLock) { cache[videoId] }?.let { return@withContext it }

            val durationMs = if (durationSec > 0) durationSec * 1000L else -1L
            val enriched =
                coroutineScope {
                    val wikiDeferred = async { runCatching { fetchWikipediaStory(title, artist) }.getOrNull() }
                    val mbDeferred = async { runCatching { fetchMusicBrainz(title, artist, albumName, durationMs) }.getOrNull() }
                    val itunesDeferred = async { runCatching { fetchITunesReleaseDate(title, artist, durationMs) }.getOrNull() }
                    val linksDeferred =
                        async {
                            runCatching {
                                MusicLinksRepository.fetchPlatformLinks("https://music.youtube.com/watch?v=$videoId")
                            }.getOrDefault(emptyMap())
                        }
                    val mb = mbDeferred.await()
                    val itunesDate = itunesDeferred.await()
                    EnrichedTrackMetadata(
                        wikiStory = wikiDeferred.await(),
                        isrc = mb?.first,
                        releaseDate = mb?.second ?: itunesDate,
                        platformLinks = linksDeferred.await(),
                    )
                }

            synchronized(cacheLock) {
                cache[videoId] = enriched
            }
            enriched
        }

    private fun fetchWikipediaStory(
        title: String,
        artist: String,
    ): WikipediaSongStory? {
        val bare = bareTitle(title)
        val firstArtist = artist.split(", ", " & ").firstOrNull()?.trim().orEmpty()
        if (bare.isBlank() || firstArtist.isBlank()) return null

        val searchUrl =
            WIKI_SEARCH
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("q", "$bare $firstArtist song")
                .addQueryParameter("limit", "6")
                .build()
                .toString()
        val searchBody = executeGet(searchUrl) ?: return null
        val pageKey = pickWikiPage(searchBody, title, artist) ?: return null
        val encodedKey = URLEncoder.encode(pageKey, "UTF-8").replace("+", "%20")
        val summaryBody = executeGet("$WIKI_SUMMARY$encodedKey") ?: return null
        return parseWikiSummary(summaryBody)
    }

    internal fun pickWikiPage(
        body: String,
        title: String,
        artist: String,
    ): String? {
        val pages = (runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()?.get("pages") as? JsonArray) ?: return null
        val wantedTitle = normalize(bareTitle(title))
        val artistTokens = splitArtists(artist)
        if (wantedTitle.isEmpty() || artistTokens.isEmpty()) return null

        return pages.firstNotNullOfOrNull { item ->
            val page = item as? JsonObject ?: return@firstNotNullOfOrNull null
            val key = page["key"]?.jsonPrimitive?.contentOrNull ?: return@firstNotNullOfOrNull null
            val pageTitle = page["title"]?.jsonPrimitive?.contentOrNull ?: return@firstNotNullOfOrNull null
            val description = page["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val note = Regex("""\s*\(([^)]*)\)\s*$""").find(pageTitle)?.groupValues?.getOrNull(1).orEmpty()
            val head = pageTitle.replace(Regex("""\s*\([^)]*\)\s*$"""), "")
            if (normalize(head) != wantedTitle) return@firstNotNullOfOrNull null
            val about = "$description $note".lowercase(Locale.ROOT)
            if (!Regex("""\b(song|single)\b""").containsMatchIn(about)) return@firstNotNullOfOrNull null
            if (artistTokens.none { normalize(about).contains(it) }) return@firstNotNullOfOrNull null
            key
        }
    }

    internal fun parseWikiSummary(body: String): WikipediaSongStory? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        if (root["type"]?.jsonPrimitive?.contentOrNull == "disambiguation") return null
        val extract = root["extract"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.length >= 40 } ?: return null
        val urls = root["content_urls"] as? JsonObject
        val url =
            (urls?.get("mobile") as? JsonObject)?.get("page")?.jsonPrimitive?.contentOrNull
                ?: (urls?.get("desktop") as? JsonObject)?.get("page")?.jsonPrimitive?.contentOrNull
                ?: return null
        if (!url.startsWith("https://en.m.wikipedia.org/") && !url.startsWith("https://en.wikipedia.org/")) return null
        return WikipediaSongStory(extract = extract, pageUrl = url)
    }

    private suspend fun fetchMusicBrainz(
        title: String,
        artist: String,
        albumName: String?,
        durationMs: Long,
    ): Pair<String?, String?>? {
        val clean = bareTitle(title)
        val firstArtist = artist.split(",", "&").firstOrNull()?.trim().orEmpty()
        if (clean.isBlank() || firstArtist.isBlank()) return null

        val query = """recording:"${clean.replace("\"", "")}" AND artist:"${firstArtist.replace("\"", "")}""""
        val url =
            MUSICBRAINZ_RECORDING
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("query", query)
                .addQueryParameter("fmt", "json")
                .addQueryParameter("limit", "10")
                .build()
                .toString()

        val body =
            mbGate.withLock {
                val now = System.currentTimeMillis()
                val wait = 1_100L - (now - lastMbAtMs)
                if (wait > 0L) delay(wait)
                try {
                    executeGet(url)
                } finally {
                    lastMbAtMs = System.currentTimeMillis()
                }
            } ?: return null

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val recordings = (root["recordings"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val wantedNorm = normalize(clean)
        val match =
            recordings.firstOrNull { rec ->
                val recTitle = rec["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val recLength = rec["length"]?.jsonPrimitive?.longOrNull
                normalize(recTitle) == wantedNorm &&
                    (durationMs <= 0L || recLength == null || abs(recLength - durationMs) <= 3_500L)
            } ?: return null

        val isrc =
            (match["isrcs"] as? JsonArray)
                .orEmpty()
                .mapNotNull { it.jsonPrimitive.contentOrNull }
                .firstOrNull { it.matches(Regex("[A-Z]{2}[A-Z0-9]{3}[0-9]{7}")) }

        val releases = (match["releases"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val chosenRelease =
            albumName?.takeIf { it.isNotBlank() }?.let { alb ->
                releases.firstOrNull { normalize(it["title"]?.jsonPrimitive?.contentOrNull.orEmpty()) == normalize(alb) }
            } ?: releases.firstOrNull()
        val date = chosenRelease?.get("date")?.jsonPrimitive?.contentOrNull ?: match["first-release-date"]?.jsonPrimitive?.contentOrNull
        return isrc to date
    }

    private fun fetchITunesReleaseDate(
        title: String,
        artist: String,
        durationMs: Long,
    ): String? {
        val clean = bareTitle(title)
        val firstArtist = artist.split(",", "&").firstOrNull()?.trim().orEmpty()
        if (clean.isBlank() || firstArtist.isBlank()) return null

        val url =
            ITUNES_SEARCH
                .toHttpUrl()
                .newBuilder()
                .addQueryParameter("term", "$clean $firstArtist")
                .addQueryParameter("media", "music")
                .addQueryParameter("entity", "song")
                .addQueryParameter("limit", "10")
                .build()
                .toString()
        val body = executeGet(url) ?: return null
        val results =
            (runCatching { json.parseToJsonElement(body).jsonObject["results"] }.getOrNull() as? JsonArray)
                .orEmpty()
                .mapNotNull { it as? JsonObject }
        val wantedTitle = normalize(clean)
        val picked =
            results.firstOrNull { item ->
                val t = item["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val ms = item["trackTimeMillis"]?.jsonPrimitive?.longOrNull
                normalize(t) == wantedTitle && (durationMs <= 0L || ms == null || abs(ms - durationMs) <= 4_000L)
            } ?: return null
        return picked["releaseDate"]?.jsonPrimitive?.contentOrNull?.substringBefore('T')
    }

    private fun bareTitle(title: String): String =
        title
            .replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "")
            .replace(Regex("""\s+-\s+.*$"""), "")
            .trim()

    private fun splitArtists(artist: String): List<String> =
        artist
            .split(Regex("""\s*,\s*|\s+&\s+|\s+x\s+|\s+(?:feat\.?|ft\.?|featuring|with)\s+""", RegexOption.IGNORE_CASE))
            .map(::normalize)
            .filter { it.length >= 2 }

    private fun normalize(value: String): String =
        Normalizer
            .normalize(value, Normalizer.Form.NFKD)
            .lowercase(Locale.ROOT)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^\\p{L}\\p{N}]"), "")

    private fun executeGet(url: String): String? =
        runCatching {
            val request = Request.Builder().url(url).header("User-Agent", "Ariya/1.0 (https://github.com/vickyhubhai/Ariya)").build()
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body.string() else null
            }
        }.getOrNull()
}
