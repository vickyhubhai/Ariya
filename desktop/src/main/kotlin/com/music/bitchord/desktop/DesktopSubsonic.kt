package com.music.bitchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** One track, as a Subsonic server describes it — the API's `Child` and `Song` object. */
@Serializable
private data class SubsonicSong(
    val id: String = "",
    val title: String = "",
    val album: String = "",
    val artist: String = "",
    @SerialName("displayArtist") val displayArtist: String = "",
    val artists: List<SubsonicArtist> = emptyList(),
    @SerialName("albumId") val albumId: String = "",
    @SerialName("coverArt") val coverArt: String = "",
    val duration: Int = 0,
    @SerialName("bitRate") val bitRate: Int = 0,
    @SerialName("contentType") val contentType: String = "",
    val suffix: String = "",
    val isVideo: Boolean = false,
    @SerialName("explicitStatus") val explicitStatus: String = "",
) {
    /** The byline to file the row under: OpenSubsonic's credit list beats the flat string. */
    val byline: String
        get() = artists.map(SubsonicArtist::name).filter(String::isNotBlank).joinToString(", ")
            .ifBlank { displayArtist.ifBlank { artist }.ifBlank { "Unknown Artist" } }

    /** The container the server says the bytes are in, named the way the format line names it. */
    val codec: String
        get() = suffix.lowercase(Locale.ROOT).ifBlank {
            contentType.substringAfterLast('/').substringBefore(';').trim().lowercase(Locale.ROOT)
        }

    /** A bit-exact file, by extension first and by the server's own words after. */
    val isLossless: Boolean
        get() = codec in LOSSLESS_CONTAINERS ||
            DesktopModuleSource.qualityTier("$codec $contentType") == DesktopModuleSource.LOSSLESS

    companion object {
        private val LOSSLESS_CONTAINERS = setOf("flac", "alac", "wav", "aiff", "aif", "ape", "wv", "dsf", "dff")
    }
}

/** An OpenSubsonic credit — a name with the artist's own address behind it. */
@Serializable
private data class SubsonicArtist(val id: String = "", val name: String = "")

/** One server's track, addressed the way the rest of the desktop app addresses tracks. */
internal data class DesktopSubsonicTrackRef(val sourceId: String, val trackId: String)

/** Why a server could not be used, phrased so that no account ever appears in it. */
internal class DesktopSubsonicUnavailable(message: String) : Exception(message)

/**
 * The desktop's side of the Subsonic API — the protocol a listener's own music server is most
 * likely to speak: Navidrome, Airsonic, gonic, Ampache, and Subsonic itself.
 *
 * Ported from Sonora's `crates/music/src/subsonic` and shaped to this app's source layer, where it
 * is a *stream source*: it answers "do you hold this track" and "hand over its audio", and leaves
 * browsing to the catalogue it sits beside. Sonora's album, playlist and radio browsing has no
 * counterpart to hang on this side, whose [SourceAdapter] contract is `resolve`/`matches`/`owns`.
 *
 * Every request does the two things the API asks of it: it signs with `t = md5(password + salt)`
 * and sends the salt as `s`, so the password is never on the wire, and it carries `v`, `c` and
 * `f=json`, since a server that is not told who is asking answers XML.
 */
internal object DesktopSubsonic {
    private const val TRACK_PREFIX = "subsonic:"
    private const val SEPARATOR = "\u001F"
    private const val API_VERSION = "1.16.1"
    private const val CLIENT_NAME = "ariya"
    private const val COVER_PX = 500
    private const val SEARCH_ROWS = 50

    /** How many rows are held so their container can be named without asking again. */
    private const val REMEMBERED_ROWS = 4_000

    /**
     * The codes that mean "this account was not taken". A server that has aged its own token out
     * answers with one of these, so the first refusal is re-signed rather than believed.
     */
    private val REFUSALS = setOf(10, 40, 60, 70, 100, 401, 410)

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    // A signed URL carries the token in its query, and ktor's usual error handling puts the whole
    // URL into the message of the exception it throws for a non-2xx. Off, so every message this
    // file raises is one this file wrote.
    private val client = HttpClient(CIO) { expectSuccess = false }

