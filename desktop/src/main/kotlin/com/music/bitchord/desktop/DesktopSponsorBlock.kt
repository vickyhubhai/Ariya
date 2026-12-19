/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package com.music.bitchord.desktop

import com.music.bitchord.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

internal enum class DesktopSponsorBlockCategory(
    val apiValue: String,
    val label: String,
) {
    MUSIC_OFF_TOPIC("music_offtopic", "Non-music section"),
    SPONSOR("sponsor", "Sponsor"),
    INTRO("intro", "Intro"),
    OUTRO("outro", "Outro"),
    SELF_PROMOTION("selfpromo", "Self-promotion"),
    PREVIEW("preview", "Preview"),
    FILLER("filler", "Filler"),
    INTERACTION("interaction", "Interaction reminder"),
    HOOK("hook", "Hook / greetings"),
    ;

    companion object {
        val defaultApiValues: Set<String> = setOf("sponsor", "selfpromo", "music_offtopic", "intro", "outro")
    }
}

internal data class DesktopSponsorSegment(
    val startMs: Long,
    val endMs: Long,
)

@Serializable
private data class DesktopSponsorBlockVideoDto(
    @SerialName("videoID") val videoId: String,
    val segments: List<DesktopSponsorBlockSegmentDto> = emptyList(),
)

@Serializable
private data class DesktopSponsorBlockSegmentDto(
    val segment: List<Double> = emptyList(),
    val category: String = "",
    val actionType: String = "",
)

/**
 * Desktop SponsorBlock client using the k-anonymous 4-character SHA-256 video ID prefix endpoint.
 */
internal object DesktopSponsorBlock {
    const val DEFAULT_API_URL = "https://sponsor.ajay.app"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private data class CacheKey(
        val videoId: String,
        val apiUrl: String,
        val categories: Set<String>,
    )

    private val cache = ConcurrentHashMap<CacheKey, List<DesktopSponsorSegment>>()

    fun normalizeApiUrl(raw: String): String? {
        val candidate = raw.trim().ifEmpty { DEFAULT_API_URL }
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.host.isNullOrBlank() || uri.userInfo != null || uri.query != null || uri.fragment != null) return null
        return candidate.trimEnd('/')
    }

    fun videoIdHashPrefix(videoId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(4)
    }

    internal fun parseAndFilterSegments(
        body: String,
        videoId: String,
        allowedCategories: Set<String>,
    ): List<DesktopSponsorSegment> {
        val videos = runCatching {
            json.decodeFromString<List<DesktopSponsorBlockVideoDto>>(body)
        }.getOrNull().orEmpty()
        val rawSegments = videos
            .firstOrNull { it.videoId == videoId }
            ?.segments
            .orEmpty()
            .filter { dto ->
                dto.actionType == "skip" &&
                    dto.category in allowedCategories &&
                    dto.segment.size >= 2
            }
            .mapNotNull { dto ->
                val startMs = (dto.segment[0] * 1000.0).toLong().coerceAtLeast(0L)
                val endMs = (dto.segment[1] * 1000.0).toLong()
                if (endMs > startMs + 250L) DesktopSponsorSegment(startMs, endMs) else null
            }
            .sortedBy { it.startMs }

        if (rawSegments.isEmpty()) return emptyList()
        val merged = mutableListOf<DesktopSponsorSegment>()
        for (segment in rawSegments) {
            val prev = merged.lastOrNull()
            if (prev != null && segment.startMs <= prev.endMs + 200L) {
                merged[merged.lastIndex] = prev.copy(endMs = maxOf(prev.endMs, segment.endMs))
            } else {
                merged += segment
            }
        }
        return merged
    }

    internal fun nextSkipTargetMs(
        segments: List<DesktopSponsorSegment>,
        positionMs: Long,
        alreadySkipped: Set<DesktopSponsorSegment>,
    ): Pair<DesktopSponsorSegment, Long>? {
        val hit = segments.firstOrNull { seg ->
            seg !in alreadySkipped &&
                positionMs >= seg.startMs &&
                positionMs < seg.endMs - 200L
        } ?: return null
        return hit to hit.endMs
    }

    suspend fun fetchSegments(
        videoId: String,
        apiUrl: String,
        categories: Set<String>,
    ): List<DesktopSponsorSegment> {
        val cleanId = videoId.trim()
        if (cleanId.isBlank() || categories.isEmpty()) return emptyList()
        val normalizedUrl = normalizeApiUrl(apiUrl) ?: return emptyList()
        val key = CacheKey(cleanId, normalizedUrl, categories.toSet())
        cache[key]?.let { return it }

        val prefix = videoIdHashPrefix(cleanId)
        val urlBuilder = "$normalizedUrl/api/skipSegments/$prefix".toHttpUrlOrNull()?.newBuilder()
            ?: return emptyList()
        categories.sorted().forEach { cat ->
            urlBuilder.addQueryParameter("category", cat)
        }
        val request = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .build()

        val result = withContext(Dispatchers.IO) {
            runCatching {
                Http.client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        emptyList()
                    } else {
                        val body = response.body?.string().orEmpty()
                        parseAndFilterSegments(body, cleanId, categories)
                    }
                }
            }.getOrElse { emptyList() }
        }
        if (cache.size >= 128) cache.clear()
        cache[key] = result
        return result
    }
}
