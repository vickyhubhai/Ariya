/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original SongCredits logic adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.metadata

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.YouTubeClient
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import timber.log.Timber
import java.util.Locale

data class CreditPerson(
    val name: String,
    val roles: List<String>,
)

data class SongCredits(
    val performers: List<CreditPerson>,
    val composition: List<CreditPerson>,
    val production: List<CreditPerson>,
    val label: String?,
    val copyright: String?,
    val released: String?,
) {
    val isEmpty: Boolean
        get() = performers.isEmpty() && composition.isEmpty() && production.isEmpty()
}

object SongCreditsRepository {
    private const val TAG = "SongCredits"

    private enum class Group {
        PERFORMER,
        COMPOSITION,
        PRODUCTION,
        SKIP,
    }

    private val skipKeywords =
        listOf(
            "publisher",
            "copyright",
            "label",
            "distributor",
            "released",
            "unknown",
            "license",
            "licensor",
        )
    private val compositionKeywords =
        listOf(
            "composer",
            "lyricist",
            "lyrics",
            "writer",
            "songwriter",
            "author",
            "arranger",
            "arrangement",
            "music director",
            "librettist",
            "translator",
            "adapter",
        )
    private val productionKeywords =
        listOf(
            "producer",
            "production",
            "engineer",
            "mixer",
            "mixing",
            "mix ",
            "master",
            "programmer",
            "programming",
            "studio personnel",
            "recording",
            "recorded",
            "editor",
            "editing",
            "a&r",
            "sound design",
            "assistant",
            "vocal tuning",
            "technician",
            "supervisor",
            "director",
        )

    private val genericRoles =
        setOf(
            "associated performer",
            "studio personnel",
            "performer",
            "additional personnel",
        )

    private val roleLineRegex = Regex("""^([^:]{2,120}):\s*(.+)$""")
    private val youtubeVideoIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val nonYouTubePrefixes =
        listOf(
            "local:",
            "radio:",
            "liveradio:",
            "subsonic:",
            "podcast:",
            "audiobook:",
            "jiosaavn:",
            "qobuz:",
            "monochrome:",
            "tidal:",
            "content:",
            "file:",
            "http:",
            "https:",
        )