    /** One server and the account to ask it with. */
    internal data class Account(val server: String, val username: String, val password: String)

    /** What a server said it is — the line the sources sheet reports back. */
    internal data class Server(val type: String, val version: String) {
        val description: String
            get() = listOf(type.ifBlank { "Subsonic" }, version).filter(String::isNotBlank).joinToString(" · ")
    }

    /**
     * The signature each server's requests carry, made once per account and kept.
     *
     * Sonora keeps it for the same reason: cover art URLs are signed with it, and one stable URL is
     * what lets the image cache hold a picture across the whole session instead of refetching a
     * URL that changed. Saving an edited account drops the entry, and a refusal re-makes it.
     */
    private val signatures = ConcurrentHashMap<String, String>()

    /** Rows this source searched for, so the stream can say what container it is without a second call. */
    private val rows = ConcurrentHashMap<String, SubsonicSong>()

    fun trackKey(sourceId: String, trackId: String): String = TRACK_PREFIX + sourceId + SEPARATOR + trackId

    fun parseTrack(videoId: String): DesktopSubsonicTrackRef? {
        if (!videoId.startsWith(TRACK_PREFIX)) return null
        val encoded = videoId.removePrefix(TRACK_PREFIX)
        val at = encoded.indexOf(SEPARATOR)
        if (at < 1) return null
        return DesktopSubsonicTrackRef(
            sourceId = encoded.substring(0, at),
            trackId = encoded.substring(at + SEPARATOR.length),
        )
    }

    /**
     * A server address from whatever was typed into the sources sheet.
     *
     * A bare address becomes `http://` rather than `https://`, which is the opposite of what
     * [DesktopMaloja] does for the same hole: Subsonic servers are overwhelmingly the listener's own
     * box on their own network, and the one behind TLS will have said so.
     */
    internal fun normalizeServer(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        return if ("://" in trimmed) trimmed else "http://$trimmed"
    }

    /** `md5(password + salt)` in the lowercase hex the API sends. */
    internal fun token(password: String, salt: String): String =
        MessageDigest.getInstance("MD5")
            .digest((password + salt).toByteArray(Charsets.UTF_8))
            .joinToString(separator = "") { "%02x".format(it) }

    /** Drops what was held for an edited or removed entry, so its next request signs afresh. */
    fun forget(config: DesktopSourceConfig) {
        val server = normalizeServer(config.baseUrl)
        signatures.keys.removeAll { it.startsWith("$server|") }
        rows.keys.removeAll { it.startsWith(trackKey(config.id, "")) }
    }

    /**
     * Asks a server what it is, without an account.
     *
     * A refusal is a good answer here: `status: failed` inside a `subsonic-response` envelope still
     * names the server, which is how the sheet tells a Subsonic address from a page of HTML before
     * it asks anybody for a password.
     */
    suspend fun probe(rawServer: String): Result<Server> = runCatching {
        val server = normalizeServer(rawServer)
        require(server.isNotBlank()) { "A Subsonic server needs an address" }
        describe(fetch("$server/rest/ping?v=$API_VERSION&c=$CLIENT_NAME&f=json"))
    }

    /** Signs in, and answers what the server said it is. */
    suspend fun verify(config: DesktopSourceConfig): Result<Server> = runCatching {
        val account = accountOf(config)
            ?: error("This server needs its address, user name and password before Ariya can ask")
        describe(ask(account, "ping", emptyList()))
    }

    /** The one-line health the sources sheet shows for an entry. */
    suspend fun health(config: DesktopSourceConfig): Result<String> =
        verify(config).map { it.description }

    /** This server's copies of [song], most confident first. */
    suspend fun matches(config: DesktopSourceConfig, song: Song): List<Song> {
        if (song.title.isBlank() || song.isVideo) return emptyList()
        val account = accountOf(config) ?: return emptyList()
        for (query in DesktopTrackMatcher.queries(song)) {
            val candidates = search(account, config.id, query).getOrDefault(emptyList())
            DesktopTrackMatcher.ranked(candidates, song).ifEmpty { null }?.let { return it }
        }
        return emptyList()
    }

