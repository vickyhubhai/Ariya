/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Smart playlists adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.library

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.Random
import java.util.TimeZone

/** A song as the smart playlist engine needs it. */
@Serializable
data class SmartPlaylistSong(
    val id: String,
    val title: String,
    val artist: String,
    val albumId: String? = null,
    val albumName: String? = null,
    val thumbnailUrl: String? = null,
    val durationSec: Int = -1,
    val explicit: Boolean = false,
)

/** One play of a song, newest first when kept like the history is. */
data class SmartPlaylistPlay(
    val song: SmartPlaylistSong,
    val playedAtMs: Long,
)

/** Everything a smart playlist is worked out from, all on this device. */
data class SmartPlaylistFacts(
    val history: List<SmartPlaylistPlay> = emptyList(),
    val liked: List<SmartPlaylistSong> = emptyList(),
    val downloaded: List<SmartPlaylistSong> = emptyList(),
    val losslessIds: Set<String> = emptySet(),
    val playlistSongs: List<SmartPlaylistSong> = emptyList(),
)

/** Where a smart playlist's songs come from before its rules narrow them down. */
@Serializable
enum class SmartSource {
    /** Songs played, liked, downloaded or in a playlist made on this device. */
    EVERYTHING,
    HISTORY,
    LIKED,
    DOWNLOADS,
}

@Serializable
enum class SmartSort {
    MOST_PLAYED,
    RECENTLY_PLAYED,

    /** Longest since last played first; never played before any of them. */
    LONGEST_UNPLAYED,

    /** Songs that came to this device most recently first. */
    NEWEST,
    TITLE,
    ARTIST,

    /** A new order every day, kept for the whole day. */
    SHUFFLE,
}

/** Whether a song has to meet every rule of a smart playlist, or any one of them. */
@Serializable
enum class SmartMatch { ALL, ANY }

/** One thing a smart playlist asks of a song. */
@Serializable
sealed interface SmartRule {
    /** Played at least [atLeast] times: within the last [withinDays] days, or ever when that is null. */
    @Serializable
    @SerialName("plays")
    data class Plays(
        val atLeast: Int = 1,
        val withinDays: Int? = null,
    ) : SmartRule

    /** Not played at all for [days] days (songs never played count as not played). */
    @Serializable
    @SerialName("not_played")
    data class NotPlayedFor(val days: Int) : SmartRule

    /** First played or downloaded within the last [days] days. */
    @Serializable
    @SerialName("new")
    data class NewWithin(val days: Int) : SmartRule

    @Serializable
    @SerialName("liked")
    data object Liked : SmartRule

    /** A finished download. */
    @Serializable
    @SerialName("downloaded")
    data object Downloaded : SmartRule

    /** Downloaded from a lossless source. */
    @Serializable
    @SerialName("lossless")
    data object Lossless : SmartRule

    /** The artist contains [name], ignoring case and accents. */
    @Serializable
    @SerialName("artist")
    data class Artist(val name: String) : SmartRule
}

/**
 * What a smart playlist holds: the songs [from] a source that meet [conditions]
 * (all of them, or any one, as [match] says; with none, every song from the
 * source), in [sort] order, at most [limit] of them.
 */
@Serializable
data class SmartRules(
    val from: SmartSource = SmartSource.EVERYTHING,
    val match: SmartMatch = SmartMatch.ALL,
    val conditions: List<SmartRule> = emptyList(),
    val sort: SmartSort = SmartSort.MOST_PLAYED,
    val limit: Int? = 50,
) {
    /**
     * Rules no song can meet, whatever is played: every rule must hold, and one
     * asks for plays within some days while another asks for none over as many
     * days or more.
     */
    val contradictory: Boolean
        get() =
            match == SmartMatch.ALL &&
                conditions.any { plays ->
                    plays is SmartRule.Plays && plays.withinDays != null &&
                        conditions.any { notPlayed ->
                            notPlayed is SmartRule.NotPlayedFor && notPlayed.days >= plays.withinDays
                        }
                }
}

@Serializable
data class SmartPlaylist(
    val id: String,
    val name: String,
    val rules: SmartRules = SmartRules(),
    val createdAt: Long = System.currentTimeMillis(),
)

data class SmartPlaylistPreset(
    val id: String,
    val name: String,
    val rules: SmartRules,
)

/**
 * Smart playlists: lists that fill themselves from the rules they were given,
 * worked out on this device from its history, likes and downloads every time
 * they are shown, so they change as the listening does.
 */
