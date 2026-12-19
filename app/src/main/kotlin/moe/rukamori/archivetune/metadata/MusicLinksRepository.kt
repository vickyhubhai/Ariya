/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Universal music links (UniTune / song.link / Deezer) adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.metadata

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

object MusicLinksRepository {
    private const val UNITUNE_URL = "https://api.unitune.art/v1-alpha.1/links"
    private const val DEEZER_TRACK_API = "https://api.deezer.com/track"
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

    private val deezerTrackRegex = Regex("""deezer\.com/(?:[a-z]{2}/)?track/(\d+)""")
    private val urlRegex = Regex("""https?://\S+""")

    private val supportedHosts =
        listOf(
            "music.apple.com",
            "itunes.apple.com",
            "deezer.com",
            "deezer.page.link",
            "link.deezer.com",
            "tidal.com",
            "listen.tidal.com",
            "music.amazon.",
            "soundcloud.com",
            "on.soundcloud.com",
            "song.link",
            "album.link",
            "odesli.co",
            "unitune.art",
            "pandora.com",
            "napster.com",
        )

    data class ResolvedLinkTrack(
        val title: String,
        val artist: String,
    )

    fun extractSupportedUrl(text: String?): String? {
        val raw = text?.let { urlRegex.find(it)?.value } ?: return null
        val host = runCatching { URI(raw).host }.getOrNull()?.lowercase()?.removePrefix("www.") ?: return null
        return raw.takeIf {
            supportedHosts.any { candidate ->
                if (candidate.endsWith(".")) {
                    host.startsWith(candidate)
                } else {
                    host == candidate || host.endsWith(".$candidate")
                }
            }
        }
    }

    suspend fun resolveTrack(url: String): ResolvedLinkTrack? =
        withContext(Dispatchers.IO) {
            deezerTrackRegex.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { trackId ->
                fetchDeezerTrack(trackId)?.let { return@withContext it }
            }
            val endpoint =
                UNITUNE_URL
                    .toHttpUrl()
                    .newBuilder()
                    .addQueryParameter("url", url)
                    .build()
                    .toString()
            val body = executeGet(endpoint) ?: return@withContext null
            parseUniTuneTrack(body)
        }

    suspend fun fetchPlatformLinks(youtubeUrl: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            val endpoint =
                UNITUNE_URL
                    .toHttpUrl()
                    .newBuilder()
                    .addQueryParameter("url", youtubeUrl)
                    .build()
                    .toString()
            val body = executeGet(endpoint) ?: return@withContext emptyMap()
            parseUniTunePlatforms(body)
        }

    private fun fetchDeezerTrack(trackId: Long): ResolvedLinkTrack? {
        val body = executeGet("$DEEZER_TRACK_API/$trackId") ?: return null
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        if (obj["error"] != null) return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val artist = (obj["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
        return ResolvedLinkTrack(title = title, artist = artist)
    }

    internal fun parseUniTuneTrack(body: String): ResolvedLinkTrack? {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val key = root["entityUniqueId"]?.jsonPrimitive?.contentOrNull ?: return null
        val entity = (root["entitiesByUniqueId"] as? JsonObject)?.get(key) as? JsonObject ?: return null
        val title = entity["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val artist = entity["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
        return ResolvedLinkTrack(title = title, artist = artist)
    }

    internal fun parseUniTunePlatforms(body: String): Map<String, String> {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return emptyMap()
        val links = root["linksByPlatform"] as? JsonObject ?: return emptyMap()
        return links
            .mapNotNull { (platform, value) ->
                val link = (value as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val parsed = runCatching { URI(link) }.getOrNull() ?: return@mapNotNull null
                if (parsed.scheme != "https" || parsed.host.isNullOrBlank() || parsed.userInfo != null) {
                    return@mapNotNull null
                }
                platform to link
            }.toMap()
    }

    private fun executeGet(url: String): String? =
        runCatching {
            val request = Request.Builder().url(url).header("User-Agent", "Ariya").build()
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body.string() else null
            }
        }.getOrNull()
}
