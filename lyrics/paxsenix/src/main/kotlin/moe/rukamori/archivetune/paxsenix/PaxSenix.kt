/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.paxsenix

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * paxsenix.org — one gateway that fronts Musixmatch, Spotify and lrcget.
 *
 * Every route it answers is bearer-authenticated against a key the *user*
 * obtains from the PaxSenix service, so nothing here runs, or claims to run,
 * until that key is entered in Settings -> Lyrics -> PaxSenix. Without a key the
 * provider reports a failure instead of inventing a public fallback: the
 * keyless Apple route BitChord also offers is reached by scraping a web-player
 * token, and Ariya already gets Apple TTML from BetterLyrics.
 *
 * Ported from BitChord (GPL-3.0, the BitChord authors). BitChord parses these
 * bodies into its own line model; here the document is handed back untouched so
 * Ariya's LrcParser can read the TTML/LRC word and line timings it already
 * understands.
 */
object PaxSenix {
    private const val API = "https://api.paxsenix.org"
    private const val USER_AGENT = "Ariya (https://github.com/vickyhubhai/Ariya)"
    private const val MINIMUM_MATCH_SCORE = 10
    private const val MAX_UNWRAP_DEPTH = 3

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 6_000
                socketTimeoutMillis = 15_000
            }
            engine {
                config {
                    connectTimeout(6, TimeUnit.SECONDS)
                    readTimeout(15, TimeUnit.SECONDS)
                }
            }
            expectSuccess = false
        }
    }

    @Volatile
    private var apiKey: String = ""

    /** The key the user configured; a pasted `Bearer …` prefix is dropped. */
    fun setApiKey(value: String?) {
        apiKey = normalizeApiKey(value.orEmpty())
    }

    fun hasApiKey(): Boolean = apiKey.isNotBlank()

    /** What the user has to do before this provider can answer anything. */
    internal fun missingKeyFailure(): IllegalStateException =
        IllegalStateException("PaxSenix needs an API key — add yours in Settings > Lyrics")

    /**
     * Musixmatch first because it is queried by title/artist/duration directly;
     * Spotify needs a search round-trip and lrcget returns candidates rather than
     * an answer.
     */
    suspend fun getLyrics(
        title: String,
        artist: String,
        durationSeconds: Int = -1,
    ): Result<String> =
        runCatching {
            val key = apiKey
            if (key.isBlank()) throw missingKeyFailure()
            if (title.isBlank() && artist.isBlank()) {
                throw IllegalStateException("Nothing to search for")
            }
            val durationMs = if (durationSeconds > 0) durationSeconds * 1000L else 0L
            musixmatchLyrics(title, artist, durationSeconds, key)
                ?: spotifyLyrics(title, artist, durationMs, key)
                ?: lrcGetLyrics(title, artist, durationMs, key)
                ?: throw IllegalStateException("PaxSenix has no lyrics for \"$artist - $title\"")
        }

    private suspend fun musixmatchLyrics(
        title: String,
        artist: String,
        durationSeconds: Int,
        key: String,
    ): String? {
        val seconds = if (durationSeconds > 0) durationSeconds.toString() else "0"
        val body =
            getBody(
                path = "lyrics/musixmatch",
                key = key,
                query = listOf("t" to title, "a" to artist, "d" to seconds),
            ) ?: return null
        return lyricsFrom(body)
    }

    private suspend fun spotifyLyrics(
        title: String,
        artist: String,
        durationMs: Long,
        key: String,
    ): String? {
        val search = getBody("spotify/search", key, listOf("q" to "$title $artist")) ?: return null
        val trackId = bestCandidateId(search, title, artist, durationMs) ?: return null
        val body = getBody("lyrics/spotify", key, listOf("id" to trackId)) ?: return null
        return lyricsFrom(body)
    }

    private suspend fun lrcGetLyrics(
        title: String,
        artist: String,
        durationMs: Long,
        key: String,
    ): String? {
        val body = getBody("lyrics/lrcget", key, listOf("q" to "$title $artist")) ?: return null
        return pickDocument(body, title, artist, durationMs)
    }

    private class KeyRejectedException(status: Int) :
        RuntimeException("PaxSenix rejected the configured API key (HTTP $status)")

    /**
     * A route that cannot be reached is a miss, so the next route or provider can
     * still answer; a rejected key is not, because every route would fail the
     * same way and the user needs to be told the key is the problem.
     */
    private suspend fun getBody(
        path: String,
        key: String,
        query: List<Pair<String, String>>,
    ): String? {
        val response =
            try {
                client.get("$API/$path") {
                    header("User-Agent", USER_AGENT)
                    header("Accept", "application/json, text/plain, */*")
                    header("Authorization", "Bearer $key")
                    query.forEach { (name, value) -> if (value.isNotBlank()) parameter(name, value) }
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (network: Exception) {
                return null
            }
        val status = response.status.value
        if (status == 401 || status == 403) throw KeyRejectedException(status)
        if (!response.status.isSuccess()) return null
        return runCatching { response.bodyAsText() }.getOrNull()?.takeIf(String::isNotBlank)
    }

    /** The lyric document inside whatever envelope the gateway wrapped it in. */
    internal fun lyricsFrom(raw: String): String? = unwrapContent(raw)?.takeIf(::hasLyricText)

    internal fun unwrapContent(
        raw: String,
        depth: Int = 0,
    ): String? {
        var value = raw.replace("\uFEFF", "").trim()
        if (value.isEmpty()) return null
        if (value.startsWith("```")) {
            value =
                value
                    .lineSequence()
                    .drop(1)
                    .toList()
                    .let { lines -> if (lines.lastOrNull()?.trim() == "```") lines.dropLast(1) else lines }
                    .joinToString("\n")
                    .trim()
        }
        // Only a real envelope is unwrapped: an LRC document opens with a time or
        // metadata tag, and reading that as lenient JSON would lose the brackets
        // that mark it as not a lyric.
        if (!looksLikeJson(value)) return value
        val element = runCatching { json.parseToJsonElement(value) }.getOrNull() ?: return value
        return unwrapElement(element, depth)
    }

    private fun looksLikeJson(value: String): Boolean =
        value.startsWith("{") ||
            value.startsWith("[{") ||
            (value.startsWith("\"") && value.endsWith("\""))

    private fun unwrapElement(
        element: JsonElement,
        depth: Int,
    ): String? {
        if (depth > MAX_UNWRAP_DEPTH) return null
        return when (element) {
            is JsonPrimitive ->
                element.contentOrNull?.trim()?.takeIf(String::isNotEmpty)?.let { text ->
                    val nested = runCatching { json.parseToJsonElement(text) }.getOrNull()
                    if (nested != null && nested !is JsonPrimitive) unwrapElement(nested, depth + 1) else text
                }

            // Never joined: the array is a list of recordings, and stitching their
            // documents into one body restarts every timestamp at zero.
            is JsonArray ->
                element
                    .mapNotNull { unwrapElement(it, depth + 1) }
                    .firstOrNull(::hasLyricText)

            is JsonObject -> {
                if (isErrorEnvelope(element)) return null
                CONTENT_KEYS
                    .firstNotNullOfOrNull { key -> element[key]?.let { unwrapElement(it, depth + 1) } }
                    ?: (element["metadata"] as? JsonObject)?.let { unwrapElement(it, depth + 1) }
                    ?: element["words"]?.let { unwrapElement(it, depth + 1) }
            }
        }
    }

    private fun isErrorEnvelope(element: JsonObject): Boolean {
        if ((element["isError"] as? JsonPrimitive)?.booleanOrNull == true) return true
        if ((element["ok"] as? JsonPrimitive)?.booleanOrNull == false) return true
        val error = element["error"] ?: return false
        return error !is JsonNull && error.toString().trim('"') !in setOf("", "false", "null")
    }

    /**
     * A usable body says something: a metadata tag (`[ti:…]`), a bare time tag, or
     * markup with no text between the tags is not a lyric.
     */
    internal fun hasLyricText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.startsWith("<")) {
            if (!(TTML_ROOT.containsMatchIn(trimmed) || trimmed.contains("w3.org/ns/ttml", ignoreCase = true))) {
                return false
            }
            return TTML_TEXT
                .findAll(trimmed)
                .map { it.value.trim() }
                .any(String::isNotEmpty)
        }
        return trimmed.lineSequence().any(::isLyricLine)
    }

    private fun isLyricLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        val afterTimes = LEADING_TIME_TAG.replaceFirst(trimmed, "")
        if (afterTimes != trimmed) {
            // A time tag only means something with text after it; the metadata tags
            // that can follow one (`[00:01.00][by:someone]`) are still not a lyric.
            return METADATA_TAG.replace(afterTimes.trim(), "").trim().isNotEmpty()
        }
        return !trimmed.startsWith("[")
    }

    /**
     * `lyrics/lrcget` returns search candidates, not an answer: score each one on
     * the metadata it carries and keep the single best document.
     */
    internal fun pickDocument(
        raw: String,
        title: String,
        artist: String,
        durationMs: Long,
    ): String? {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull()
        val documents =
            when {
                // A `lyrics` field that is a plain string is the usual single-answer
                // shape and belongs to the unwrap path, not this one.
                root is JsonObject -> (root["lyrics"] ?: root["data"]) as? JsonArray ?: return lyricsFrom(raw)

                root is JsonArray -> root
                else -> return lyricsFrom(raw)
            }

        val parsed =
            documents.mapNotNull { element ->
                val text = unwrapElement(element, 1)?.takeIf(::hasLyricText) ?: return@mapNotNull null
                val metadata = ((element as? JsonObject)?.get("attributes") as? JsonObject) ?: (element as? JsonObject)
                val metadataScore = metadata?.candidateScore(title, artist, durationMs) ?: 0
                ParsedDocument(
                    text = text,
                    metadataScore = metadataScore,
                    durationDistanceMs = durationDistance(text, durationMs),
                    timedLines = text.lineSequence().count { LEADING_TIME_TAG.containsMatchIn(it.trim()) },
                )
            }
        return parsed
            .maxWithOrNull(
                compareBy<ParsedDocument> { it.metadataScore }
                    .thenBy { -it.durationDistanceMs }
                    .thenBy { it.timedLines },
            )?.text
    }

    private fun durationDistance(
        text: String,
        durationMs: Long,
    ): Long {
        if (durationMs <= 0L) return 0L
        // TTML keeps its timings in attributes rather than [mm:ss] tags, so a
        // document this cannot read gets neither a bonus nor a penalty; the
        // metadata score decides those, which is what it is for.
        val last = lineTimestamps(text).maxOrNull() ?: return 0L
        return abs(last - durationMs)
    }

    internal fun lineTimestamps(text: String): List<Long> =
        LINE_TIME
            .findAll(text)
            .map { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                val fraction = match.groupValues[3]
                val millis =
                    when (fraction.length) {
                        0 -> 0L
                        1 -> fraction.toLong() * 100L
                        2 -> fraction.toLong() * 10L
                        else -> fraction.take(3).toLong()
                    }
                minutes * 60_000L + seconds * 1_000L + millis
            }.toList()

    internal fun bestCandidateId(
        raw: String,
        title: String,
        artist: String,
        durationMs: Long,
    ): String? {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return null
        val candidates = buildList { root.collectCandidates(this) }
        return candidates
            .map { it to it.score(title, artist, durationMs) }
            .maxByOrNull { (_, score) -> score }
            ?.takeIf { (_, score) -> score >= MINIMUM_MATCH_SCORE }
            ?.first
            ?.id
            ?.takeIf(String::isNotBlank)
    }

    private fun JsonElement.collectCandidates(into: MutableList<PaxSenixCandidate>) {
        when (this) {
            is JsonArray -> forEach { it.collectCandidates(into) }
            is JsonObject -> {
                toCandidate()?.let(into::add)
                values.forEach { it.collectCandidates(into) }
            }

            // A leaf carries no candidate of its own.
            else -> Unit
        }
    }

    private fun JsonObject.toCandidate(): PaxSenixCandidate? {
        val details = this["attributes"] as? JsonObject ?: this
        val id = firstString(ID_KEYS) ?: return null
        val title = details.firstString(TITLE_KEYS) ?: return null
        val artist = details.firstString(ARTIST_KEYS) ?: details.artistNames().orEmpty()
        return PaxSenixCandidate(id, title, artist, details.firstLong(DURATION_KEYS).toDurationMs())
    }

    private fun JsonObject.candidateScore(
        title: String,
        artist: String,
        durationMs: Long,
    ): Int {
        val candidate = toCandidate() ?: PaxSenixCandidate(
            id = "",
            title = firstString(TITLE_KEYS).orEmpty(),
            artist = firstString(ARTIST_KEYS) ?: artistNames().orEmpty(),
            durationMs = firstLong(DURATION_KEYS).toDurationMs(),
        )
        return candidate.score(title, artist, durationMs)
    }

    private fun JsonObject.artistNames(): String? =
        when (val artists = this["artists"] ?: this["artist"]) {
            is JsonPrimitive -> artists.contentOrNull
            is JsonObject -> artists.firstString(listOf("name", "artistName", "title"))
            is JsonArray ->
                artists
                    .mapNotNull {
                        when (it) {
                            is JsonPrimitive -> it.contentOrNull
                            is JsonObject -> it.firstString(listOf("name", "artistName", "title"))
                            else -> null
                        }
                    }.joinToString(", ")
                    .takeIf(String::isNotEmpty)

            else -> null
        }

    private fun JsonObject.firstString(keys: List<String>): String? =
        keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }

    private fun JsonObject.firstLong(keys: List<String>): Long? =
        keys.firstNotNullOfOrNull { key -> (this[key] as? JsonPrimitive)?.longOrNull }

    private fun Long?.toDurationMs(): Long =
        when {
            this == null || this <= 0L -> 0L
            this < 10_000L -> this * 1000L
            else -> this
        }

    private data class ParsedDocument(
        val text: String,
        val metadataScore: Int,
        val durationDistanceMs: Long,
        val timedLines: Int,
    )

    private val ID_KEYS = listOf("id", "trackId", "track_id", "realId")
    private val TITLE_KEYS = listOf("name", "title", "trackName", "track_name")
    private val ARTIST_KEYS = listOf("artistName", "artist_name")
    private val DURATION_KEYS = listOf("durationInMillis", "durationMs", "duration_ms", "duration")

    // Order matters: a named lyric field says what the document is, and the
    // generic envelopes (`data`, `result`, `response`) are only consulted once
    // none of them is present.
    private val CONTENT_KEYS =
        listOf(
            "ttml",
            "ttmlContent",
            "lyrics",
            "lrc",
            "content",
            "text",
            "plainLyrics",
            "syncedLyrics",
            "line",
            "lines",
            "lyric",
            "data",
            "result",
            "response",
        )

    private val TTML_ROOT = Regex("""(?i)<(?:[A-Za-z_][\w.-]*:)?tt(?:\s|>)""")
    private val TTML_TEXT = Regex("""(?is)>([^<>]+)<""")
    private val LEADING_TIME_TAG = Regex("""^(?:\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\])+""")
    private val METADATA_TAG = Regex("""\[[A-Za-z][A-Za-z0-9]*:[^\]]*]""")
    private val LINE_TIME = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")
}

