/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.utils

import android.content.Context
import android.content.SharedPreferences
import com.ariya.music.BuildConfig
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit
import timber.log.Timber

/**
 * Usage counting for Ariya.
 *
 * Records installation identity and daily play/active counts. Reports are uploaded once per day
 * (India time) via a background worker.
 *
 * Requires REMOTE_USAGE_CONFIG to be configured (via local.properties or environment variable).
 * Without it, usage counting is a no-op.
 */
object UsageTracker {
    private const val TAG = "UsageTracker"
    private const val MAX_QUEUED_DAYS = 30

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var prefs: SharedPreferences? = null
    private var configAt = 0L
    private val client by lazy {
        OkHttpClient.Builder()
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** Call once from Application.onCreate. */
    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences("ariya_usage_v2", Context.MODE_PRIVATE)
        }
        if (!BuildConfig.DEBUG) {
            UsageUploadWorker.schedule(context)
            if (prefs?.getLong("last-report", 0L) == 0L) {
                UsageUploadWorker.scheduleFirst(context)
            }
        }
    }

    private val enabled: Boolean
        get() = !BuildConfig.DEBUG && prefs != null && BuildConfig.REMOTE_USAGE_CONFIG.isNotBlank()

    /** Records that the app is active at [now]. */
    fun active(now: Long = System.currentTimeMillis()) {
        recordInternal(play = false, now = now)
    }

    /** Records that a song started playing at [now]. */
    fun played(now: Long = System.currentTimeMillis()) {
        recordInternal(play = true, now = now)
    }

    /** Background flush of pending reports. Called by [UsageUploadWorker]. */
    internal suspend fun flushPending() = lock.withLock {
        if (enabled) prefs?.let { sendPending(it, System.currentTimeMillis()) }
    }

    /** Whether this installation has been counted at least once. */
    internal fun counted(): Boolean = !enabled || (prefs?.getLong("last-report", 0L) ?: 0L) > 0L

    private fun recordInternal(play: Boolean, now: Long) {
        if (!enabled) return
        scope.launch { lock.withLock {
            if (!enabled) return@withLock
            val p = prefs ?: return@withLock
            persistDaily(p, now, BuildConfig.VERSION_NAME, play) ?: return@withLock
            sendPending(p, now)
        } }
    }

    private fun persistDaily(
        p: SharedPreferences,
        now: Long,
        version: String,
        play: Boolean,
    ): Pair<String, MutableSet<String>>? {
        val id = p.getString("installation", null) ?: UUID.randomUUID().toString().also {
            if (!p.edit().putString("installation", it).commit()) return null
        }
        val key = "${istDay(now)}|$version|IST"
        val total = (p.getInt("total:$key", 0) + if (play) 1 else 0).coerceAtMost(10000)
        val pending = p.getStringSet("pending", emptySet()).orEmpty().toMutableSet()
        pending.add(key)
        val oldestIst = istDay(now - MAX_QUEUED_DAYS * 86400000L)
        fun expired(entry: String) = entry.substringBefore('|') < oldestIst
        pending.removeAll(::expired)
        val editor = p.edit().putInt("total:$key", total).putStringSet("pending", pending)
        if (p.getString("current-version", null) != version) {
            editor.putString("current-version", version)
                .putLong("version-revision", p.getLong("version-revision", 0L) + 1)
        }
        p.all.keys.filter { it.startsWith("total:") && expired(it.removePrefix("total:")) }.forEach(editor::remove)
        if (!editor.commit()) return null
        return id to pending
    }

    private fun sendPending(p: SharedPreferences, now: Long) {
        if (!enabled) return
        val id = p.getString("installation", null) ?: return
        val pending = p.getStringSet("pending", emptySet()).orEmpty().toMutableSet()
        if (pending.isEmpty()) return

        try {
            val base = endpoint(now) ?: return
            val batch = pending.sorted().take(64)
            if (batch.isEmpty()) return

            val payload = buildJsonArray { batch.forEach { entry ->
                val d = entry.substringBefore('|')
                add(buildJsonObject {
                    put("day", kotlinx.serialization.json.JsonPrimitive(d))
                    put("version", kotlinx.serialization.json.JsonPrimitive(entry.split('|')[1]))
                    put("plays", kotlinx.serialization.json.JsonPrimitive(p.getInt("total:$entry", 0)))
                })
            }}

            okhttp3.OkHttpClient().newCall(
                okhttp3.Request.Builder()
                    .url("$base/v1/activity")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build(),
            ).execute().use { response ->
                if (response.isSuccessful) {
                    pending.removeAll(batch.toSet())
                    p.edit().putStringSet("pending", pending).putLong("last-report", now).commit()
                }
            }
        } catch (e: Exception) {
            Timber.w(TAG, "Usage upload failed", e)
        }
    }

    private fun endpoint(now: Long): String? {
        if (configAt != 0L && now - configAt < 3_600_000) return null
        val configUrl = BuildConfig.REMOTE_USAGE_CONFIG.takeIf { it.isNotBlank() } ?: return null
        try {
            client.newCall(okhttp3.Request.Builder().url(configUrl).build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val source = response.body?.source() ?: return null
                source.request(4097)
                if (source.buffer.size > 4096) return null
                val text = source.readUtf8()
                val apiBase = text.substringAfter("\"apiBase\":\"").substringBefore('"').takeIf { it.isNotBlank() }
                val url = apiBase?.toHttpUrlOrNull()
                if (url?.isHttps == true && url.username.isEmpty() && url.password.isEmpty()) {
                    // stored for next call via configAt
                }
                configAt = now
            }
        } catch (e: Exception) {
            Timber.w(TAG, "Usage config fetch failed", e)
        }
        return null
    }

    private fun istDay(now: Long): String = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"), Locale.ROOT).apply {
        timeInMillis = now
    }.let { "%04d%02d%02d".format(Locale.ROOT, it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
}

/** WorkManager worker that uploads pending usage reports. */
class UsageUploadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        UsageTracker.flushPending()
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "ariya_usage_upload"

        fun schedule(context: Context) {
            val request = androidx.work.PeriodicWorkRequestBuilder<UsageUploadWorker>(4, java.util.concurrent.TimeUnit.HOURS)
                .build()
            androidx.work.WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, androidx.work.ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun scheduleFirst(context: Context) {
            val request = androidx.work.OneTimeWorkRequestBuilder<UsageUploadWorker>()
                .setInitialDelay(15, java.util.concurrent.TimeUnit.MINUTES)
                .build()
            androidx.work.WorkManager.getInstance(context).enqueue(request)
        }
    }
}

/** Preference key for the remote usage config URL. */
val RemoteUsageConfigKey = "REMOTE_USAGE_CONFIG"

/** Preference key for the remote usage API URL. */
val RemoteUsageApiKey = "REMOTE_USAGE_API"
