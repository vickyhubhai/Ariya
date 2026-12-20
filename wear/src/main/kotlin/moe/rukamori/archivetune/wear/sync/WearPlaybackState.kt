package moe.rukamori.archivetune.wear.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object WearProtocol {
    const val CAPABILITY_PHONE_PLAYER = "ariya_phone_player"
    const val PATH_PLAYBACK_STATE = "/ariya/playback/state"
    const val PATH_PLAYBACK_COMMAND = "/ariya/playback/command"
    const val PATH_PLAYBACK_ARTWORK = "/ariya/playback/artwork"

    const val CMD_PLAY_PAUSE = "play_pause"
    const val CMD_NEXT = "next"
    const val CMD_PREVIOUS = "previous"
    const val CMD_VOLUME_UP = "volume_up"
    const val CMD_VOLUME_DOWN = "volume_down"
    const val CMD_REQUEST_SYNC = "request_sync"
}

enum class WearConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

@Serializable
data class WearPlaybackState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val connectionStatus: String = "disconnected",
    val updatedAtMs: Long = 0L,
) {
    val hasTrack: Boolean get() = title.isNotBlank()

    fun summaryText(): String = when {
        !hasTrack -> "Nothing playing"
        artist.isNotBlank() -> "$title — $artist"
        else -> title
    }

    fun shortLabel(): String = when {
        !hasTrack -> "Ariya"
        isPlaying -> "▶ ${title.take(12)}"
        else -> "⏸ ${title.take(12)}"
    }
}

private val wearJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

internal fun decodeWearPlaybackState(raw: String): WearPlaybackState? =
    runCatching { wearJson.decodeFromString<WearPlaybackState>(raw) }.getOrNull()

internal fun encodeWearPlaybackState(state: WearPlaybackState): String =
    wearJson.encodeToString(state)

object WearPlaybackRepository {
    private const val PREFS_NAME = "ariya_wear_playback"
    private const val KEY_STATE_JSON = "state_json"
    private const val ARTWORK_FILENAME = "current_artwork.bin"

    private val _playbackState = MutableStateFlow(WearPlaybackState())
    val playbackState: StateFlow<WearPlaybackState> = _playbackState.asStateFlow()

    private val _connectionState = MutableStateFlow(WearConnectionState.DISCONNECTED)
    val connectionState: StateFlow<WearConnectionState> = _connectionState.asStateFlow()

    private val _connectedNodeName = MutableStateFlow<String?>(null)
    val connectedNodeName: StateFlow<String?> = _connectedNodeName.asStateFlow()

    private val _artworkBytes = MutableStateFlow<ByteArray?>(null)
    val artworkBytes: StateFlow<ByteArray?> = _artworkBytes.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getString(KEY_STATE_JSON, null)
            ?.let(::decodeWearPlaybackState)
            ?.let { _playbackState.value = it }

        val artFile = File(ctx.cacheDir, ARTWORK_FILENAME)
        if (artFile.isFile && artFile.length() > 0L) {
            runCatching { artFile.readBytes() }.onSuccess { _artworkBytes.value = it }
        }
    }

    fun updatePlaybackState(state: WearPlaybackState) {
        _playbackState.value = state
        _lastError.value = null
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_STATE_JSON, encodeWearPlaybackState(state))
            ?.apply()
    }

    fun updateArtwork(bytes: ByteArray?) {
        _artworkBytes.value = bytes
        val ctx = appContext ?: return
        val artFile = File(ctx.cacheDir, ARTWORK_FILENAME)
        if (bytes == null || bytes.isEmpty()) {
            artFile.delete()
        } else {
            runCatching { artFile.writeBytes(bytes) }
        }
    }

    fun updateConnection(state: WearConnectionState, nodeName: String? = null) {
        _connectionState.value = state
        _connectedNodeName.value = nodeName
        if (state == WearConnectionState.CONNECTED) {
            _lastError.value = null
        }
    }

    fun setError(message: String?) {
        _lastError.value = message
    }
}