    /**
     * The audio of a row this server handed over, at the quality the server holds it in.
     *
     * No conversion is asked for, so the server hands over the file it has — the whole reason a
     * listener configures one under a lossless ceiling.
     */
    suspend fun stream(config: DesktopSourceConfig, song: Song): Result<DesktopStream?> = runCatching {
        val account = accountOf(config) ?: return@runCatching null
        val ref = parseTrack(song.videoId) ?: return@runCatching null
        if (ref.sourceId != config.id) return@runCatching null
        val told = describeTrack(account, ref)
        DesktopStream(
            url = "${account.server}/rest/stream?${signedQuery(account)}&id=${encode(ref.trackId)}",
            format = DesktopStreamFormat(
                codec = told?.codec?.takeIf(String::isNotBlank),
                kbps = told?.bitRate?.takeIf { it > 0 },
            ),
            sourceId = config.id,
            durationSec = (song.durationMillis() / 1_000L).toInt().takeIf { it > 0 },
        )
    }

    /**
     * What the server said about a row, in the order the app can actually get at it.
     *
     * A row this source searched for is already held. One that came back with a restored queue is
     * not, and `getSong` is asked — one small call, whose answer the preroll covers.
     *
     * When even that says nothing, the stream is offered with no format rather than with a guessed
     * one: the registry then treats it as a floor to fall back on instead of believing a container
     * the server never named.
     */
    private suspend fun describeTrack(account: Account, ref: DesktopSubsonicTrackRef): SubsonicSong? {
        rows[trackKey(ref.sourceId, ref.trackId)]?.let { return it }
        val found = runCatching {
            val told = ask(account, "getSong", listOf("id" to ref.trackId))["song"] as? JsonObject
                ?: return@runCatching null
            json.decodeFromJsonElement(SubsonicSong.serializer(), told)
        }.getOrNull() ?: return null
        remember(trackKey(ref.sourceId, ref.trackId), found)
        return found
    }

    /** Rows from `search3`, addressed to this server so the stream can be routed back to it. */
    private suspend fun search(account: Account, sourceId: String, query: String): Result<List<Song>> =
        runCatching {
            if (query.isBlank()) return@runCatching emptyList()
            parseSearch(
                ask(account, "search3", listOf("query" to query, "songCount" to "$SEARCH_ROWS")),
                account,
                sourceId,
            )
        }

    /**
     * The rows a `search3` answer holds.
     *
     * Split out from [search] so the wire shape — which is where a Subsonic port usually goes wrong,
     * with its `displayArtist` and credit list beside the flat byline — can be read back from a
     * recorded answer without a server to ask.
     */
    internal fun parseSearch(response: JsonObject, account: Account, sourceId: String): List<Song> {
        val songs = ((response["search3"] as? JsonObject)?.get("song") as? JsonArray).orEmpty()
        return songs.mapNotNull { element ->
            runCatching { json.decodeFromJsonElement(SubsonicSong.serializer(), element) }.getOrNull()
        }.filter { it.id.isNotBlank() && it.title.isNotBlank() }
            // A video on the server is another recording, and never this track's stand-in.
            .filterNot(SubsonicSong::isVideo)
            .onEach { remember(trackKey(sourceId, it.id), it) }
            .map { toSong(account, sourceId, it) }
    }

    private fun remember(key: String, row: SubsonicSong) {
        if (rows.size > REMEMBERED_ROWS) rows.clear()
        rows[key] = row
    }

    private fun toSong(account: Account, sourceId: String, row: SubsonicSong): Song {
        val cover = row.coverArt.ifBlank { row.id }
        return Song(
            videoId = trackKey(sourceId, row.id),
            title = row.title,
            artist = row.byline,
            albumId = row.albumId.takeIf(String::isNotBlank),
            albumName = row.album.ifBlank { null },
            // Signed, and stable for the session: see [signatures].
            thumbnailUrl = "${account.server}/rest/getCoverArt?${signedQuery(account)}" +
                "&id=${encode(cover)}&size=$COVER_PX",
            durationText = row.duration.takeIf { it > 0 }?.let { seconds ->
                "${seconds / 60}:${"%02d".format(Locale.ROOT, seconds % 60)}"
            },
            sourceQuality = if (row.isLossless) DesktopModuleSource.LOSSLESS else null,
            isExplicit = row.explicitStatus.equals("explicit", ignoreCase = true),
        )
    }

