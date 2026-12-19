/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by Ac Rukamori
 * GPL-3.0 License | Contributors: see git history
 *
 * JioSaavn search/stream plumbing is adapted from BitChord (GPL-3.0,
 * the BitChord authors). Only the catalogue and CDN are used; no audio is
 * generated or re-encoded here.
 */
package moe.rukamori.archivetune.jiosaavn

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.net.URI
import java.text.Normalizer
import java.util.Base64
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

@Serializable
internal data class RawArtist(
    val name: String = "",
)

@Serializable
internal data class RawArtistMap(
    @SerialName("primary_artists") val primaryArtists: List<RawArtist> = emptyList(),
    @SerialName("featured_artists") val featuredArtists: List<RawArtist> = emptyList(),
)

@Serializable
internal data class RawMoreInfo(
    val album: String = "",
    @SerialName("encrypted_media_url") val encryptedMediaUrl: String = "",
    val duration: String = "",
    @SerialName("320kbps") val has320: String = "",
    val artistMap: RawArtistMap = RawArtistMap(),
) {
    val supports320: Boolean get() = has320.equals("true", ignoreCase = true)
}

@Serializable
internal data class RawSong(
    val id: String = "",
    val title: String = "",
    val image: String = "",
    @SerialName("explicit_content") val explicitContent: String = "",
    @SerialName("more_info") val moreInfo: RawMoreInfo = RawMoreInfo(),
) {
    val explicit: Boolean
        get() = explicitContent == "1" || explicitContent.equals("true", ignoreCase = true)

    val artist: String
        get() =
            (moreInfo.artistMap.primaryArtists + moreInfo.artistMap.featuredArtists)
                .map { it.name }
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(", ")

    val durationSeconds: Int
        get() = moreInfo.duration.toIntOrNull() ?: -1

    fun toSong(): JioSaavnSong =
        JioSaavnSong(
            id = id,
            title = title,
            artist = artist,
            album = moreInfo.album,
            durationSeconds = durationSeconds,
            explicit = explicit,
            supports320 = moreInfo.supports320,
            encryptedMediaUrl = moreInfo.encryptedMediaUrl,
            imageUrl = image,
        )
}

@Serializable
internal data class RawSearchResponse(
    val results: List<RawSong> = emptyList(),
)

/** A catalogue row narrowed to the fields playback needs. */
data class JioSaavnSong(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Int,
    val explicit: Boolean,
    val supports320: Boolean,
    val encryptedMediaUrl: String,
    val imageUrl: String,
)

/** A real CDN URL and the rendition it will actually deliver. */
data class JioSaavnStream(
    val url: String,
    val kbps: Int?,
    val expiresInSeconds: Int = 3600,
)

/**
 * Decrypt JioSaavn's DES-ECB media link. The key is the one the public web
 * player has used for years; it is not a secret and gives no access beyond the
 * catalogue row the API already returned.
 */
internal fun decryptJioSaavnUrl(encryptedUrl: String): String {
    if (encryptedUrl.isBlank()) return ""
    return runCatching {
        val key = SecretKeySpec("38346591".toByteArray(Charsets.UTF_8), "DES")
        val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, key)
        val decoded = Base64.getDecoder().decode(encryptedUrl.trim())
        String(cipher.doFinal(decoded), Charsets.UTF_8).trim()
    }.getOrDefault("")
}

/**
 * Pick the rendition this recording really has.
 *
 * The API marks 320 separately. Rewriting `_96` to `_320` when that flag is
 * false produces a 404, not an upgrade, so the rewrite is gated. A requested
 * 256/320 uses the 320 object when present; lower requests leave the CDN URL
 * alone because JioSaavn does not advertise a reliable 128/48 rendition.
 */
internal fun selectJioSaavnStream(
    decryptedUrl: String,
    supports320: Boolean,
    targetKbps: Int?,
): JioSaavnStream? {
    if (decryptedUrl.isBlank()) return null
    val host = runCatching { URI(decryptedUrl).host }.getOrNull()?.lowercase(Locale.ROOT)
    if (host == null || !host.endsWith("saavncdn.com")) return null
    val rendition = RENDITION.find(decryptedUrl)
        ?: return JioSaavnStream(decryptedUrl, null)
    val offered = rendition.groupValues[1].toIntOrNull() ?: return JioSaavnStream(decryptedUrl, null)
    val extension = rendition.groupValues[2]

    val wants320 = targetKbps == null || targetKbps >= 256
    if (!wants320 || !supports320 || offered >= 320) {
        return JioSaavnStream(decryptedUrl, offered)
    }

    val rewritten = decryptedUrl.replaceRange(rendition.range, "_320.$extension")
    return JioSaavnStream(rewritten, 320)
}

/**
 * The catalogue row that names this recording. JioSaavn's own search order is
 * not a match guarantee: remixes, instrumentals and edits share a title, and
 * the album cut and single can differ by a second. The same strict rules used
 * for lrc.red are applied here before a stream is taken.
 */
