/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Followed-artist new release alerts adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.releases

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ariya.music.R
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.MainActivity
import moe.rukamori.archivetune.constants.ReleaseAlertsKey
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.innertube.models.AlbumItem
import moe.rukamori.archivetune.innertube.pages.ArtistPage
import moe.rukamori.archivetune.utils.dataStore
import timber.log.Timber

/**
 * Alerts for new albums and singles from artists you follow. Twice a day,
 * with a connection, each followed artist's page is read and any release not
 * seen before is announced in a notification that opens it. Following needs
 * no account: the list is kept on the phone.
 */
object NewReleases {
    private const val TAG = "NewReleases"
    private const val WORK = "new-releases"
    private const val CHANNEL = "new-releases"
    private const val MAX_KNOWN = 300
    private const val MAX_NOTIFICATIONS = 8

    @Serializable
    data class Followed(
        val browseId: String,
        val name: String,
        val thumbnailUrl: String? = null,
        /** Release ids already seen, so only newer ones are announced. */
        val known: Set<String> = emptySet(),
        val followedAt: Long = System.currentTimeMillis(),
    )

    data class Release(
        val artist: Followed,
        val item: AlbumItem,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(Followed.serializer())
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var file: File? = null
    private val _followed = MutableStateFlow<List<Followed>>(emptyList())
    val followed: StateFlow<List<Followed>> = _followed.asStateFlow()

    @Volatile
    private var started = false

    fun init(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }
        val appContext = context.applicationContext
        val f = File(appContext.filesDir, "followed-artists.json")
        file = f
        _followed.value =
            runCatching {
                json.decodeFromString(serializer, f.readText())
            }.getOrDefault(emptyList())
        schedule(appContext)
    }

    fun isFollowed(browseId: String): Boolean = _followed.value.any { it.browseId == browseId }

    /** Follows the artist on [page]; what's on the page now counts as seen. */
    fun follow(
        context: Context,
        browseId: String,
        page: ArtistPage,
    ) {
        add(
            context,
            Followed(
                browseId = browseId,
                name = page.artist.title.ifBlank { "Artist" },
                thumbnailUrl = page.artist.thumbnail,
                known = releasesOf(page).mapTo(HashSet()) { it.browseId },
            ),
        )
    }

    /** Follows an artist known only by name and photo; the first check takes what's out as seen. */
    fun follow(
        context: Context,
        browseId: String,
        name: String,
        thumbnailUrl: String?,
    ) = add(context, Followed(browseId, name.ifBlank { "Artist" }, thumbnailUrl))

    private fun add(
        context: Context,
        artist: Followed,
    ) {
        _followed.value = listOf(artist) + _followed.value.filterNot { it.browseId == artist.browseId }
        save()
        schedule(context)
    }

    fun unfollow(
        context: Context,
        browseId: String,
    ) {
        _followed.value = _followed.value.filterNot { it.browseId == browseId }
        save()
        schedule(context)
    }

    /** Albums, singles and EPs on an artist's page, newest first as YouTube lists them. */
    internal fun releasesOf(page: ArtistPage): List<AlbumItem> =
        page.sections
            .filter { RELEASE_SHELF.containsMatchIn(it.title) }
            .flatMap { section -> section.items.filterIsInstance<AlbumItem>() }
            .filter { it.browseId.startsWith("MPRE") }
            .distinctBy { it.browseId }

    /** Reads every followed artist's page; returns the releases not seen before. */
    suspend fun check(): List<Release> =
        lock.withLock {
            val out = mutableListOf<Release>()
            val updated =
                _followed.value.map { artist ->
                    val page =
                        try {
                            YouTube.artist(artist.browseId).getOrThrow()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.tag(TAG).w(e, "Couldn't read %s", artist.name)
                            return@map artist
                        }
                    val (fresh, known) = diff(artist, releasesOf(page))
                    fresh.forEach { out += Release(artist, it) }
                    artist.copy(known = known, thumbnailUrl = page.artist.thumbnail ?: artist.thumbnailUrl)
                }
            // Someone may have followed or unfollowed while the pages were read.
            _followed.value =
                _followed.value.map { now ->
                    updated.firstOrNull { it.browseId == now.browseId }?.copy(followedAt = now.followedAt) ?: now
                }
            save()
            out
        }

