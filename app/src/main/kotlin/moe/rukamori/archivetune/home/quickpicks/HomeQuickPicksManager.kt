/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.home.quickpicks

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.constants.QuickPicks
import moe.rukamori.archivetune.constants.QuickPicksKey
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.SongItem
import moe.rukamori.archivetune.innertube.models.WatchEndpoint
import moe.rukamori.archivetune.library.HiddenContentRepository
import moe.rukamori.archivetune.models.toMediaMetadata
import moe.rukamori.archivetune.models.toSong
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.reportException
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
class HomeQuickPicksManager
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: MusicDatabase,
    ) {
        private val quickPicksMode =
            context.dataStore.data
                .map {
                    it[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS)
                }.distinctUntilChanged()

        private val _quickPicks = MutableStateFlow<List<Song>?>(null)

        fun observe(scope: CoroutineScope): StateFlow<List<Song>?> {
            scope.launch(Dispatchers.IO) {
                quickPicksMode
                    .flatMapLatest { mode ->
                        when (mode) {
                            QuickPicks.QUICK_PICKS -> {
                                database
                                    .quickPicks()
                                    .distinctUntilSongIdsChanged()
                                    .map { songs -> quickPicksWithFallback(songs) }
                            }

                            QuickPicks.LAST_LISTEN -> {
                                lastListenQuickPicksFlow()
                            }

                            QuickPicks.DONT_SHOW -> {
                                flowOf(null)
                            }
                        }
                    }.catch { throwable ->
                        reportException(throwable)
                        emit(quickPicksWithFallback(emptyList()))
                    }.collect { picks ->
                        _quickPicks.value = picks
                    }
            }
            return _quickPicks.asStateFlow()
        }

        suspend fun refresh(): List<Song>? =
            withContext(Dispatchers.IO) {
                val picks =
                    when (quickPicksMode.first()) {
                        QuickPicks.QUICK_PICKS -> {
                            quickPicksWithFallback(database.quickPicks().first())
                        }

                        QuickPicks.LAST_LISTEN -> {
                            lastListenQuickPicksFlow().first()
                        }

                        QuickPicks.DONT_SHOW -> {
                            null
                        }
                    }
                _quickPicks.value = picks
                picks
            }

        private fun List<Song>.toQuickPickSample(): List<Song> {
            val hidden = HiddenContentRepository.snapshot
            return filter { song -> song.artists.none { it.blockedAt != null } && !hidden.hides(song) }
                .distinctBy { it.id }
                .shuffled()
                .take(20)
        }

        private fun List<Song>.hasSameSongIdsAs(other: List<Song>): Boolean {
            if (size != other.size) return false

            val ids = HashSet<String>(size)
            for (song in this) {
                ids += song.id
            }
            for (song in other) {
                if (!ids.remove(song.id)) return false
            }
            return ids.isEmpty()
        }

        private fun Flow<List<Song>>.distinctUntilSongIdsChanged(): Flow<List<Song>> =
            distinctUntilChanged { old, new -> old.hasSameSongIdsAs(new) }

        private suspend fun quickPicksWithFallback(primary: List<Song>): List<Song> {
            val primaryPicks = primary.toQuickPickSample()
            val recentPicks = if (primaryPicks.size < 5) {
                database.recentSongs(limit = 60).first().toQuickPickSample()
            } else {
                emptyList()
            }

            val allSongsPicks = if (primaryPicks.size + recentPicks.size < 5) {
                database.allSongs().first().toQuickPickSample()
            } else {
                emptyList()
            }

            val combinedLocal = (primaryPicks + recentPicks + allSongsPicks)
                .distinctBy { it.id }
                .filter { song -> song.artists.none { it.blockedAt != null } }

            if (combinedLocal.size >= 5) {
                return combinedLocal.take(20)
            }

            val seedSong = combinedLocal.firstOrNull()
            val recommendedSongs = mutableListOf<Song>()
            val hidden = HiddenContentRepository.snapshot

            try {
                if (seedSong != null) {
                    val nextResult = YouTube.next(WatchEndpoint(videoId = seedSong.id)).getOrNull()
                    val nextItems = nextResult?.items.orEmpty()
                    val relatedItems = nextResult?.relatedEndpoint?.let { endpoint ->
                        YouTube.related(endpoint).getOrNull()?.songs.orEmpty()
                    }.orEmpty()

                    val allYtSongs = (nextItems + relatedItems).distinctBy { it.id }
                    for (ytItem in allYtSongs) {
                        val mediaMetadata = ytItem.toMediaMetadata()
                        val song = mediaMetadata.toSong()
                        if (hidden.hides(song)) continue
                        database.insert(mediaMetadata)
                        recommendedSongs.add(song)
                        if (combinedLocal.size + recommendedSongs.size >= 20) break
                    }
                }

                if (combinedLocal.size + recommendedSongs.size < 5) {
                    val homeFeed = YouTube.home().getOrNull()
                    val homeItems = homeFeed?.sections
                        ?.flatMap { it.items }
                        ?.filterIsInstance<SongItem>()
                        .orEmpty()
                        .distinctBy { it.id }

                    for (ytItem in homeItems) {
                        val mediaMetadata = ytItem.toMediaMetadata()
                        val song = mediaMetadata.toSong()
                        if (hidden.hides(song)) continue
                        database.insert(mediaMetadata)
                        recommendedSongs.add(song)
                        if (combinedLocal.size + recommendedSongs.size >= 20) break
                    }
                }
            } catch (e: Exception) {
                reportException(e)
            }

            val finalPool = (combinedLocal + recommendedSongs)
                .distinctBy { it.id }
                .filter { song -> song.artists.none { it.blockedAt != null } && !hidden.hides(song) }

            return if (finalPool.isNotEmpty()) finalPool.take(20) else combinedLocal
        }

        private fun lastListenQuickPicksFlow(): Flow<List<Song>> =
            database
                .lastEventSongId()
                .distinctUntilChanged()
                .flatMapLatest { lastSongId ->
                    flow {
                        if (!lastSongId.isNullOrBlank() && database.hasRelatedSongs(lastSongId)) {
                            val relatedSongs = database.getRelatedSongs(lastSongId).first().toQuickPickSample()
                            if (relatedSongs.isNotEmpty()) {
                                emit(relatedSongs)
                                return@flow
                            }
                        }

                        emitAll(
                            database
                                .quickPicks()
                                .distinctUntilSongIdsChanged()
                                .map { songs -> quickPicksWithFallback(songs) },
                        )
                    }
                }
    }




