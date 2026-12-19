/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by Ac Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.genius

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jsoup.Jsoup
import org.jsoup.nodes.TextNode
import java.text.Normalizer
import java.util.Locale

/**
 * Genius plain-text lyrics, used as a last resort when no time-synced source
 * has the track. Genius has no public timestamp API; the page is read with the
 * same plain user agent BitChord found works through Cloudflare.
 *
 * Ported from BitChord (GPL-3.0, the BitChord authors) and narrowed to Ariya's
 * `Result<String>` lyrics contract.
 */
object Genius {
    private const val BASE = "https://genius.com"
    private const val USER_AGENT = "Ariya"

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                requestTimeoutMillis = 12_000
                connectTimeoutMillis = 6_000
                socketTimeoutMillis = 12_000
            }
            expectSuccess = false
        }
    }

    suspend fun getLyrics(
        title: String,
        artist: String,
    ): Result<String> = runCatching {
        val query = cleanQuery("$artist $title")
        val search = client.get("$BASE/api/search/multi") {
            parameter("q", query)
        }
        if (search.status.value !in 200..299) {
            throw IllegalStateException("Genius search returned HTTP ${search.status.value}")
        }
        val url = bestUrl(search.bodyAsText(), title, artist)
            ?: throw IllegalStateException("No matching Genius result")
        val page = client.get(url)
        if (page.status.value !in 200..299) {
            throw IllegalStateException("Genius page returned HTTP ${page.status.value}")
        }
        parseHtml(page.bodyAsText()) ?: throw IllegalStateException("Genius page had no lyrics")
    }

    /** The song page that best names this recording, or null if none is close. */
    internal fun bestUrl(
        rawJson: String,
        title: String,
        artist: String,
    ): String? {
        val root = runCatching { json.decodeFromString<SearchResponse>(rawJson) }.getOrNull()
        val results =
            root?.response?.sections
                ?.firstOrNull { it.type == "song" }
                ?.hits
                ?.mapNotNull { it.result }
                .orEmpty()
        val wantedTitle = coreTitle(title)
        val wantedArtist = normalized(artist)
        if (wantedTitle.isBlank()) return null

        return results
            .mapNotNull { result ->
                val candidateTitle = coreTitle(result.title)
                val candidateArtist = normalized(result.artistNames)
                if (candidateTitle.isBlank()) return@mapNotNull null

                val titleExact = candidateTitle == wantedTitle
                val titleMatches =
                    titleExact || candidateTitle.contains(wantedTitle) || wantedTitle.contains(candidateTitle)
                if (!titleMatches) return@mapNotNull null

                val artistMatches =
                    wantedArtist.isBlank() ||
                        candidateArtist.contains(wantedArtist) ||
                        wantedArtist.contains(candidateArtist) ||
                        wantedArtist.split(' ').any { it.isNotBlank() && it in candidateArtist.split(' ') }
                // A title match alone is not enough when we know who should be
                // credited: "Dracula" by someone else must not shadow the real
                // recording. Only a blank wanted artist falls back to title.
                if (!artistMatches && wantedArtist.isNotBlank()) return@mapNotNull null

                var score = if (titleExact) 50 else 25
                if (artistMatches) score += if (candidateArtist == wantedArtist) 40 else 20 else score += 5

                val path = result.path.lowercase(Locale.ROOT)
                if (path.contains("translation") || path.contains("tlumaczenie") || path.contains("traducao")) {
                    score -= 40
                }
                if (path.contains("instrumental") && !wantedTitle.contains("instrumental")) score -= 40
                if (path.contains("tracklist") || path.contains("album-art")) score -= 50
                if (score <= 0) return@mapNotNull null

                result.url.takeIf { it.startsWith("$BASE/") }?.let { it to score }
            }
            .maxByOrNull { it.second }
            ?.first
    }

    /**
     * Reads the lyric containers and keeps stanza breaks and `[Section]` headers.
     * Jsoup turns `<br>` into text nodes first so `wholeText()` does not join lines.
     */
    internal fun parseHtml(html: String): String? {
        val doc = Jsoup.parse(html)
        var containers = doc.select("div[data-lyrics-container=true]")
        if (containers.isEmpty()) containers = doc.select("div.lyrics")
        if (containers.isEmpty()) return null

        val builder = StringBuilder()
        for (container in containers) {
            container
                .select(
                    "[data-exclude-from-selection=true], .LyricsHeader__Container, " +
                        ".SongBioPreview__Container, .InreadAd__Container, button, script, style",
                ).remove()
            container.select("br").forEach { it.replaceWith(TextNode("\n")) }
            container.select("p").forEach { it.prepend("\n") }
            val text = container.wholeText()
            if (text.isNotBlank()) builder.append(text).append('\n')
        }

        return stripArtifacts(builder.toString()).takeIf { it.isNotBlank() }
    }

    internal fun stripArtifacts(raw: String): String =
        raw
            .replace('\u00A0', ' ')
            .replace('\u200B', ' ')
            .replace('\uFEFF', ' ')
            .replace(YOU_MIGHT_ALSO_LIKE, "")
            .replace(TRAILING_EMBED, "")
            .lines()
            .joinToString("\n") { it.trim() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

    private fun cleanQuery(value: String): String =
        value
            .replace(NOISE, " ")
            .replace(PRODUCER_TAGS, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun coreTitle(value: String): String =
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

    private val BRACKETED = Regex("""[(\[][^)\]]*[)\]]""")
    private val COMBINING_MARKS = Regex("""\p{Mn}+""")
    private val WHITESPACE = Regex("""\s+""")
    private val YOU_MIGHT_ALSO_LIKE = Regex("""\d*You might also like""", RegexOption.IGNORE_CASE)
    private val TRAILING_EMBED = Regex("""\d*Embed\s*$""", RegexOption.IGNORE_CASE)
    private val PRODUCER_TAGS = Regex("""(?i)\b(?:prod(?:uced)?\.?(?:\s+by)?)\s+.*$""")
    private val NOISE =
        Regex(
            """\s*[(\[]\s*(?:from|feat\.?|ft\.?|featuring|with|prod\.?|produced by|official|lyrical|video|audio|remix|music video|visualizer|mv|hd|4k|hq|full song)[^)\]]*[)\]]|""" +
                """\s*\b(?:official\s+(?:music\s+)?(?:video|audio)|lyrical(?:\s+video)?|full\s+song|4k\s+video|hd\s+video|music\s+video)\b""",
            RegexOption.IGNORE_CASE,
        )

    @Serializable
    private data class SearchResponse(
        val response: SearchBody? = null,
    )

    @Serializable
    private data class SearchBody(
        val sections: List<Section> = emptyList(),
    )

    @Serializable
    private data class Section(
        val type: String = "",
        val hits: List<Hit> = emptyList(),
    )

    @Serializable
    private data class Hit(
        val result: GeniusResult? = null,
    )

    @Serializable
    private data class GeniusResult(
        val title: String = "",
        @SerialName("artist_names") val artistNames: String = "",
        val url: String = "",
        val path: String = "",
    )
}
