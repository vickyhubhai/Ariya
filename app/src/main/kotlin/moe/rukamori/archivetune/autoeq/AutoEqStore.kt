/*
 * Ariya (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.autoeq

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import moe.rukamori.archivetune.constants.AutoEqActiveProfileJsonKey
import moe.rukamori.archivetune.constants.AutoEqEnabledKey
import moe.rukamori.archivetune.constants.AutoEqSavedProfilesJsonKey
import moe.rukamori.archivetune.utils.dataStore
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything the equalizer needs to know about the AutoEq correction, as one value.
 *
 * [profile] is stored even when [enabled] is false, because "switch it off for now" and "throw it
 * away" are different requests and a listener expects the second one to be the only one that loses
 * the headphone they picked.
 */
data class AutoEqSelection(
    val enabled: Boolean = false,
    val profile: AutoEqProfileDto? = null,
    val saved: List<AutoEqSavedProfileDto> = emptyList(),
) {
    /** The curve to run, or null when there is no correction to run. */
    val resolved: ResolvedAutoEqProfile?
        get() {
            val active = profile ?: return null
            if (!enabled) return null
            return AutoEqCodec.resolve(active).takeIf { it.shapesAudio }
        }

    val isActive: Boolean
        get() = enabled && profile != null
}

/** Reads a selection out of a preference snapshot; the playback service and the UI share this. */
internal fun readAutoEqSelection(prefs: Preferences): AutoEqSelection =
    AutoEqSelection(
        enabled = prefs[AutoEqEnabledKey] ?: false,
        profile = AutoEqCodec.decodeProfile(prefs[AutoEqActiveProfileJsonKey]),
        saved = AutoEqCodec.decodeSaved(prefs[AutoEqSavedProfilesJsonKey]),
    )

/**
 * Persists the AutoEq correction in the app's own preference store, so it behaves like every other
 * setting: it survives a restart, it is picked up by the playback service through the same flow the
 * equalizer bands already travel on, and a backup of settings carries it along.
 */
@Singleton
class AutoEqStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        val selection: Flow<AutoEqSelection> = context.dataStore.data.map(::readAutoEqSelection)

        suspend fun currentSelection(): AutoEqSelection = selection.first()

        /** Makes [profile] the correction and switches it on, which is what picking a headphone means. */
        suspend fun select(profile: AutoEqProfileDto) {
            context.dataStore.edit { prefs ->
                prefs[AutoEqActiveProfileJsonKey] = AutoEqCodec.encode(profile)
                prefs[AutoEqEnabledKey] = true
            }
        }

        suspend fun setEnabled(enabled: Boolean) {
            context.dataStore.edit { prefs -> prefs[AutoEqEnabledKey] = enabled }
        }

        suspend fun update(transform: (AutoEqProfileDto) -> AutoEqProfileDto) {
            val current = currentSelection().profile ?: return
            val encoded = AutoEqCodec.encode(transform(current))
            if (encoded.isBlank()) return
            context.dataStore.edit { prefs -> prefs[AutoEqActiveProfileJsonKey] = encoded }
        }

        /** Drops the live correction and switches it off; saved curves are the listener's own and stay. */
        suspend fun clear() {
            context.dataStore.edit { prefs ->
                prefs.remove(AutoEqActiveProfileJsonKey)
                prefs[AutoEqEnabledKey] = false
            }
        }

        suspend fun resetToLabProfile() = update(AutoEqCodec::resetToLab)

        /** Saves the curve now running under a name of the listener's choosing. */
        suspend fun saveAs(name: String): AutoEqSavedProfileDto? {
            val profile = currentSelection().profile ?: return null
            val trimmed = name.trim().ifBlank { profile.name }
            val entry =
                AutoEqSavedProfileDto(
                    id = UUID.randomUUID().toString(),
                    name = trimmed.take(80),
                    profile = profile,
                    savedAtMillis = System.currentTimeMillis(),
                )
            val next = currentSelection().saved + entry
            context.dataStore.edit { prefs -> prefs[AutoEqSavedProfilesJsonKey] = AutoEqCodec.encodeSaved(next.take(MAX_SAVED_PROFILES)) }
            return entry
        }

        /** Puts a saved curve back as the live one, keeping the listener's on/off choice. */
        suspend fun applySaved(id: String): Boolean {
            val current = currentSelection()
            val saved = current.saved.firstOrNull { it.id == id } ?: return false
            context.dataStore.edit { prefs ->
                prefs[AutoEqActiveProfileJsonKey] = AutoEqCodec.encode(saved.profile)
                prefs[AutoEqEnabledKey] = true
            }
            return true
        }

        suspend fun deleteSaved(id: String) {
            val next = currentSelection().saved.filterNot { it.id == id }
            context.dataStore.edit { prefs -> prefs[AutoEqSavedProfilesJsonKey] = AutoEqCodec.encodeSaved(next) }
        }

        private companion object {
            const val MAX_SAVED_PROFILES = 50
        }
    }