object SmartPlaylists {
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Ready-made rules to start from, with the name each is offered under. */
    val presets: List<SmartPlaylistPreset> =
        listOf(
            SmartPlaylistPreset(
                id = "on_repeat",
                name = "On repeat",
                rules =
                    SmartRules(
                        from = SmartSource.HISTORY,
                        conditions = listOf(SmartRule.Plays(3, 30)),
                        sort = SmartSort.MOST_PLAYED,
                        limit = 50,
                    ),
            ),
            SmartPlaylistPreset(
                id = "forgotten_favourites",
                name = "Forgotten favourites",
                rules =
                    SmartRules(
                        from = SmartSource.LIKED,
                        conditions = listOf(SmartRule.NotPlayedFor(90)),
                        sort = SmartSort.LONGEST_UNPLAYED,
                        limit = 50,
                    ),
            ),
            SmartPlaylistPreset(
                id = "new_to_you",
                name = "New to you",
                rules =
                    SmartRules(
                        from = SmartSource.HISTORY,
                        conditions = listOf(SmartRule.NewWithin(30)),
                        sort = SmartSort.NEWEST,
                        limit = 100,
                    ),
            ),
            SmartPlaylistPreset(
                id = "all_time_top",
                name = "All-time top 100",
                rules =
                    SmartRules(
                        from = SmartSource.HISTORY,
                        sort = SmartSort.MOST_PLAYED,
                        limit = 100,
                    ),
            ),
            SmartPlaylistPreset(
                id = "lossless_on_device",
                name = "Lossless on this device",
                rules =
                    SmartRules(
                        from = SmartSource.DOWNLOADS,
                        conditions = listOf(SmartRule.Lossless),
                        sort = SmartSort.ARTIST,
                        limit = null,
                    ),
            ),
            SmartPlaylistPreset(
                id = "liked_this_week",
                name = "Liked this week",
                rules =
                    SmartRules(
                        from = SmartSource.LIKED,
                        conditions = listOf(SmartRule.Plays(1, 7)),
                        sort = SmartSort.RECENTLY_PLAYED,
                        limit = 50,
                    ),
            ),
        )

    /** The artists this device knows, most played first, for picking one in a rule. */
    fun artists(
        facts: SmartPlaylistFacts,
        max: Int = 40,
    ): List<String> {
        val count = LinkedHashMap<String, Int>()
        fun add(
            line: String,
            weight: Int,
        ) = line.split(", ", " & ", " x ", " feat. ", " ft. ").map { it.trim() }.filter { it.isNotEmpty() }
            .forEach { count[it] = (count[it] ?: 0) + weight }
        facts.history.forEach { add(it.song.artist, 2) }
        facts.liked.forEach { add(it.artist, 1) }
        facts.downloaded.forEach { add(it.artist, 1) }
        return count.entries.sortedByDescending { it.value }.take(max).map { it.key }
    }

    private class Known(
        val ref: SmartPlaylistSong,
    ) {
        /** When it was played, newest first (as the history is kept). */
        val played = ArrayList<Long>(2)
        var lastPlayed = 0L
        var firstSeen = Long.MAX_VALUE

        /** How many times it was played since [since]; ever when that is null. */
        fun playsSince(since: Long?): Int = if (since == null) played.size else played.count { it >= since }
    }

    // Only the accents Latin, Greek and Cyrillic letters take (Combining
    // Diacritical Marks): the vowel signs of Devanagari or Gurmukhi are marks
    // too, but part of the word, and stay.
    private val MARKS = Regex("[\\u0300-\\u036F]+")

