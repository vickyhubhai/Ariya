package moe.rukamori.archivetune.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class ApiEndpointCategory {
    STREAMING,
    LYRICS,
    INTEGRATION,
    METADATA,
    UPDATES,
}

enum class ApiHealthState {
    REACHABLE,
    DEGRADED,
    UNREACHABLE,
}

data class ApiServiceEndpoint(
    val id: String,
    val name: String,
    val category: ApiEndpointCategory,
    val url: String,
    val method: String = "GET",
    val acceptedStatuses: Set<Int> = setOf(200, 204, 301, 302, 404),
)

data class ApiServiceHealthResult(
    val endpoint: ApiServiceEndpoint,
    val state: ApiHealthState,
    val httpCode: Int? = null,
    val latencyMs: Long = 0L,
    val detail: String? = null,
)

data class ApiHealthSnapshot(
    val checkedAtMs: Long,
    val results: List<ApiServiceHealthResult>,
) {
    val reachableCount: Int get() = results.count { it.state == ApiHealthState.REACHABLE }
    val totalCount: Int get() = results.size
}

object ApiHealthDiagnostics {
    private const val PROBE_TIMEOUT_SECONDS = 8L
    private const val USER_AGENT = "Ariya/2.0.0 (Android)"

    val defaultEndpoints: List<ApiServiceEndpoint> =
        listOf(
            ApiServiceEndpoint(
                id = "youtube_music",
                name = "YouTube Music",
                category = ApiEndpointCategory.STREAMING,
                url = "https://music.youtube.com/generate_204",
                method = "GET",
                acceptedStatuses = setOf(200, 204),
            ),
            ApiServiceEndpoint(
                id = "innertube",
                name = "YouTube InnerTube",
                category = ApiEndpointCategory.STREAMING,
                url = "https://music.youtube.com/youtubei/v1/browse",
                method = "HEAD",
                acceptedStatuses = setOf(200, 400, 403, 404, 405),
            ),
            ApiServiceEndpoint(
                id = "lrclib",
                name = "LrcLib Lyrics",
                category = ApiEndpointCategory.LYRICS,
                url = "https://lrclib.net/api/get?artist_name=test&track_name=test",
                method = "GET",
                acceptedStatuses = setOf(200, 404),
            ),
            ApiServiceEndpoint(
                id = "betterlyrics",
                name = "BetterLyrics (TTML)",
                category = ApiEndpointCategory.LYRICS,
                url = "https://lyrics-api.boidu.dev/",
                method = "HEAD",
                acceptedStatuses = setOf(200, 204, 301, 302, 400, 404, 405),
            ),
            ApiServiceEndpoint(
                id = "simpmusic",
                name = "SimpMusic Lyrics",
                category = ApiEndpointCategory.LYRICS,
                url = "https://api-lyrics.simpmusic.org/v1/",
                method = "HEAD",
                acceptedStatuses = setOf(200, 204, 301, 302, 400, 404, 405),
            ),
            ApiServiceEndpoint(
                id = "kugou",
                name = "KuGou Lyrics",
                category = ApiEndpointCategory.LYRICS,
                url = "https://lyrics.kugou.com/",
                method = "HEAD",
                acceptedStatuses = setOf(200, 204, 301, 302, 400, 403, 404, 405),
            ),
            ApiServiceEndpoint(
                id = "unison",
                name = "Unison Lyrics",
                category = ApiEndpointCategory.LYRICS,
                url = "https://unison.boidu.dev/",
                method = "HEAD",
                acceptedStatuses = setOf(200, 204, 301, 302, 400, 404, 405),
            ),
            ApiServiceEndpoint(
                id = "youlyplus",
                name = "YouLyPlus Lyrics",
                category = ApiEndpointCategory.LYRICS,
                url = "https://lyricsplus.binimum.org/",
                method = "HEAD",
                acceptedStatuses = setOf(200, 204, 301, 302, 400, 404, 405),
            ),
            ApiServiceEndpoint(
                id = "lrcred",
                name = "LrcRed (ISRC TTML)",
                category = ApiEndpointCategory.LYRICS,
                url = "https://lrc.red/",
                method = "HEAD",
                acceptedStatuses = setOf(200, 204, 301, 302, 400, 404, 405),
            ),
            ApiServiceEndpoint(
                id = "jiosaavn",
                name = "JioSaavn Audio",
                category = ApiEndpointCategory.STREAMING,
                url = "https://www.jiosaavn.com/api.php?__call=webapi.get&token=test&type=song&_format=json",
                method = "GET",
                acceptedStatuses = setOf(200, 400, 404),
            ),
            ApiServiceEndpoint(
                id = "discord",
                name = "Discord API v10",
                category = ApiEndpointCategory.INTEGRATION,
                url = "https://discord.com/api/v10/gateway",
                method = "GET",
                acceptedStatuses = setOf(200),
            ),
            ApiServiceEndpoint(
                id = "lastfm",
                name = "Last.fm API",
                category = ApiEndpointCategory.INTEGRATION,
                url = "https://ws.audioscrobbler.com/2.0/?method=chart.gettopartists&format=json",
                method = "GET",
                acceptedStatuses = setOf(200, 400, 403),
            ),
            ApiServiceEndpoint(
                id = "listenbrainz",
                name = "ListenBrainz API",
                category = ApiEndpointCategory.INTEGRATION,
                url = "https://api.listenbrainz.org/1/stats/sitewide/artists",
                method = "GET",
                acceptedStatuses = setOf(200, 204),
            ),
            ApiServiceEndpoint(
                id = "canvas",
                name = "Apple / Canvas Artwork",
                category = ApiEndpointCategory.METADATA,
                url = "https://artwork.boidu.dev/health",
                method = "GET",
                acceptedStatuses = setOf(200, 204, 301, 302, 400, 403, 404, 405),
            ),
            ApiServiceEndpoint(
                id = "deezer",
                name = "Deezer Track Metadata",
                category = ApiEndpointCategory.METADATA,
                url = "https://api.deezer.com/track/3135556",
                method = "GET",
                acceptedStatuses = setOf(200),
            ),
            ApiServiceEndpoint(
                id = "github_updates",
                name = "GitHub Updates",
                category = ApiEndpointCategory.UPDATES,
                url = "https://api.github.com/repos/vickyhubhai/Ariya",
                method = "HEAD",
                acceptedStatuses = setOf(200, 304, 403),
            ),
        )