    /**
     * The releases in [current] that [artist] hasn't seen, and the new seen
     * set. An artist with nothing seen yet takes everything as seen.
     */
    internal fun diff(
        artist: Followed,
        current: List<AlbumItem>,
    ): Pair<List<AlbumItem>, Set<String>> {
        val ids = current.map { it.browseId }
        val fresh = if (artist.known.isEmpty()) emptyList() else current.filter { it.browseId !in artist.known }
        val known = (ids + artist.known).distinct().take(MAX_KNOWN).toSet()
        return fresh to known
    }

    /** Runs the twice-daily check while anyone is followed and alerts are on. */
    fun schedule(
        context: Context,
        enabled: Boolean? = null,
    ) {
        val appContext = context.applicationContext
        scope.launch {
            val work =
                runCatching { WorkManager.getInstance(appContext) }
                    .onFailure { Timber.tag(TAG).w(it, "WorkManager unavailable") }
                    .getOrNull() ?: return@launch
            val alertsEnabled =
                enabled
                    ?: runCatching { appContext.dataStore.data.first()[ReleaseAlertsKey] ?: true }
                        .getOrDefault(true)
            if (_followed.value.isEmpty() || !alertsEnabled) {
                work.cancelUniqueWork(WORK)
                return@launch
            }
            val request =
                PeriodicWorkRequestBuilder<Worker>(12, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInitialDelay(1, TimeUnit.HOURS)
                    .build()
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }

    /** Android 13+ asks before an app may post notifications. */
    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notify(
        context: Context,
        releases: List<Release>,
    ) {
        if (releases.isEmpty() || !canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    context.getString(R.string.new_releases_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.new_releases_channel_desc)
                },
            )
        }
        val manager = NotificationManagerCompat.from(context)
        releases.take(MAX_NOTIFICATIONS).forEach { release ->
            val item = release.item
            val open =
                PendingIntent.getActivity(
                    context,
                    item.browseId.hashCode(),
                    Intent(context, MainActivity::class.java).apply {
                        action = Intent.ACTION_VIEW
                        data = "https://music.youtube.com/browse/${item.browseId}".toUri()
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val notification =
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.new_release)
                    .setContentTitle(context.getString(R.string.new_release_notification_title, release.artist.name))
                    .setContentText(item.title)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setGroup(CHANNEL)
                    .build()
            try {
                manager.notify(item.browseId.hashCode(), notification)
            } catch (e: SecurityException) {
                Timber.tag(TAG).w(e, "Not allowed to notify")
            }
        }
    }

    private fun save() {
        val f = file ?: return
        runCatching {
            val tmp = File(f.parentFile, "${f.name}.tmp")
            tmp.writeText(json.encodeToString(serializer, _followed.value))
            if (!tmp.renameTo(f)) {
                f.writeText(tmp.readText())
                tmp.delete()
            }
        }.onFailure { Timber.tag(TAG).w(it, "Couldn't save followed artists") }
    }

    private val RELEASE_SHELF = Regex("album|single|ep\\b", RegexOption.IGNORE_CASE)

    class Worker(
        context: Context,
        params: WorkerParameters,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val enabled = applicationContext.dataStore.data.first()[ReleaseAlertsKey] ?: true
            if (!enabled) return Result.success()
            val found =
                try {
                    check()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "Release check failed")
                    return Result.retry()
                }
            Timber.tag(TAG).i("${found.size} new release(s) from ${followed.value.size} artists")
            notify(applicationContext, found)
            return Result.success()
        }
    }
}