/**
 * The best match among the candidates a search route returned: title carries the
 * weight, the artist breaks a tie so a cover is not taken for the original, and a
 * duration within a few seconds confirms the recording.
 */
data class PaxSenixCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
) {
    internal fun score(
        wantedTitle: String,
        wantedArtist: String,
        wantedDurationMs: Long,
    ): Int {
        var score = textScore(title, wantedTitle, EXACT_TITLE, PARTIAL_TITLE) +
            textScore(artist, wantedArtist, EXACT_ARTIST, PARTIAL_ARTIST)
        if (wantedDurationMs > 0L && durationMs > 0L) {
            score +=
                when (abs(durationMs - wantedDurationMs)) {
                    in 0L..2_999L -> 10
                    in 0L..9_999L -> 5
                    else -> 0
                }
        }
        return score
    }

    private fun textScore(
        candidate: String,
        wanted: String,
        exact: Int,
        partial: Int,
    ): Int =
        when {
            candidate.isBlank() || wanted.isBlank() -> 0
            candidate.equals(wanted, ignoreCase = true) -> exact
            candidate.contains(wanted, ignoreCase = true) || wanted.contains(candidate, ignoreCase = true) -> partial
            else -> 0
        }

    private companion object {
        const val EXACT_TITLE = 20
        const val PARTIAL_TITLE = 10
        const val EXACT_ARTIST = 15
        const val PARTIAL_ARTIST = 5
    }
}

/** Settings may store either the bare key or a copied `Bearer …` header value. */
fun normalizeApiKey(value: String): String {
    val trimmed = value.trim()
    return if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
        trimmed.substringAfter(' ').trim()
    } else {
        trimmed
    }
}
