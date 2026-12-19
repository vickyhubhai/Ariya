package com.music.bitchord.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Reads the repository's latest published release and says whether it carries a desktop build
 * newer than this one.
 *
 * GitHub's "latest" endpoint already skips drafts and pre-releases. The fields are checked again
 * here because the updater must also ignore a release that only carries Android files or that a
 * maintainer accidentally marked as stable while its tag still says otherwise.
 */
internal object DesktopUpdateChecker {

    data class UpdateInfo(
        val version: String,
        val releaseUrl: String,
        val assetName: String,
        /** The installer as the GitHub release itself lists it. */
        val downloadUrl: String,
        /** `SHA256SUMS.txt` from the same release, or null when the release did not ship one. */
        val checksumUrl: String?,
        val notes: String?,
    )

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/vickyhubhai/Ariya/releases/latest"
    private const val MAX_METADATA_CHARS = 2_000_000

    val currentVersion: String = DesktopPlatform.appVersion

    private val json = Json { ignoreUnknownKeys = true }

    private val client: OkHttpClient = DesktopDownloadHttp.client.newBuilder()
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun check(
        http: OkHttpClient = client,
        url: String = LATEST_RELEASE_URL,
    ): UpdateInfo? = withContext(Dispatchers.IO) {
        runCatching { fetch(http, url) }
            .onFailure { DesktopTrackLog.log("update: check failed: ${it.message}") }
            .getOrNull()
    }

    /** The newest published release, whether or not this build has anything to install from it. */
    data class LatestRelease(val version: String, val releaseUrl: String, val notes: String?)

    /**
     * What the About page asks: which release is current.
     *
     * [check] answers "is there something to install", which is null both when the build is current
     * and when GitHub could not be reached — the wrong answer for a page that has to say which of
     * the two it is.
     */
    suspend fun latest(): LatestRelease? = withContext(Dispatchers.IO) {
        runCatching { fetchLatest(LATEST_RELEASE_URL) }
            .onFailure { DesktopTrackLog.log("update: latest failed: ${it.message}") }
            .getOrNull()
    }

    private fun fetchLatest(url: String): LatestRelease? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AriyaDesktop/$currentVersion")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body.string()
            if (body.length > MAX_METADATA_CHARS) return null
            val release = json.parseToJsonElement(body) as? JsonObject ?: return null
            if (release["draft"]?.jsonPrimitive?.booleanOrNull == true) return null
            if (release["prerelease"]?.jsonPrimitive?.booleanOrNull == true) return null
            val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val html = release["html_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (tag.isBlank() || html.isBlank()) return null
            return LatestRelease(
                version = tag.removePrefix("v"),
                releaseUrl = html,
                notes = release["body"]?.jsonPrimitive?.contentOrNull,
            )
        }
    }

    private fun fetch(http: OkHttpClient, url: String): UpdateInfo? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AriyaDesktop/$currentVersion")
            .build()
        http.newCall(request).execute().use { response ->
            if (response.code == 403 || response.code == 429) {
                val remaining = response.header("X-RateLimit-Remaining")
                val retry = response.header("Retry-After") ?: response.header("X-RateLimit-Reset")
                DesktopTrackLog.log(
                    "update: GitHub rate limit (HTTP ${response.code}, remaining=$remaining, retry=$retry)",
                )
                return null
            }
            if (!response.isSuccessful) {
                DesktopTrackLog.log("update: GitHub returned HTTP ${response.code}")
                return null
            }
            val body = response.body.string()
            if (body.length > MAX_METADATA_CHARS) {
                DesktopTrackLog.log("update: release metadata was unreasonably large")
                return null
            }
            val release = json.parseToJsonElement(body) as? JsonObject
            if (release == null) {
                DesktopTrackLog.log("update: release metadata was not a JSON object")
                return null
            }
            return updateFromRelease(release)
        }
    }

    /**
     * The update this release represents, or null when it is not one Ariya can install. A
     * release without a matching desktop file (for example the Android-only v1.3.0) is not an
     * update, even when its version number is higher.
     */
    internal fun updateFromRelease(release: JsonObject): UpdateInfo? {
        if (release["draft"]?.jsonPrimitive?.booleanOrNull == true) return null
        if (release["prerelease"]?.jsonPrimitive?.booleanOrNull == true) return null
        val tag = release["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val url = release["html_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (tag.isBlank() || url.isBlank()) return null
        val version = tag.removePrefix("v")
        // A dash means a pre-release by the project's own naming, whatever the API flag says.
        if (version.isBlank() || version.contains('-')) return null
        if (!isNewer(version, currentVersion)) return null

        val target = DesktopReleaseAssets.currentTarget() ?: return null
        val asset = DesktopReleaseAssets.select(
            DesktopReleaseAssets.parseAssets(release),
            target,
            version,
        ) ?: return null

        return UpdateInfo(
            version = version,
            releaseUrl = url,
            assetName = asset.name,
            downloadUrl = asset.downloadUrl,
            checksumUrl = DesktopReleaseAssets.checksumAsset(release)?.downloadUrl,
            notes = release["body"]?.jsonPrimitive?.contentOrNull,
        )
    }

    private class Parsed(val parts: List<Int>, val preRelease: Boolean)

    private fun parse(raw: String): Parsed {
        val dash = raw.indexOf('-')
        val base = if (dash >= 0) raw.substring(0, dash) else raw
        return Parsed(base.split('.').map { it.toIntOrNull() ?: 0 }, dash >= 0)
    }

    /** Numeric comparison, with a `-betaN` build counted as older than the plain release it leads up to. */
    internal fun isNewer(latest: String, current: String): Boolean {
        val l = parse(latest)
        val c = parse(current)
        for (i in 0 until maxOf(l.parts.size, c.parts.size)) {
            val a = l.parts.getOrElse(i) { 0 }
            val b = c.parts.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return c.preRelease && !l.preRelease
    }
}
