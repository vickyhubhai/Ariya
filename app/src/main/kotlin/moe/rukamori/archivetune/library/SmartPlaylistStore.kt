/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Smart playlist persistence adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.library

import android.content.Context
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.constants.SmartPlaylistsKey
import moe.rukamori.archivetune.utils.dataStore
import javax.inject.Inject
import javax.inject.Singleton

/** Reads and writes the smart playlist definitions kept in DataStore. */
object SmartPlaylistJson {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    private val serializer = ListSerializer(SmartPlaylist.serializer())

    fun decode(raw: String?): List<SmartPlaylist> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
    }

    fun encode(playlists: List<SmartPlaylist>): String = json.encodeToString(serializer, playlists)
}

@Singleton
class SmartPlaylistStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        val playlists: Flow<List<SmartPlaylist>> =
            context.dataStore.data
                .map { preferences -> SmartPlaylistJson.decode(preferences[SmartPlaylistsKey]) }
                .distinctUntilChanged()

        suspend fun save(playlist: SmartPlaylist) {
            context.dataStore.edit { preferences ->
                val current = SmartPlaylistJson.decode(preferences[SmartPlaylistsKey])
                val updated = (current.filterNot { it.id == playlist.id } + playlist).sortedBy { it.createdAt }
                preferences[SmartPlaylistsKey] = SmartPlaylistJson.encode(updated)
            }
        }

        suspend fun delete(id: String) {
            context.dataStore.edit { preferences ->
                val current = SmartPlaylistJson.decode(preferences[SmartPlaylistsKey])
                preferences[SmartPlaylistsKey] = SmartPlaylistJson.encode(current.filterNot { it.id == id })
            }
        }
}
