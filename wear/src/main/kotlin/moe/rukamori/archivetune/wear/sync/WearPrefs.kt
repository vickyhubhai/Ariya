package moe.rukamori.archivetune.wear.sync

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val KEY_PLAYBACK = "wear_playback_state"
private const val KEY_CONNECTED = "wear_connected"

class WearPrefs(private val context: Context) {
    private val preferences: SharedPreferences = context.getSharedPreferences("ariya_wear_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun savePlaybackState(state: WearPlaybackState) {
        preferences.edit()
            .putString(KEY_PLAYBACK, json.encodeToString(state))
            .putBoolean(KEY_CONNECTED, state.connectionStatus == "connected")
            .apply()
    }

    fun loadPlaybackState(): WearPlaybackState? {
        val jsonStr = preferences.getString(KEY_PLAYBACK, null) ?: return null
        return try {
            json.decodeFromString<WearPlaybackState>(jsonStr)
        } catch (e: Exception) {
            null
        }
    }

    fun isConnected(): Boolean = preferences.getBoolean(KEY_CONNECTED, false)

    companion object {
        @Volatile private var instance: WearPrefs? = null

        fun get(context: Context): WearPrefs {
            return instance ?: synchronized(this) {
                instance ?: WearPrefs(context).also { instance = it }
            }
        }
    }
}