    private val defaultHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(PROBE_TIMEOUT_SECONDS + 2L, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    internal suspend fun runDiagnostics(
        endpoints: List<ApiServiceEndpoint> = defaultEndpoints,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        probeFn: suspend (ApiServiceEndpoint) -> ApiServiceHealthResult = { endpoint ->
            probeEndpoint(defaultHttpClient, endpoint)
        },
    ): ApiHealthSnapshot =
        withContext(dispatcher) {
            val results =
                coroutineScope {
                    endpoints.map { endpoint ->
                        async {
                            try {
                                probeFn(endpoint)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Throwable) {
                                ApiServiceHealthResult(
                                    endpoint = endpoint,
                                    state = ApiHealthState.UNREACHABLE,
                                    detail = sanitizeFailureDetail(e),
                                )
                            }
                        }
                    }.awaitAll()
                }
            ApiHealthSnapshot(
                checkedAtMs = System.currentTimeMillis(),
                results = results,
            )
        }

    internal fun probeEndpoint(
        client: OkHttpClient,
        endpoint: ApiServiceEndpoint,
    ): ApiServiceHealthResult {
        val startNs = System.nanoTime()
        return try {
            val requestBuilder = Request.Builder()
                .url(endpoint.url)
                .header("User-Agent", USER_AGENT)
            if (endpoint.method.equals("HEAD", ignoreCase = true)) {
                requestBuilder.head()
            } else {
                requestBuilder.get()
            }
            client.newCall(requestBuilder.build()).execute().use { response ->
                val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
                val code = response.code
                val state =
                    if (code in endpoint.acceptedStatuses || response.isSuccessful) {
                        ApiHealthState.REACHABLE
                    } else {
                        ApiHealthState.DEGRADED
                    }
                ApiServiceHealthResult(
                    endpoint = endpoint,
                    state = state,
                    httpCode = code,
                    latencyMs = latencyMs,
                )
            }
        } catch (e: IOException) {
            val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
            ApiServiceHealthResult(
                endpoint = endpoint,
                state = ApiHealthState.UNREACHABLE,
                latencyMs = latencyMs,
                detail = sanitizeFailureDetail(e),
            )
        }
    }

    internal fun sanitizeFailureDetail(error: Throwable): String {
        val msg = error.message?.trim().orEmpty()
        if (msg.isEmpty()) return error.javaClass.simpleName
        return msg
            .replace(Regex("https?://\\S+"), "<url>")
            .take(100)
    }
}
