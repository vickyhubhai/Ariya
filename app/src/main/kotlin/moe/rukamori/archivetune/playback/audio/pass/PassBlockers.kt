/*
 * Ariya (2026) | Adapted from YumaPlayer / Mochy-Music AudioPass
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio.pass

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import kotlinx.serialization.Serializable
import moe.rukamori.archivetune.constants.AutoEqActiveProfileJsonKey
import moe.rukamori.archivetune.constants.AutoEqEnabledKey
import moe.rukamori.archivetune.constants.AudioNormalizationKey
import moe.rukamori.archivetune.constants.CrossfadeEnabledKey
import moe.rukamori.archivetune.constants.EqualizerEnabledKey
import moe.rukamori.archivetune.constants.SkipSilenceKey
import moe.rukamori.archivetune.constants.TransitionMode
import moe.rukamori.archivetune.constants.TransitionModeKey
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.playback.EqSettings
import moe.rukamori.archivetune.playback.audio.EightDSpeed
import moe.rukamori.archivetune.playback.audio.RemixEffectController
import moe.rukamori.archivetune.playback.audio.RemixSettings
import moe.rukamori.archivetune.playback.audio.ReverbPreset
import moe.rukamori.archivetune.playback.audio.Space3DMode
import kotlin.math.abs

enum class PassBlocker { EQUALIZER, AUDIO_FX, VOLUME, NORMALIZATION, SPEED, TRANSITIONS, SILENCE_OR_HAPTICS }

data class LabSound(
    val eq: Boolean = false,
    val fx: Boolean = false,
    val speed: Float = 1f,
    val pitch: Float = 1f,
) {
    companion object {
        fun of(
            eqSettings: EqSettings,
            hasAutoEq: Boolean,
            remix: RemixSettings,
        ): LabSound = LabSound(
            eq = (eqSettings.enabled && eqSettings.bandLevelsMb.any { it != 0 }) || hasAutoEq,
            fx = eqSettings.bassBoostEnabled ||
                eqSettings.virtualizerEnabled ||
                eqSettings.outputGainEnabled ||
                remix.bassBoost > 0f ||
                remix.reverb != ReverbPreset.OFF ||
                remix.eightD != EightDSpeed.OFF ||
                remix.space3D != Space3DMode.OFF,
            speed = remix.speed,
            pitch = remix.pitch,
        )
    }
}

fun passBlockersOf(prefs: Preferences, lab: LabSound, playerVolume: Float): Set<PassBlocker> = buildSet {
    if (lab.eq) add(PassBlocker.EQUALIZER)
    if (lab.fx) add(PassBlocker.AUDIO_FX)
    if (playerVolume < 0.999f) add(PassBlocker.VOLUME)
    if (prefs[AudioNormalizationKey] ?: true) add(PassBlocker.NORMALIZATION)
    if (abs(lab.speed - 1f) > 0.001f || abs(lab.pitch - 1f) > 0.001f) add(PassBlocker.SPEED)
    val transitionMode = prefs[TransitionModeKey].toEnum(TransitionMode.OFF)
    if ((prefs[CrossfadeEnabledKey] ?: false) || transitionMode != TransitionMode.OFF) add(PassBlocker.TRANSITIONS)
    if (prefs[SkipSilenceKey] ?: false) add(PassBlocker.SILENCE_OR_HAPTICS)
}

@Serializable
data class PassBlockersBefore(
    val normalization: Boolean?,
    val crossfade: Boolean?,
    val transitionMode: String? = null,
    val skipSilence: Boolean?,
    val eqEnabled: Boolean?,
    val autoEqEnabled: Boolean? = null,
    val autoEqProfileJson: String? = null,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val bassBoost: Float = 0f,
    val reverbOrdinal: Int = 0,
    val eightDOrdinal: Int = 0,
    val space3DOrdinal: Int = 0,
    val linkPitchToSpeed: Boolean = false,
    val playerVolume: Float,
) {
    companion object {
        fun of(
            prefs: Preferences,
            remix: RemixSettings,
            playerVolume: Float,
        ): PassBlockersBefore = PassBlockersBefore(
            normalization = prefs[AudioNormalizationKey],
            crossfade = prefs[CrossfadeEnabledKey],
            transitionMode = prefs[TransitionModeKey],
            skipSilence = prefs[SkipSilenceKey],
            eqEnabled = prefs[EqualizerEnabledKey],
            autoEqEnabled = prefs[AutoEqEnabledKey],
            autoEqProfileJson = prefs[AutoEqActiveProfileJsonKey],
            speed = remix.speed,
            pitch = remix.pitch,
            bassBoost = remix.bassBoost,
            reverbOrdinal = remix.reverb.ordinal,
            eightDOrdinal = remix.eightD.ordinal,
            space3DOrdinal = remix.space3D.ordinal,
            linkPitchToSpeed = remix.linkPitchToSpeed,
            playerVolume = playerVolume,
        )
    }
}

fun MutablePreferences.restorePassBlockers(before: PassBlockersBefore) {
    fun <T> put(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }
    put(AudioNormalizationKey, before.normalization)
    put(CrossfadeEnabledKey, before.crossfade)
    put(TransitionModeKey, before.transitionMode)
    put(SkipSilenceKey, before.skipSilence)
    put(EqualizerEnabledKey, before.eqEnabled)
    put(AutoEqEnabledKey, before.autoEqEnabled)
    put(AutoEqActiveProfileJsonKey, before.autoEqProfileJson)
}

fun MutablePreferences.clearPassBlockers() {
    this[AudioNormalizationKey] = false
    this[CrossfadeEnabledKey] = false
    this[TransitionModeKey] = TransitionMode.OFF.name
    this[SkipSilenceKey] = false
    this[EqualizerEnabledKey] = false
    this[AutoEqEnabledKey] = false
}

fun restoreRemixPassBlockers(before: PassBlockersBefore) {
    RemixEffectController.update {
        RemixSettings(
            speed = before.speed,
            pitch = before.pitch,
            reverb = ReverbPreset.entries.getOrElse(before.reverbOrdinal) { ReverbPreset.OFF },
            bassBoost = before.bassBoost,
            eightD = EightDSpeed.entries.getOrElse(before.eightDOrdinal) { EightDSpeed.OFF },
            space3D = Space3DMode.entries.getOrElse(before.space3DOrdinal) { Space3DMode.OFF },
            linkPitchToSpeed = before.linkPitchToSpeed,
        )
    }
}

fun clearRemixPassBlockers() {
    RemixEffectController.reset()
}
