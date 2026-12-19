/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.bini

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * lyrics-api.binimum.org — Apple Music TTML from a third host, and the only one
 * here that answers to a recording (by ISRC) as well as a name. Its search
 * returns a `lyricsUrl` pointing at the lrc.red catalogue, so the document is a
 * second fetch. A miss is a 404 (surfaced as a failed Result), not an empty list.
 *
 * Ported from BitChord (GPL-3.0, the BitChord authors) and adapted to Ariya's
 * `Result<String>` contract: the raw TTML body is returned directly.
 */
object BiniLyrics {
    private const val BASE = "https://lyrics-api.binimum.org/"

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(
                    Json {
                        isLenient = true
                        ignoreUnknownKeys = true
                    },
                )
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 15000
                connectTimeoutMillis = 10000
                socketTimeoutMillis = 15000
            }
            defaultRequest { url(BASE) }
            expectSuccess = true
        }
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
        album: String? = null,
        durationSeconds: Int = -1,
    ): Result<String> = runCatching {
        val body: String =
            client.get {
                parameter("track", title)
                parameter("artist", artist)
                if (!album.isNullOrBlank()) parameter("album", album)
                if (durationSeconds > 0) parameter("duration", durationSeconds.toString())
            }.body()
        val hit =
            best(
                json.decodeFromString<Response>(body).results.orEmpty(),
                title,
                artist,
                durationSeconds,
            ) ?: throw IllegalStateException("No matching Bini result")
        val url = hit.lyricsUrl
            ?.takeIf { it.startsWith("https://lrc.red/s/") && it.endsWith(".ttml") }
            ?: throw IllegalStateException("No lrc.red document")
        val ttml = client.get(url).body<String>()
        ttml.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Empty lyrics document")
    }

    /**
     * The candidate that names this recording. Bini ranks by its own idea of
     * relevance, but the first row is not always the album cut: remixes and
     * live versions share a title. These are the same strict rules lrc.red uses.
     */
    internal fun best(
        hits: List<Hit>,
        title: String,
        artist: String,
        durationSeconds: Int,
    ): Hit? {
        val wantedTitle = coreOf(title)
        val wantedVersion = versionOf(title)
        val wantedArtists = artistsOf(artist)
        val seconds = durationSeconds.toDouble()

        fun distance(hit: Hit): Double =
            if (durationSeconds > 0 && hit.duration != null) abs(hit.duration - seconds) else 0.0

        return hits
            .filter { hit ->
                val name = hit.trackName ?: return@filter false
                hit.isrc?.let(::validIsrc) == true &&
                    hit.lyricsUrl?.startsWith("https://lrc.red/s/") == true &&
                    coreOf(name) == wantedTitle &&
                    versionOf(name) == wantedVersion &&
                    (wantedArtists.isEmpty() || artistsOf(hit.artistName.orEmpty()).any { it in wantedArtists }) &&
                    (durationSeconds <= 0 || distance(hit) <= 3.0)
            }
            .minByOrNull(::distance)
    }

    private fun validIsrc(value: String): Boolean =
        Regex("""[A-Z]{2}[A-Z0-9]{3}\d{7}""").matches(value.trim().uppercase(Locale.ROOT))

    /** "Song (Live) - 2011 Remaster" -> "song". */
    private fun coreOf(title: String): String =
        normalized(title.replace(BRACKETED, " ").substringBefore(" - "))
            .ifEmpty { normalized(title) }

    private fun versionOf(title: String): Set<String> {
        val extras = BRACKETED.findAll(title).joinToString(" ") { it.value } +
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

    @Serializable
    data class Response(
        val total: Int? = null,
        val source: String? = null,
        val results: List<Hit>? = null,
    )

    @Serializable
    data class Hit(
        @SerialName("track_name") val trackName: String? = null,
        @SerialName("artist_name") val artistName: String? = null,
        @SerialName("album_name") val albumName: String? = null,
        val duration: Int? = null,
        val isrc: String? = null,
        @SerialName("timing_type") val timingType: String? = null,
        val lyricsUrl: String? = null,
    )
}
