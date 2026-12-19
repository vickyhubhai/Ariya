/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original SongComments logic adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.metadata

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import moe.rukamori.archivetune.innertube.YouTube
import timber.log.Timber

object SongCommentsRepository {
    private const val TAG = "SongComments"
    private const val MAX_CACHE_ENTRIES = 6

    data class Comment(
        val id: String,
        val author: String,
        val avatarUrl: String?,
        val text: String,
        val published: String?,
        val likes: String?,
        val repliesCount: String?,
        val byCreator: Boolean,
        val repliesToken: String?,
        val isReply: Boolean = false,
    )

    data class CommentsPage(
        val comments: List<Comment>,
        val nextToken: String?,
    )

    data class Thread(
        val videoId: String,
        val firstToken: String?,
        val turnedOff: Boolean,
        val fromVideo: Boolean,
    )

    data class CachedThreadState(
        val thread: Thread,
        val comments: List<Comment>,
        val nextToken: String?,
    )

    private val sessionCache =
        object : LinkedHashMap<String, CachedThreadState>(MAX_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedThreadState>?) =
                size > MAX_CACHE_ENTRIES
        }

    fun getCached(videoId: String): CachedThreadState? = synchronized(sessionCache) { sessionCache[videoId] }

    fun putCached(
        videoId: String,
        state: CachedThreadState,
    ) {
        synchronized(sessionCache) {
            sessionCache[videoId] = state
        }
    }

    suspend fun open(videoId: String): Thread? {
        if (videoId.isBlank() || videoId.startsWith("local:") || videoId.startsWith("radio:")) {
            return Thread(videoId = videoId, firstToken = null, turnedOff = true, fromVideo = false)
        }
        val own =
            try {
                val root = YouTube.webNextJson(videoId).getOrThrow()
                parseSection(root, videoId, fromVideo = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Timber.tag(TAG).w(e, "Comments failed for %s", videoId)
                return null
            }

        if (own.firstToken != null) return own

        val counterpartVideoId =
            try {
                val remixRoot = YouTube.remixNextJson(videoId).getOrNull() ?: return own
                parseCounterpartVideoId(remixRoot, videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }?.takeIf { it != videoId } ?: return own

        val fallbackThread =
            try {
                val videoRoot = YouTube.webNextJson(counterpartVideoId).getOrNull() ?: return own
                parseSection(videoRoot, counterpartVideoId, fromVideo = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                return own
            }

        return if (fallbackThread.firstToken != null) fallbackThread else own
    }

    suspend fun fetchPage(token: String): CommentsPage? =
        try {
            val root = YouTube.webContinuationJson(token).getOrThrow()
            parsePage(root)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Timber.tag(TAG).w(e, "Comment continuation failed")
            null
        }

    internal fun parseSection(
        root: JsonObject,
        videoId: String,
        fromVideo: Boolean,
    ): Thread {
        val sec =
            findFirst(root) { obj ->
                (obj["itemSectionRenderer"] as? JsonObject)?.str("sectionIdentifier") == "comment-item-section"
            }?.get("itemSectionRenderer") as? JsonObject

        val turnedOff = sec != null && collectTexts(sec).any { it.contains("turned off", ignoreCase = true) }
        val token =
            sec?.let { section ->
                findFirst(section) { it["continuationCommand"] is JsonObject }?.str("continuationCommand", "token")
            }
        return Thread(
            videoId = videoId,
            firstToken = if (turnedOff) null else token,
            turnedOff = turnedOff || sec == null,
            fromVideo = fromVideo,
        )
    }

    internal fun parseCounterpartVideoId(
        root: JsonObject,
        videoId: String,
    ): String? {
        var found: String? = null
        findFirst(root) { obj ->
            val wrapper = obj["playlistPanelVideoWrapperRenderer"] as? JsonObject ?: return@findFirst false
            val primary = wrapper.str("primaryRenderer", "playlistPanelVideoRenderer", "videoId")
            val other =
                (wrapper["counterpart"] as? JsonArray)?.firstNotNullOfOrNull { item ->
                    (item as? JsonObject)?.str("counterpartRenderer", "playlistPanelVideoRenderer", "videoId")
                }
            if (primary == videoId && other != null) {
                found = other
                true
            } else {
                false
            }
        }
        return found
    }

    internal fun parsePage(root: JsonObject): CommentsPage {
        val keyedComments = parseEntityComments(root)
        val endpoints = root["onResponseReceivedEndpoints"] as? JsonArray ?: JsonArray(emptyList())
        val items =
            endpoints.flatMap { element ->
                val obj = element as? JsonObject ?: return@flatMap emptyList()
                val cmd =
                    (obj["reloadContinuationItemsCommand"] ?: obj["appendContinuationItemsAction"]) as? JsonObject
                        ?: return@flatMap emptyList()
                if (cmd.str("slot") == "RELOAD_CONTINUATION_SLOT_HEADER") return@flatMap emptyList()
                (cmd["continuationItems"] as? JsonArray).orEmpty()
            }

        val ordered =
            items
                .mapNotNull { item ->
                    val obj = item as? JsonObject ?: return@mapNotNull null
                    val vm =
                        findFirst(obj) { it["commentKey"] is JsonPrimitive && it["toolbarStateKey"] is JsonPrimitive }
                            ?: return@mapNotNull null
                    val base = vm.str("commentKey")?.let { keyedComments[it] } ?: return@mapNotNull null
                    val repliesElement = (obj["commentThreadRenderer"] as? JsonObject)?.get("replies")
                    val repliesToken =
                        repliesElement
                            ?.let { findFirst(it) { r -> r["continuationCommand"] is JsonObject }?.str("continuationCommand", "token") }
                            ?.takeIf { base.repliesCount != null }
                    base.copy(repliesToken = repliesToken)
                }.ifEmpty { keyedComments.values.toList() }

        val nextToken =
            items.lastOrNull()?.let { last ->
                val continuationObj = (last as? JsonObject)?.get("continuationItemRenderer") as? JsonObject ?: return@let null
                findFirst(continuationObj) { it["continuationCommand"] is JsonObject }?.str("continuationCommand", "token")
            }

        return CommentsPage(comments = ordered, nextToken = nextToken)
    }

    private fun parseEntityComments(root: JsonObject): Map<String, Comment> {
        val mutations = root.arr("frameworkUpdates", "entityBatchUpdate", "mutations")
        return mutations
            .mapNotNull { mutation ->
                val obj = mutation as? JsonObject ?: return@mapNotNull null
                val key = obj.str("entityKey") ?: return@mapNotNull null
                val payload = (obj["payload"] as? JsonObject)?.get("commentEntityPayload") as? JsonObject ?: return@mapNotNull null
                parseCommentPayload(payload)?.let { key to it }
            }.toMap()
    }

    private fun parseCommentPayload(payload: JsonObject): Comment? {
        val text = payload.str("properties", "content", "content") ?: return null
        val id = payload.str("properties", "commentId") ?: payload.str("key") ?: return null
        return Comment(
            id = id,
            author = payload.str("author", "displayName").orEmpty(),
            avatarUrl = payload.str("author", "avatarThumbnailUrl"),
            text = text,
            published = payload.str("properties", "publishedTime"),
            likes = payload.str("toolbar", "likeCountNotliked")?.trim()?.takeIf { it.isNotEmpty() && it != "0" },
            repliesCount = payload.str("toolbar", "replyCount")?.trim()?.takeIf { it.isNotEmpty() && it != "0" },
            byCreator = payload.str("author", "isCreator") == "true",
            repliesToken = null,
            isReply = (payload.str("properties", "replyLevel")?.toIntOrNull() ?: 0) > 0,
        )
    }

    private fun JsonObject.at(vararg path: String): JsonElement? {
        var cur: JsonElement? = this
        for (key in path) {
            cur =
                when (cur) {
                    is JsonObject -> cur[key]
                    is JsonArray -> key.toIntOrNull()?.let { cur.getOrNull(it) }
                    else -> null
                }
        }
        return cur
    }

    private fun JsonObject.str(vararg path: String): String? = (at(*path) as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.arr(vararg path: String): JsonArray = at(*path) as? JsonArray ?: JsonArray(emptyList())

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

    private fun findFirst(
        element: JsonElement,
        match: (JsonObject) -> Boolean,
    ): JsonObject? =
        when (element) {
            is JsonObject -> if (match(element)) element else element.values.firstNotNullOfOrNull { findFirst(it, match) }
            is JsonArray -> element.firstNotNullOfOrNull { findFirst(it, match) }
            else -> null
        }

    private fun collectTexts(element: JsonElement): List<String> =
        when (element) {
            is JsonObject ->
                element.entries.flatMap { (k, v) ->
                    if (k == "text" && v is JsonPrimitive) {
                        listOfNotNull(v.contentOrNull)
                    } else {
                        collectTexts(v)
                    }
                }
            is JsonArray -> element.flatMap(::collectTexts)
            else -> emptyList()
        }
}