    // ── Wire ─────────────────────────────────────────────────────────────

    /**
     * The account a config describes, or null while it is still missing a third of itself.
     *
     * Internal rather than private so a test can take the account straight from a config and check
     * that forgetting the config clears the signature belonging to that account.
     */
    internal fun accountOf(config: DesktopSourceConfig): Account? {
        if (!config.isComplete) return null
        return Account(normalizeServer(config.baseUrl), config.username.trim(), config.password)
    }

    /**
     * The query every request to [account] carries: its signature, plus the version handshake.
     *
     * Internal rather than private so a test can read the token and the salt back off the query and
     * check they belong to each other — a signature made with one salt and sent with another is the
     * Subsonic bug that never shows itself until a server says no.
     */
    internal fun signedQuery(account: Account): String = signatures.getOrPut(account.key()) {
        val salt = UUID.randomUUID().toString().replace("-", "").take(16)
        listOf(
            "u=" + encode(account.username),
            "t=" + encode(token(account.password, salt)),
            "s=" + encode(salt),
            "v=$API_VERSION",
            "c=$CLIENT_NAME",
            "f=json",
        ).joinToString("&")
    }

    /** Which signature is whose — the server and the account, never the password. */
    private fun Account.key(): String = "$server|$username"

    private fun Account.dropSignature() {
        signatures.remove(key())
    }

    private suspend fun ask(
        account: Account,
        operation: String,
        params: List<Pair<String, String>>,
    ): JsonObject {
        val path = "${account.server}/rest/$operation"
        val extra = params.joinToString(separator = "") { (key, value) -> "&$key=${encode(value)}" }
        // Twice at most. A server that aged its token out refuses it the way it refuses a wrong
        // password, so one re-sign settles which of the two this is; a genuinely wrong password is
        // not worth a third ask.
        var ressigned = false
        while (true) {
            val envelope = fetch("$path?${signedQuery(account)}$extra")
            if (envelope["status"].text() == "ok") return envelope
            val error = envelope["error"] as? JsonObject
            val code = (error?.get("code") as? JsonPrimitive)?.intOrNull
            if (!ressigned && code != null && code in REFUSALS) {
                ressigned = true
                account.dropSignature()
                continue
            }
            throw DesktopSubsonicUnavailable(
                error?.get("message").text().ifBlank { "The server would not answer \"$operation\"" },
            )
        }
    }

    /** Fetches, and answers with the `subsonic-response` the server sent. */
    private suspend fun fetch(url: String): JsonObject {
        val text = runCatching {
            val answer = client.get(url) { header("Accept", "application/json") }
            check(answer.status.value in 200..299) { "HTTP ${answer.status.value}" }
            answer.bodyAsText()
        }.getOrElse { failure ->
            if (failure is CancellationException) throw failure
            // The address rather than the failure's own words: ktor's name the URL it asked, and
            // that URL is signed.
            throw DesktopSubsonicUnavailable("Nothing answered at ${hostOf(url)}")
        }
        return runCatching { json.parseToJsonElement(text).jsonObject["subsonic-response"] as? JsonObject }
            .getOrNull()
            ?: throw DesktopSubsonicUnavailable("That address does not speak the Subsonic API")
    }

    private fun describe(envelope: JsonObject) = Server(
        type = envelope["type"].text(),
        version = envelope["serverVersion"].text().ifBlank { envelope["version"].text() },
    )

    private fun JsonElement?.text(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** The `host:port` of a URL this app built, for a message that must not carry the query. */
    private fun hostOf(url: String): String =
        url.substringAfter("://", "").substringBefore('/').substringBefore('?').ifBlank { "that address" }
}
