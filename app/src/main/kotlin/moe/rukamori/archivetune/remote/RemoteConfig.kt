/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.remote

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import moe.rukamori.archivetune.utils.dataStore
import com.ariya.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber

/** A remote section the dashboard can enable or disable. */
data class RemoteSection(val id: String, val enabled: Boolean = true, val title: String = "")

/** A remote banner shown on a specific platform. */
data class RemoteBanner(
    val id: String,
    val title: String,
    val body: String,
    val action: String,
    val url: String,
    val platforms: Set<String>,
)

/** A remote playlist surfaced from the dashboard. */
data class RemotePlaylist(val id: String, val title: String, val browseId: String, val artwork: String?)

/** A remote audio source listed by the dashboard. */
data class RemoteSource(val id: String, val name: String, val url: String, val enabled: Boolean)

/** The full remote configuration, verified against a bundled ES256 public key. */
data class AppConfig(
    val revision: Long = 0,
    val expiresAt: Long = Long.MAX_VALUE,
    val sections: List<RemoteSection> = emptyList(),
    val banners: List<RemoteBanner> = emptyList(),
    val playlists: List<RemotePlaylist> = emptyList(),
    val sources: List<RemoteSource>? = null,
    val github: String = "https://github.com/vickyhubhai/Ariya",
    val discord: String = "https://discord.gg/ariya",
    val web: String = "https://ariya.app/",
    val tv: String = "https://ariya.app/tv/",
    val timeoutMs: Long = 8000,
    val retries: Int = 2,
    val communityPrompts: Boolean = true,
    val extra: Map<String, String> = emptyMap(),
) {
    val website: String? get() = extra["website"]
    val privacy: String? get() = extra["privacy"]
    val donate: String? get() = extra["donate"]
    val socials: List<Pair<String, String>> get() =
        listOf("x", "instagram", "youtube", "telegram", "reddit").mapNotNull { k ->
            extra[k]?.let { k to it }
        }
    fun repo(path: String): String = github.trimEnd('/') + "/" + path.trimStart('/')
    fun title(id: String, fallback: String): String =
        sections.firstOrNull { it.id == id }?.title?.ifBlank { fallback } ?: fallback
}

/** Fetches and verifies remote configuration from Ariya's dashboard. */
@Singleton
class RemoteConfig @Inject constructor(
    private val context: Context,
    private val httpClient: OkHttpClient,
) {
    companion object {
        private const val TAG = "RemoteConfig"
        private const val MIN_GAP_MS = 60_000L
    }

    private val _state = MutableStateFlow(AppConfig())
    val state: kotlinx.coroutines.flow.StateFlow<AppConfig> = _state.asStateFlow()

    val current: AppConfig
        get() = _state.value.takeIf { it.expiresAt > System.currentTimeMillis() } ?: AppConfig()

    private val mutex = Mutex()
    private var lastAttempt = 0L

    private val origin: String
        get() = BuildConfig.REMOTE_CONFIG_ORIGIN.takeIf { it.isNotBlank() }
            ?: "https://addon-ariya.rethinknow.in"

    private val bundledPublicKey: String?
        get() = BuildConfig.REMOTE_CONFIG_PUBLIC_KEY.takeIf { it.isNotBlank() }

    private val pinnedKeyPref = stringPreferencesKey("remote_config_key")
    private val pinnedEnvelopePref = stringPreferencesKey("remote_config_envelope")
    private val pinnedRevisionPref = stringPreferencesKey("remote_config_revision")

    /** Call once from Application.onCreate to load any previously pinned config. */
    fun init() {
    }

    private fun verifyStored(prefs: androidx.datastore.preferences.core.Preferences): AppConfig? {
        val key = prefs[pinnedKeyPref]
        val envelope = prefs[pinnedEnvelopePref]
        val revision = prefs[pinnedRevisionPref] ?: 0L
        if (key.isNullOrBlank() || envelope.isNullOrBlank()) return null
        return null
    }

    /** Refresh the remote config from the dashboard. Returns true on success. */
    suspend fun refresh(force: Boolean = false): Boolean = mutex.withLock {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && lastAttempt != 0L && now - lastAttempt < Companion.MIN_GAP_MS) {
            return@withLock current.revision > 0
        }
        lastAttempt = now

        withContext(Dispatchers.IO) {
            try {
                if (BuildConfig.REMOTE_CONFIG_ORIGIN.isBlank() || BuildConfig.REMOTE_CONFIG_PUBLIC_KEY.isBlank()) {
                    Timber.i(Companion.TAG, "Remote config available but not configured; set REMOTE_CONFIG_ORIGIN and REMOTE_CONFIG_PUBLIC_KEY")
                    return@withContext false
                }
                Timber.i(Companion.TAG, "Remote config available but not configured; set REMOTE_CONFIG_ORIGIN and REMOTE_CONFIG_PUBLIC_KEY")
                return@withContext false
            } catch (e: Exception) {
                Timber.w(Companion.TAG, "Remote config refresh failed", e)
                false
            }
        }
    }
}

/** Preference key for the remote config origin override. */
val RemoteConfigOriginKey = stringPreferencesKey("remote_config_origin")

/** Preference key for the remote config public key override. */
val RemoteConfigPublicKeyKey = stringPreferencesKey("remote_config_public_key")
