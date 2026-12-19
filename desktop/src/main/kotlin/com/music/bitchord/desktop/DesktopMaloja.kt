package com.music.bitchord.desktop

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Maloja: the scrobbling server the listener runs themselves.
 *
 * Ported from Sonora's `crates/music/src/scrobble/maloja.rs`, which is the same three calls this
 * needs — `/test` to ask whether a key is the right one, `/serverinfo` to find out what the instance
 * calls itself, and `/newscrobble` to hand it a finished listen. Maloja has no now-playing concept,
 * so nothing here is sent when a track merely starts: a listen arrives only once it has been earned,
 * one request each, as Sonora does it.
 *
 * The API path is fixed rather than configurable. Every Maloja server hangs its native API at
 * `/apis/mlj_1` under whatever root it is mounted on, so the only thing the listener types is where
 * the server is.
 */
internal object DesktopMaloja {

    private const val API = "/apis/mlj_1"

    private val json = Json { ignoreUnknownKeys = true }

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }

    /**
     * A server whose key was accepted: the address to submit to, the key to submit with, and the
     * name to show in the settings row for it.
     *
     * [name] is what the instance calls itself, which reads better beside a toggle than a hostname
     * does, and falls back to the hostname when the instance says nothing.
     */
    internal data class Account(val server: String, val key: String, val name: String)

    /**
     * Turns typed-in text into an account the app is willing to submit with, or says why not.
     *
     * The key is checked against the server before anything is kept, because a key that was
     * mistyped and a server that is down both look like a working setup until the first listen goes
     * missing — Maloja answers `/test` for a bad key, so there is no reason to make the listener
     * find out that way.
     */
    suspend fun link(server: String, key: String): Result<Account> = runCatching {
        val root = normalizeServer(server)
        val token = key.trim()
        require(root.isNotBlank() && token.isNotBlank()) {
            "Maloja needs a server address and one of its API keys"
        }
        val answer = client.get("$root$API/test") { parameter("key", token) }
        check(answer.status.value in 200..299) {
            "That server would not accept the key (HTTP ${answer.status.value})"
        }
        Account(server = root, key = token, name = askName(root) ?: hostOf(root))
    }

    /**
     * Hands the server one finished listen.
     *
     * Maloja answers a refused scrobble with a 200 and a `status` of its own, so the status line is
     * what decides whether the listen landed — the HTTP code alone would call a refusal a success.
     */
    suspend fun scrobble(
        account: Account,
        artist: String,
        title: String,
        album: String?,
        lengthSeconds: Long,
        timeSeconds: Long,
    ): Result<Unit> = runCatching {
        val body = scrobbleBody(account.key, artist, title, album, lengthSeconds, timeSeconds)
        val answer = client.post("${account.server}$API/newscrobble") {
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        val text = answer.bodyAsText()
        check(answer.status.value in 200..299) { "Maloja returned HTTP ${answer.status.value}" }
        val status = statusOf(text)
        check(status == "success" || status == "ok") {
            "Maloja refused the listen: ${refusalOf(text) ?: status ?: "no answer"}"
        }
    }

    /**
     * What one listen looks like to Maloja, spelled out separately so it can be checked without a
     * server to check it against.
     *
     * `artists` is an array even for one artist, because that is what the endpoint takes. An album
     * the provider left empty is dropped rather than sent as an empty string, which is a different
     * answer from not knowing one.
     */
    internal fun scrobbleBody(
        key: String,
        artist: String,
        title: String,
        album: String?,
        lengthSeconds: Long,
        timeSeconds: Long,
    ): JsonObject = buildJsonObject {
        put("key", key)
        putJsonArray("artists") { add(artist) }
        put("title", title)
        album?.takeIf(String::isNotBlank)?.let { put("album", it) }
        put("length", lengthSeconds)
        put("time", timeSeconds)
    }

    /**
     * The address as it should be stored: trimmed, without a trailing slash, and with a scheme
     * added when the listener left it out.
     *
     * A typed-in address is usually a hostname, and a hostname with no scheme is not a URL —
     * assuming https is what makes the difference between pasting `music.example.com` and having to
     * know that a URL needs a `://` in it.
     */
    internal fun normalizeServer(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        return if (trimmed.isEmpty() || "://" in trimmed) trimmed else "https://$trimmed"
    }

    /** The part of an address worth showing when the instance itself says nothing. */
    internal fun hostOf(url: String): String =
        url.substringAfter("://", url).substringBefore('/').ifBlank { url }

    private suspend fun askName(root: String): String? = runCatching {
        json.parseToJsonElement(client.get("$root$API/serverinfo").bodyAsText())
            .jsonObject["name"]?.jsonPrimitive?.contentOrNull
            ?.takeIf(String::isNotBlank)
    }.getOrNull()

    private fun statusOf(text: String): String? = parse(text)?.get("status")?.jsonPrimitive?.contentOrNull

    private fun refusalOf(text: String): String? =
        parse(text)?.get("error")?.jsonObject?.get("desc")?.jsonPrimitive?.contentOrNull

    private fun parse(text: String): JsonObject? = runCatching {
        json.parseToJsonElement(text).jsonObject
    }.getOrNull()
}