internal fun bestJioSaavnMatch(
    songs: List<JioSaavnSong>,
    title: String,
    artist: String,
    durationSeconds: Int,
    album: String? = null,
): JioSaavnSong? {
    val wantedTitle = coreTitle(title)
    val wantedVersion = versionOf(title)
    val wantedArtists = artistsOf(artist)
    val wantedAlbum = album?.let(::normalized).orEmpty()
    if (wantedTitle.isBlank()) return null

    fun distance(song: JioSaavnSong): Int =
        if (durationSeconds > 0 && song.durationSeconds > 0) {
            abs(song.durationSeconds - durationSeconds)
        } else {
            0
        }

    return songs
        .asSequence()
        .filter { song ->
            song.id.isNotBlank() &&
                song.encryptedMediaUrl.isNotBlank() &&
                coreTitle(song.title) == wantedTitle &&
                versionOf(song.title) == wantedVersion &&
                artistMatches(wantedArtists, artistsOf(song.artist)) &&
                (durationSeconds <= 0 || song.durationSeconds <= 0 || distance(song) <= 5)
        }
        .sortedWith(
            compareBy<JioSaavnSong> { distance(it) }
                .thenByDescending { wantedAlbum.isNotEmpty() && normalized(it.album).contains(wantedAlbum) }
                .thenByDescending { it.explicit }
                .thenBy { it.title },
        )
        .firstOrNull()
}

private fun artistMatches(wanted: Set<String>, candidate: Set<String>): Boolean {
    if (wanted.isEmpty() || candidate.isEmpty()) return true
    return wanted.any { target -> candidate.any { it == target || it.contains(target) || target.contains(it) } }
}

private fun coreTitle(title: String): String =
    normalized(title.replace(BRACKETED, " ").substringBefore(" - "))
        .ifEmpty { normalized(title) }

private fun versionOf(title: String): Set<String> {
    val extras =
        BRACKETED.findAll(title).joinToString(" ") { it.value } +
            " " + title.substringAfter(" - ", "")
    return normalized(extras).split(' ').filter { it in VERSION_WORDS }.toSet()
}

private fun artistsOf(artist: String): Set<String> =
    artist.split(ARTIST_SEPARATORS).map(::normalized).filter { it.isNotEmpty() }.toSet()

private fun normalized(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .lowercase(Locale.ROOT)
        .map { if (it.isLetterOrDigit()) it else ' ' }
        .joinToString("")
        .replace(WHITESPACE, " ")
        .trim()

private val RENDITION = Regex("""_(48|96|160|320)\.(mp4|aac|mp3)(?=[?#]|$)""", RegexOption.IGNORE_CASE)
private val BRACKETED = Regex("""[(\[][^)\]]*[)\]]""")
private val COMBINING_MARKS = Regex("""\p{Mn}+""")
private val WHITESPACE = Regex("""\s+""")
private val ARTIST_SEPARATORS = Regex(
    """\s*(?:,|&|;|/|\s+and\s+|\s+x\s+|\s+with\s+|\s+feat\.?\s+|\s+ft\.?\s+)\s*""",
    RegexOption.IGNORE_CASE,
)
private val VERSION_WORDS = setOf(
    "live", "remix", "remixed", "mix", "acoustic", "unplugged", "instrumental",
    "karaoke", "cappella", "acapella", "demo", "edit", "version", "cover",
    "sped", "slowed", "reverb", "nightcore", "lofi", "orchestral", "extended",
)

object JioSaavnService {
    private const val BASE_URL = "https://www.jiosaavn.com/api.php"
    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val client by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 8_000
                connectTimeoutMillis = 4_000
                socketTimeoutMillis = 8_000
            }
            defaultRequest {
                headers.append(HttpHeaders.Accept, "application/json")
                headers.append(
                    HttpHeaders.UserAgent,
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
                )
                headers.append(HttpHeaders.AcceptLanguage, "en-IN,en;q=0.9")
                headers.append(HttpHeaders.Cookie, "explicit_content=1")
            }
            expectSuccess = false
        }
    }

    suspend fun search(title: String, artist: String): List<JioSaavnSong> {
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return emptyList()
        return runCatching {
            val response = client.get(BASE_URL) {
                parameter("__call", "search.getResults")
                parameter("_format", "json")
                parameter("_marker", "0")
                parameter("api_version", "4")
                parameter("ctx", "android")
                parameter("q", query)
                parameter("p", "1")
                parameter("n", "12")
            }
            if (response.status != HttpStatusCode.OK) return emptyList()
            json.decodeFromString<RawSearchResponse>(response.bodyAsText()).results.map(RawSong::toSong)
        }.getOrDefault(emptyList())
    }

    suspend fun getStream(songId: String, targetKbps: Int? = null): JioSaavnStream? =
        fetchStream(songId, targetKbps)

    private suspend fun fetchStream(songId: String, targetKbps: Int?): JioSaavnStream? {
        if (songId.isBlank()) return null
        return runCatching {
            val response = client.get(BASE_URL) {
                parameter("__call", "song.getDetails")
                parameter("_format", "json")
                parameter("_marker", "0")
                parameter("api_version", "4")
                parameter("ctx", "android")
                parameter("pids", songId)
            }
            if (response.status != HttpStatusCode.OK) return null
            val root = json.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: return null
            val element =
                (root["songs"] as? JsonArray)?.firstOrNull()
                    ?: root.values.firstOrNull { it is JsonObject }
                    ?: return null
            val raw = json.decodeFromJsonElement(RawSong.serializer(), element)
            selectJioSaavnStream(
                decryptJioSaavnUrl(raw.moreInfo.encryptedMediaUrl),
                raw.moreInfo.supports320,
                targetKbps,
            )
        }.getOrNull()
    }

    /**
     * Search, match, then resolve the chosen row's own encrypted link. The
     * second request is what gives a fresh CDN URL when a cached one expires.
     */
    suspend fun resolve(
        title: String,
        artist: String,
        album: String?,
        durationSeconds: Int,
        targetKbps: Int?,
    ): JioSaavnStream? {
        val match = bestJioSaavnMatch(search(title, artist), title, artist, durationSeconds, album) ?: return null
        return fetchStream(match.id, targetKbps)
    }
}