    private val descriptions =
        object : LinkedHashMap<String, String>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 64
        }

    private val answers =
        object : LinkedHashMap<String, SongCredits?>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SongCredits?>?) = size > 64
        }

    private val lock = Mutex()

    private fun groupOf(role: String): Group {
        val normalized = "${role.lowercase(Locale.ROOT)} "
        return when {
            skipKeywords.any { it in normalized } -> Group.SKIP
            compositionKeywords.any { it in normalized } -> Group.COMPOSITION
            productionKeywords.any { it in normalized } -> Group.PRODUCTION
            else -> Group.PERFORMER
        }
    }

    private fun String.prettyRole(): String =
        when (lowercase(Locale.ROOT)) {
            "composer lyricist" -> "Composer & Lyricist"
            else -> this
        }

    fun parse(description: String): SongCredits? {
        val lines = description.lines().map { it.trim() }
        val provided = lines.indexOfFirst { it.startsWith("Provided to YouTube by", ignoreCase = true) }
        if (provided < 0) return null

        val label =
            lines[provided]
                .substringAfter("Provided to YouTube by", "")
                .trim()
                .trimEnd('.')
                .ifBlank { null }

        val byline =
            lines
                .drop(provided + 1)
                .firstOrNull { it.isNotBlank() }
                ?.takeIf { " · " in it }
                ?.split(" · ")
                ?.drop(1)
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()

        val copyright = lines.firstOrNull { it.startsWith("℗") }
        val released =
            lines
                .firstOrNull { it.startsWith("Released on:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
                ?.ifBlank { null }

        val groups =
            mapOf(
                Group.PERFORMER to LinkedHashMap<String, LinkedHashSet<String>>(),
                Group.COMPOSITION to LinkedHashMap(),
                Group.PRODUCTION to LinkedHashMap(),
            )
        val canonicalNames = HashMap<String, String>()

        fun addCredit(
            group: Group,
            name: String,
            role: String,
        ) {
            val key = name.lowercase(Locale.ROOT)
            val displayName = canonicalNames.getOrPut(key) { name }
            groups[group]?.getOrPut(displayName) { LinkedHashSet() }?.add(role)
        }

        val headIndex =
            maxOf(
                lines.indexOfFirst { it.startsWith("℗") },
                lines.indexOfFirst { it.startsWith("Released on:", ignoreCase = true) },
            ).takeIf { it > provided }
                ?: lines.withIndex().drop(provided + 1).filter { it.value.isNotBlank() }.getOrNull(1)?.index
                ?: return null

        for (line in lines.drop(headIndex + 1)) {
            if (line.startsWith("Auto-generated by YouTube", ignoreCase = true)) break
            val match = roleLineRegex.matchEntire(line) ?: continue
            val name = match.groupValues[2].trim()
            if (name.isEmpty() || name.length > 120 || name.startsWith("http", ignoreCase = true)) continue
            val roles =
                match.groupValues[1]
                    .split(',')
                    .map { it.trim().replace(Regex("\\s{2,}"), " ") }
                    .filter { it.isNotEmpty() }
            for (role in roles) {
                val group = groupOf(role)
                if (group != Group.SKIP) {
                    addCredit(group, name, role.prettyRole())
                }
            }
        }

        val performers = groups.getValue(Group.PERFORMER)
        if (byline.isNotEmpty()) {
            val ordered = LinkedHashMap<String, LinkedHashSet<String>>()
            for (artist in byline) {
                val displayName = canonicalNames[artist.lowercase(Locale.ROOT)] ?: artist
                ordered[displayName] = performers.remove(displayName) ?: linkedSetOf("Artist")
            }
            ordered.putAll(performers)
            performers.clear()
            performers.putAll(ordered)
        }

        fun List<Pair<String, Set<String>>>.toCreditList(): List<CreditPerson> =
            map { (name, roles) ->
                val telling = roles.filter { it.lowercase(Locale.ROOT) !in genericRoles }
                CreditPerson(name = name, roles = telling.ifEmpty { roles.toList() })
            }

        return SongCredits(
            performers = performers.map { it.key to it.value }.toCreditList(),
            composition = groups.getValue(Group.COMPOSITION).map { it.key to it.value }.toCreditList(),
            production = groups.getValue(Group.PRODUCTION).map { it.key to it.value }.toCreditList(),
            label = label,
            copyright = copyright,
            released = released,
        )
    }

    fun rememberDescription(
        videoId: String,
        description: String?,
    ) {
        val text = description?.takeIf { it.isNotBlank() } ?: return
        synchronized(descriptions) {
            descriptions[videoId] = text
        }
    }

    fun peekCached(videoId: String): SongCredits? {
        if (videoId.isBlank()) return null
        return synchronized(answers) { answers[videoId] }
    }

    private fun isNonYouTubeId(videoId: String): Boolean {
        val lower = videoId.trim().lowercase(Locale.ROOT)
        return lower.isEmpty() || nonYouTubePrefixes.any { lower.startsWith(it) }
    }

    private suspend fun resolveYouTubeVideoId(rawId: String): String? {
        if (isNonYouTubeId(rawId)) return null
        val candidate =
            if (SpotifyPlaceholders.isPlaceholder(rawId)) {
                SpotifyPlaceholders.youtubeIdFor(rawId)
            } else {
                rawId
            }
        return candidate.takeIf { youtubeVideoIdRegex.matches(it) }
    }

    private fun extractDescriptionFromJson(element: JsonElement?): String? {
        when (element) {
            is JsonObject -> {
                val attributed =
                    (element["attributedDescription"] as? JsonObject)
                        ?.get("content")
                        ?.let { (it as? JsonPrimitive)?.contentOrNull }
                        ?.takeIf { it.isNotBlank() }
                if (attributed != null) return attributed

                val runsText =
                    (element["description"] as? JsonObject)
                        ?.let { desc ->
                            val simple = (desc["simpleText"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                            simple ?: (desc["runs"] as? JsonArray)
                                ?.mapNotNull { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull }
                                ?.joinToString(separator = "")
                                ?.takeIf { it.isNotBlank() }
                        }
                if (runsText != null && "Provided to YouTube by" in runsText) return runsText

                for (value in element.values) {
                    val found = extractDescriptionFromJson(value)
                    if (found != null) return found
                }
            }

            is JsonArray -> {
                for (item in element) {
                    val found = extractDescriptionFromJson(item)
                    if (found != null) return found
                }
            }

            else -> Unit
        }
        return null
    }

    private suspend fun fetchDescription(resolvedId: String): String? {
        var gotValidResponse = false
        var lastFailure: Throwable? = null

        val mediaInfoResult = YouTube.getMediaInfo(resolvedId)
        mediaInfoResult.fold(
            onSuccess = { info ->
                gotValidResponse = true
                val desc = info.description?.takeIf { it.isNotBlank() }
                if (desc != null) return desc
            },
            onFailure = { error ->
                if (error is CancellationException) throw error
                lastFailure = error
                Timber.tag(TAG).d(error, "getMediaInfo failed for %s; falling back", resolvedId)
            },
        )

        val nextJsonResult = YouTube.webNextJson(resolvedId)
        nextJsonResult.fold(
            onSuccess = { json ->
                gotValidResponse = true
                val desc = extractDescriptionFromJson(json)?.takeIf { it.isNotBlank() }
                if (desc != null) return desc
            },
            onFailure = { error ->
                if (error is CancellationException) throw error
                lastFailure = error
                Timber.tag(TAG).d(error, "webNextJson failed for %s; falling back to player", resolvedId)
            },
        )

        for (client in listOf(YouTubeClient.ANDROID_VR_1_61_48, YouTubeClient.IOS)) {
            val playerResult =
                YouTube.player(
                    videoId = resolvedId,
                    client = client,
                    setLogin = false,
                )
            playerResult.fold(
                onSuccess = { response ->
                    val details = response.videoDetails
                    if (details != null) {
                        gotValidResponse = true
                    }
                    val desc = details?.shortDescription?.takeIf { it.isNotBlank() }
                    if (desc != null) return desc
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    lastFailure = error
                    Timber.tag(TAG).d(error, "player(%s) failed for %s", client.clientName, resolvedId)
                },
            )
        }

        if (!gotValidResponse && lastFailure != null) {
            Timber.tag(TAG).w(lastFailure, "Failed to fetch credits description for %s", resolvedId)
            throw lastFailure!!
        }
        return null
    }

    suspend fun lookup(
        videoId: String,
        preloadedDescription: String? = null,
        forceRefresh: Boolean = false,
    ): SongCredits? {
        if (videoId.isBlank() || isNonYouTubeId(videoId)) return null

        val resolvedId = resolveYouTubeVideoId(videoId) ?: return null

        return lock.withLock {
            if (forceRefresh) {
                synchronized(answers) {
                    answers.remove(videoId)
                    answers.remove(resolvedId)
                }
                synchronized(descriptions) {
                    descriptions.remove(videoId)
                    descriptions.remove(resolvedId)
                }
            }

            if (!forceRefresh && !preloadedDescription.isNullOrBlank()) {
                rememberDescription(resolvedId, preloadedDescription)
                val parsed = parse(preloadedDescription)
                synchronized(answers) {
                    answers[videoId] = parsed
                    answers[resolvedId] = parsed
                }
                return@withLock parsed
            }

            if (!forceRefresh) {
                synchronized(answers) {
                    if (answers.containsKey(videoId)) return@withLock answers[videoId]
                    if (answers.containsKey(resolvedId)) return@withLock answers[resolvedId]
                }
            }

            val cachedDesc =
                if (forceRefresh) {
                    null
                } else {
                    synchronized(descriptions) { descriptions[resolvedId] ?: descriptions[videoId] }
                }

            val resolvedDesc =
                cachedDesc ?: fetchDescription(resolvedId)?.also { desc ->
                    rememberDescription(resolvedId, desc)
                }

            val parsed = resolvedDesc?.let(::parse)
            synchronized(answers) {
                answers[videoId] = parsed
                answers[resolvedId] = parsed
            }
            parsed
        }
    }
}
