/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | NetEase Cloud Music lyrics provider adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.lyrics.providers

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import moe.rukamori.archivetune.constants.EnableNetEaseKey
import moe.rukamori.archivetune.lyrics.LyricsProvider
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object NetEaseLyricsProvider : LyricsProvider {
    private const val BASE = "https://music.163.com/api"
    private const val TOLERANCE_MS = 5_000L

    override val name = "NetEase"

    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

    private val versionRegex =
        Regex("""\b(remix|live|instrumental|karaoke|acoustic|cover|sped up|slowed|nightcore|8d)\b|伴奏|翻唱|现场""", RegexOption.IGNORE_CASE)

    override fun isEnabled(context: Context): Boolean = context.dataStore[EnableNetEaseKey] ?: true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        album: String?,
        duration: Int,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanTitle = title.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").trim().ifBlank { title }
                val primaryArtist = artist.split(",", "&", "feat.", "ft.").firstOrNull()?.trim().orEmpty()
                val durationMs = if (duration > 0) duration * 1000L else -1L
                val searchJson =
                    getJson(
                        "$BASE/search/get"
                            .toHttpUrl()
                            .newBuilder()
                            .addQueryParameter("s", "$cleanTitle $primaryArtist".trim())
                            .addQueryParameter("type", "1")
                            .addQueryParameter("limit", "10")
                            .build(),
                    )
                val best = bestMatch(searchJson, cleanTitle, durationMs, primaryArtist)
                    ?: throw IllegalStateException("NetEase found no match")
                val songId = (best["id"] as? JsonPrimitive)?.longOrNull
                    ?: throw IllegalStateException("NetEase missing track id")
                val lyricJson =
                    getJson(
                        "$BASE/song/lyric"
                            .toHttpUrl()
                            .newBuilder()
                            .addQueryParameter("id", songId.toString())
                            .addQueryParameter("lv", "1")
                            .build(),
                    )
                extractLrc(lyricJson) ?: throw IllegalStateException("NetEase lyrics unavailable")
            }
        }

    internal fun bestMatch(
        search: JsonElement?,
        title: String,
        durationMs: Long,
        artist: String = "",
    ): JsonObject? {
        val songs =
            (((search as? JsonObject)?.get("result") as? JsonObject)?.get("songs") as? JsonArray)
                .orEmpty()
                .filterIsInstance<JsonObject>()
        val wantedTitle = normalizeKey(title)
        val wantsVersion = versionRegex.containsMatchIn(title)

        fun gap(obj: JsonObject): Long =
            if (durationMs <= 0L) 0L else abs(((obj["duration"] as? JsonPrimitive)?.longOrNull ?: (Long.MAX_VALUE / 2)) - durationMs)

        fun artistsOf(obj: JsonObject): List<String> =
            (obj["artists"] as? JsonArray).orEmpty().mapNotNull { entry ->
                ((entry as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull
            }

        val fitting =
            songs
                .filter { obj ->
                    val name = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    val k = normalizeKey(name)
                    wantedTitle.isNotEmpty() && (k == wantedTitle || k.startsWith(wantedTitle))
                }.filter { obj ->
                    wantsVersion || !versionRegex.containsMatchIn((obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty())
                }.filter { gap(it) <= TOLERANCE_MS }

        val wantedArtistKey = normalizeKey(artist)
        val artistMatches =
            if (wantedArtistKey.isBlank()) {
                emptyList()
            } else {
                fitting.filter { obj ->
                    artistsOf(obj).any { candidate ->
                        val c = normalizeKey(candidate)
                        c.isNotEmpty() && (c in wantedArtistKey || wantedArtistKey in c)
                    }
                }
            }

        return artistMatches.ifEmpty { fitting }.minByOrNull(::gap)
    }

    internal fun extractLrc(answer: JsonElement?): String? =
        (((answer as? JsonObject)?.get("lrc") as? JsonObject)?.get("lyric") as? JsonPrimitive)
            ?.contentOrNull
            ?.takeIf { text ->
                text.contains('[') &&
                    text.lines().count { line -> line.contains(']') && line.substringAfter(']').isNotBlank() } >= 3
            }

    private fun normalizeKey(value: String): String = value.lowercase().filter { it.isLetterOrDigit() }

    private fun getJson(url: HttpUrl): JsonElement? {
        val request =
            Request
                .Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36",
                ).header("Referer", "https://music.163.com/")
                .build()
        return httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("NetEase HTTP ${response.code}")
            response.body.string().takeIf { it.isNotBlank() }?.let(json::parseToJsonElement)
        }
    }
}
