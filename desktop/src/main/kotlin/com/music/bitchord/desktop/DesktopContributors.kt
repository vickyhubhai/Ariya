package com.music.bitchord.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Someone who has committed to the repository, as GitHub describes them. */
internal data class DesktopContributor(
    val login: String,
    val avatarUrl: String,
    val profileUrl: String,
    val contributions: Int,
)

/**
 * The repository's contributors, read from GitHub and cached.
 *
 * Android's page fetches the same list; the desktop cannot share that code, so the same rules are
 * followed here: nobody is typed in by hand, bots are dropped, the newest answer is kept so the
 * page still fills in when GitHub is unreachable or rate-limiting, and the list stops at
 * [CONTRIBUTOR_LIMIT] with a link to the full graph.
 */
internal object DesktopContributorsRepository {

    private val client: OkHttpClient = DesktopDownloadHttp.client.newBuilder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    /** The cached answer, or the failure that stopped a fresh one. */
    suspend fun load(): Result<List<DesktopContributor>> = withContext(Dispatchers.IO) {
        val store = DesktopPersistence()
        runCatching { fetch(store) }.recoverCatching { failure ->
            val cached = store.string(KEY_CACHED_CONTRIBUTORS)
            if (cached.isBlank()) throw failure
            parseContributors(cached)
        }
    }

    private fun fetch(store: DesktopPersistence): List<DesktopContributor> {
        val etag = store.string(KEY_ETAG)
        val request = okhttp3.Request.Builder()
            .url(DesktopAbout.CONTRIBUTORS_REQUEST)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AriyaDesktop/${DesktopPlatform.appVersion}")
            .apply { if (etag.isNotBlank()) header("If-None-Match", etag) }
            .build()
        client.newCall(request).execute().use { response ->
            if (response.code == HTTP_NOT_MODIFIED) {
                return parseContributors(store.string(KEY_CACHED_CONTRIBUTORS))
            }
            if (!response.isSuccessful) {
                DesktopTrackLog.log("about: contributors returned HTTP ${response.code}")
                error("GitHub answered HTTP ${response.code}")
            }
            val body = response.body.string()
            val contributors = parseContributors(body)
            store.saveString(KEY_CACHED_CONTRIBUTORS, body)
            response.header("ETag")?.let { store.saveString(KEY_ETAG, it) }
            return contributors
        }
    }

    private const val KEY_CACHED_CONTRIBUTORS = "about_contributors_json"
    private const val KEY_ETAG = "about_contributors_etag"
    private const val HTTP_NOT_MODIFIED = 304
}

/**
 * GitHub's list, with the entries the page will not show taken out: bots, and the odd automation
 * account that flags itself in its login rather than in its type.
 */
internal fun parseContributors(body: String): List<DesktopContributor> {
    val parsed = runCatching {
        Json.parseToJsonElement(body) as? JsonArray
    }.getOrNull() ?: return emptyList()
    return parsed.mapNotNull { element ->
        val entry = element as? JsonObject ?: return@mapNotNull null
        val login = entry["login"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (login.isBlank()) return@mapNotNull null
        if (login.endsWith("[bot]", ignoreCase = true)) return@mapNotNull null
        if (entry["type"]?.jsonPrimitive?.contentOrNull == "Bot") return@mapNotNull null
        DesktopContributor(
            login = login,
            avatarUrl = entry["avatar_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            profileUrl = entry["html_url"]?.jsonPrimitive?.contentOrNull
                ?: "https://github.com/$login",
            contributions = entry["contributions"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }.take(CONTRIBUTOR_LIMIT)
}