    /** [text] lowercased with its accents taken off, so "Beyoncé" and "BEYONCE" read alike. */
    fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKD).replace(MARKS, "").lowercase(Locale.ROOT)

    /**
     * The songs [rules] pick out of [facts] at [now], in the order they ask for.
     * A shuffle keeps its order through the day as the clock in [zone] has it.
     */
    fun songs(
        rules: SmartRules,
        facts: SmartPlaylistFacts,
        now: Long = System.currentTimeMillis(),
        seed: Long = 0,
        zone: TimeZone = TimeZone.getDefault(),
    ): List<SmartPlaylistSong> {
        val known = LinkedHashMap<String, Known>()
        fun know(ref: SmartPlaylistSong) = known.getOrPut(ref.id) { Known(ref) }
        for (record in facts.history) {
            val song = know(record.song)
            song.played.add(record.playedAtMs)
            if (record.playedAtMs > song.lastPlayed) song.lastPlayed = record.playedAtMs
            if (record.playedAtMs < song.firstSeen) song.firstSeen = record.playedAtMs
        }
        val likedIds = facts.liked.mapTo(HashSet()) { it.id }
        facts.liked.forEach { know(it) }
        val downloadedIds = facts.downloaded.mapTo(HashSet()) { it.id }
        facts.downloaded.forEach { know(it) }
        facts.playlistSongs.forEach { know(it) }

        val pool =
            known.values.filter { knownSong ->
                when (rules.from) {
                    SmartSource.EVERYTHING -> true
                    SmartSource.HISTORY -> knownSong.played.isNotEmpty()
                    SmartSource.LIKED -> knownSong.ref.id in likedIds
                    SmartSource.DOWNLOADS -> knownSong.ref.id in downloadedIds
                }
            }
        // An artist rule with no name yet asks nothing, rather than matching every song.
        val asked = rules.conditions.filterNot { it is SmartRule.Artist && it.name.isBlank() }
        val tests: List<(Known) -> Boolean> =
            asked.map { rule ->
                when (rule) {
                    is SmartRule.Plays -> {
                        val since = rule.withinDays?.let { now - it * DAY_MS }
                        val least = maxOf(rule.atLeast, 1)
                        ({ knownSong: Known -> knownSong.playsSince(since) >= least })
                    }
                    is SmartRule.NotPlayedFor -> ({ knownSong: Known -> knownSong.lastPlayed < now - rule.days * DAY_MS })
                    is SmartRule.NewWithin -> ({
                        knownSong: Known ->
                        knownSong.firstSeen != Long.MAX_VALUE && knownSong.firstSeen >= now - rule.days * DAY_MS
                    })
                    SmartRule.Liked -> ({ knownSong: Known -> knownSong.ref.id in likedIds })
                    SmartRule.Downloaded -> ({ knownSong: Known -> knownSong.ref.id in downloadedIds })
                    SmartRule.Lossless -> ({ knownSong: Known -> knownSong.ref.id in facts.losslessIds })
                    is SmartRule.Artist -> {
                        val needle = fold(rule.name.trim())
                        ({ knownSong: Known -> fold(knownSong.ref.artist).contains(needle) })
                    }
                }
            }
        val picked =
            when {
                tests.isEmpty() -> pool
                rules.match == SmartMatch.ALL -> pool.filter { knownSong -> tests.all { it(knownSong) } }
                else -> pool.filter { knownSong -> tests.any { it(knownSong) } }
            }
        // Most played counts the plays over the span the rules ask about, or all of them.
        val countSince =
            rules.conditions.firstNotNullOfOrNull { (it as? SmartRule.Plays)?.withinDays }
                ?.let { now - it * DAY_MS }
        val plays =
            if (rules.sort == SmartSort.MOST_PLAYED) {
                picked.associateWith { it.playsSince(countSince) }
            } else {
                emptyMap()
            }
        // Titles and names in the reader's alphabet; accents, then case, only break ties.
        val words = Collator.getInstance().apply { strength = Collator.TERTIARY }
        val byTitle = compareBy(words) { knownSong: Known -> knownSong.ref.title }
        val sorted =
            when (rules.sort) {
                SmartSort.MOST_PLAYED ->
                    picked.sortedWith(
                        compareByDescending<Known> { plays[it] ?: 0 }.thenByDescending { it.lastPlayed },
                    )
                SmartSort.RECENTLY_PLAYED -> picked.sortedByDescending { it.lastPlayed }
                SmartSort.LONGEST_UNPLAYED -> picked.sortedBy { it.lastPlayed }
                SmartSort.NEWEST ->
                    picked.sortedByDescending {
                        if (it.firstSeen == Long.MAX_VALUE) Long.MIN_VALUE else it.firstSeen
                    }
                SmartSort.TITLE -> picked.sortedWith(byTitle)
                SmartSort.ARTIST -> picked.sortedWith(compareBy(words) { knownSong: Known -> knownSong.ref.artist }.then(byTitle))
                // The day as the clock on the wall has it, so the order turns over at midnight.
                SmartSort.SHUFFLE ->
                    picked
                        .sortedBy { it.ref.id }
                        .shuffled(Random(seed xor Math.floorDiv(now + zone.getOffset(now), DAY_MS)))
            }
        val refs = sorted.map { it.ref }
        return rules.limit?.takeIf { it > 0 }?.let { refs.take(it) } ?: refs
    }
}
