/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.megalobiz

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import org.jsoup.Jsoup
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * megalobiz.com — community-made, line-synced LRC. There is no API: the site's
 * search page is read for the download link and the LRC text is then lifted out
 * of the linked page. Because a community search can rank a different recording
 * first, the candidate link is matched on title (and on artist when the anchor
 * names one) before anything is fetched.
 *
 * Ported from BitChord (GPL-3.0, the BitChord authors) and adapted to Ariya's
 * `Result<String>` contract; the LRC body is returned as-is for the player's own
 * LRC pass.
 */
object Megalobiz {
    private const val BASE = "https://www.megalobiz.com"
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val client by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 12_000
                connectTimeoutMillis = 6_000
                socketTimeoutMillis = 12_000
            }
            engine {
                config {
                    connectTimeout(6, TimeUnit.SECONDS)
                    readTimeout(12, TimeUnit.SECONDS)
                }
            }
            expectSuccess = false
        }
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
    ): Result<String> = runCatching {
        val query = "$artist $title".trim()
        if (query.isBlank()) throw IllegalStateException("Nothing to search for")

        val search = fetch("$BASE/searchall", mapOf("qry" to query))
        val searchBody = search.bodyAsText()
        if (search.status.value !in 200..299 || searchBody.isBlank()) {
            throw IllegalStateException("Megalobiz search returned HTTP ${search.status.value}")
        }

        val link =
            pickLink(searchLinks(searchBody), title, artist)
                ?: throw IllegalStateException("No matching Megalobiz result")

        val page = fetch(BASE + link.path)
        val pageBody = page.bodyAsText()
        if (page.status.value !in 200..299 || pageBody.isBlank()) {
            throw IllegalStateException("Megalobiz page returned HTTP ${page.status.value}")
        }

        extractLrc(pageBody)
            .takeIf { it.isNotBlank() && hasLyrics(it) }
            ?: throw IllegalStateException("Megalobiz page had no LRC text")
    }

    /**
     * The search-result links, as (download path, anchor text) pairs. Only the
     * LRC-maker download links can carry the lyrics file, so everything else on
     * the page is ignored.
     */
    internal fun searchLinks(html: String): List<MegalobizSearchLink> =
        LINK_HREF.findAll(html)
            .map { match ->
                MegalobizSearchLink(
                    path = match.groupValues[1],
                    label = Jsoup.parse(match.groupValues[2]).text().trim(),
                )
            }
            .toList()
            .filter { it.path.isNotBlank() }

    /**
     * The search result that names this recording. A link is a candidate when its
     * anchor text or its download-path slug carries the title; among the
     * candidates the one that also names the artist wins, so a cover is not taken
     * for the original. Community pages often credit only the track, so when no
     * candidate names the artist the first one is used.
     */
    internal fun pickLink(
        links: List<MegalobizSearchLink>,
        title: String,
        artist: String,
    ): MegalobizSearchLink? {
        val candidates = links.filter { namesRecording(it, title) }
        return candidates.firstOrNull { namesArtist(it, artist) } ?: candidates.firstOrNull()
    }

    internal fun namesRecording(
        link: MegalobizSearchLink,
        title: String,
    ): Boolean = namesAnyForm(link, title)

    private fun namesArtist(
        link: MegalobizSearchLink,
        artist: String,
    ): Boolean = namesAnyForm(link, artist)

    private fun namesAnyForm(
        link: MegalobizSearchLink,
        value: String,
    ): Boolean {
        val wanted = coreOf(value)
        if (wanted.isBlank()) return false
        return formsOf(link).any { it.contains(wanted) || wanted.contains(it) }
    }

    /**
     * Anchors usually carry the track name, sometimes as "Artist - Title", and
     * sometimes not at all — then the credit lives in the path slug
     * (`/lrc/maker/download/Artist-Title-…`), so all three readings are compared.
     */
    private fun formsOf(link: MegalobizSearchLink): List<String> {
        val label = link.label
        return listOf(label, label.substringBefore(" - ", ""), label.substringAfter(" - ", ""), slugOf(link.path))
            .map(::coreOf)
            .filter { it.length > 1 }
    }

    /** Lifts the LRC out of the details span, turning line breaks into newlines. */
    internal fun extractLrc(pageHtml: String): String {
        val raw =
            LRC_BODY.find(pageHtml)?.groupValues?.get(1)
                ?: return ""
        return raw
            .replace(BR_TAG, "\n")
            .let(::stripTags)
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
    }

    /**
     * A usable body needs a line that actually says something: a metadata tag
     * (`[ti:…]`) or an empty time tag (`[00:01.00]`) is not a lyric.
     */
    internal fun hasLyrics(text: String): Boolean = text.lineSequence().any(::isLyricLine)

    private fun isLyricLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        if (LEADING_TIME_TAG.containsMatchIn(trimmed)) {
            return LEADING_TIME_TAG.replaceFirst(trimmed, "").trim().isNotEmpty()
        }
        return !trimmed.startsWith("[")
    }

    private fun stripTags(html: String): String =
        Jsoup.parseBodyFragment(html).body().wholeText()

    private fun slugOf(path: String): String =
        path.substringAfterLast('/', "").replace('-', ' ').replace('.', ' ')

    /** "Bohemian Rhapsody (Live) - 2011 Remaster" -> "bohemian rhapsody". */
    private fun coreOf(value: String): String =
        normalized(value.replace(BRACKETED, " ").substringBefore(" - "))
            .ifEmpty { normalized(value) }

    private fun normalized(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
            .replace(WHITESPACE, " ")
            .trim()

    private suspend fun fetch(
        url: String,
        params: Map<String, String> = emptyMap(),
    ): HttpResponse =
        client.get(url) {
            header("User-Agent", USER_AGENT)
            header("Accept", "text/html")
            params.forEach { (key, value) -> parameter(key, value) }
        }

    private val BRACKETED = Regex("""[(\[][^)\]]*[)\]]""")
    private val COMBINING_MARKS = Regex("""\p{Mn}+""")
    private val WHITESPACE = Regex("""\s+""")
    private val BR_TAG = Regex("""(?i)<br\s*/?>""")
    private val LEADING_TIME_TAG = Regex("""^(?:\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?])+""")

    /**
     * Anchors are grouped with a tolerant pattern: the href and its inner markup
     * are captured even when attributes are ordered differently than upstream.
     */
    private val LINK_HREF =
        Regex(
            """(?is)<a\b[^>]*?href=["']\s*(/lrc/maker/download/[^"']+?)\s*["'][^>]*>(.*?)</a>""",
        )

    /** The details span holds the pasted LRC, newlines included. */
    private val LRC_BODY =
        Regex(
            """(?is)id=["']lrc_[^"']*_details["'][^>]*>(.*?)</span>""",
        )
}

data class MegalobizSearchLink(
    val path: String,
    val label: String,
)
