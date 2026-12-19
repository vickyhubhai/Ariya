/*
 * Ariya (2026) | Remix & Audio DSP Controller
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.playback.audio

import android.media.audiofx.AudioEffect
import android.media.audiofx.PresetReverb
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.rukamori.archivetune.audiodsp.RemixAudioProcessor
import timber.log.Timber
import java.util.Collections
import java.util.IdentityHashMap

enum class ReverbPreset(val label: String, val preset: Short) {
    OFF("Off", 0),
    SMALL_ROOM("Small Room", 1),
    MEDIUM_ROOM("Room", 2),
    LARGE_ROOM("Large Room", 3),
    MEDIUM_HALL("Hall", 4),
    LARGE_HALL("Large Hall", 5),
    PLATE("Plate", 6),
}

enum class EightDSpeed(val label: String, val periodSeconds: Float) {
    OFF("Off", 0f),
    SLOW("Slow", 16f),
    MEDIUM("Medium", 10f),
    FAST("Fast", 6f),
}

enum class Space3DMode(val label: String, val periodSeconds: Float) {
    OFF("Off", 0f),
    SLOW("Slow", 14f),
    MEDIUM("Medium", 9f),
    FAST("Fast", 5f),
}

data class RemixSettings(
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val reverb: ReverbPreset = ReverbPreset.OFF,
    val bassBoost: Float = 0f, // 0.0f .. 1.0f
    val eightD: EightDSpeed = EightDSpeed.OFF,
    val space3D: Space3DMode = Space3DMode.OFF,
    val linkPitchToSpeed: Boolean = false,
) {
    val isDefault: Boolean
        get() = speed == 1.0f && pitch == 1.0f && reverb == ReverbPreset.OFF &&
                bassBoost == 0f && eightD == EightDSpeed.OFF && space3D == Space3DMode.OFF

    val hasDspEffects: Boolean
        get() = bassBoost > 0.01f || eightD != EightDSpeed.OFF || space3D != Space3DMode.OFF
}

enum class RemixPresetEnum(val label: String, val settings: RemixSettings) {
    NORMAL("Normal", RemixSettings()),
    SLOWED_REVERB("Slowed + Reverb", RemixSettings(speed = 0.82f, pitch = 0.82f, reverb = ReverbPreset.LARGE_HALL, linkPitchToSpeed = true)),
    NIGHTCORE("Nightcore", RemixSettings(speed = 1.25f, pitch = 1.25f, linkPitchToSpeed = true)),
    SPED_UP("Sped Up", RemixSettings(speed = 1.15f, pitch = 1.15f, linkPitchToSpeed = true)),
    DAYCORE("Daycore", RemixSettings(speed = 0.90f, pitch = 0.90f, reverb = ReverbPreset.MEDIUM_ROOM, linkPitchToSpeed = true)),
    VAPORWAVE("Vaporwave", RemixSettings(speed = 0.75f, pitch = 0.75f, reverb = ReverbPreset.PLATE, linkPitchToSpeed = true)),
    BASS_BOOSTED("Bass Boosted", RemixSettings(bassBoost = 0.80f)),
    EIGHT_D("8D Audio", RemixSettings(eightD = EightDSpeed.MEDIUM)),
    SPACE_3D("3D Sound", RemixSettings(space3D = Space3DMode.MEDIUM)),
    ;

    companion object {
        fun matching(s: RemixSettings): RemixPresetEnum? = entries.firstOrNull { it.settings == s }
    }
}

@OptIn(UnstableApi::class)
object RemixEffectController {
    private const val TAG = "RemixEffectController"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private val _settings = MutableStateFlow(RemixSettings())
    val settings: StateFlow<RemixSettings> = _settings.asStateFlow()

    private val _reverbSupported = MutableStateFlow(true)
    val reverbSupported: StateFlow<Boolean> = _reverbSupported.asStateFlow()

    private var activePlayer: ExoPlayer? = null
    private var remixProcessor: RemixAudioProcessor? = null
    private val liveProcessors: MutableSet<RemixAudioProcessor> =
        Collections.newSetFromMap(IdentityHashMap())
    private var presetReverb: PresetReverb? = null

    /** True while an ExoPlayer and its DSP processor are attached, so settings really reach audio. */
    val isAttached: Boolean
        get() = synchronized(lock) { activePlayer != null && remixProcessor != null }

    /**
     * Build a [RemixAudioProcessor] pre-seeded with the active Remix DSP settings so standby/incoming
     * crossfade or crossmix decks never start dry.
     */
    fun createProcessor(): RemixAudioProcessor {
        val processor = RemixAudioProcessor()
        val s = _settings.value
        processor.updateSettings(
            eightD = s.eightD.periodSeconds,
            space3D = s.space3D.periodSeconds,
            bassBoost = s.bassBoost,
        )
        synchronized(lock) {
            liveProcessors.add(processor)
        }
        return processor
    }

    fun attach(player: ExoPlayer, processor: RemixAudioProcessor) {
        synchronized(lock) {
            val previousPlayer = activePlayer
            if (previousPlayer != null && previousPlayer !== player) {
                runCatching {
                    previousPlayer.setAuxEffectInfo(AuxEffectInfo(AuxEffectInfo.NO_AUX_EFFECT_ID, 0f))
                }
            }
            liveProcessors.add(processor)
            activePlayer = player
            remixProcessor = processor
        }
        applyAllOnMainThread(forceReverbRecreate = false)
    }

    fun unregisterProcessor(processor: RemixAudioProcessor?) {
        if (processor == null) return
        synchronized(lock) {
            liveProcessors.remove(processor)
            if (remixProcessor === processor) {
                remixProcessor = null
            }
        }
    }

    fun detach() {
        synchronized(lock) {
            val player = activePlayer
            if (player != null) {
                runOnMainThread {
                    runCatching {
                        player.setAuxEffectInfo(AuxEffectInfo(AuxEffectInfo.NO_AUX_EFFECT_ID, 0f))
                    }
                }
            }
            releaseReverbLocked()
            activePlayer = null
            remixProcessor = null
            liveProcessors.clear()
        }
    }

    fun reapply(forceReverbRecreate: Boolean = false) {
        applyAllOnMainThread(forceReverbRecreate = forceReverbRecreate)
    }

    fun update(transform: (RemixSettings) -> RemixSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        applyAllOnMainThread(forceReverbRecreate = false)
    }

    /** Keeps external speed/pitch adjustments (e.g. TempoPitchDialog) synchronized with Remix. */
    fun syncSpeedPitch(speed: Float, pitch: Float) {
        _settings.value = _settings.value.copy(speed = speed, pitch = pitch)
        applyAllOnMainThread(forceReverbRecreate = false)
    }

    fun applyPreset(preset: RemixPresetEnum) {
        _settings.value = preset.settings
        applyAllOnMainThread(forceReverbRecreate = false)
    }

    fun reset() {
        _settings.value = RemixSettings()
        applyAllOnMainThread(forceReverbRecreate = false)
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun applyAllOnMainThread(forceReverbRecreate: Boolean) {
        // Always push DSP processor parameters immediately (volatile/atomic safe across threads).
        applyDspToAllProcessors(_settings.value)
        runOnMainThread {
            applyPlayerAndReverb(_settings.value, forceReverbRecreate = forceReverbRecreate)
        }
    }

    private fun applyDspToAllProcessors(s: RemixSettings) {
        val processors = synchronized(lock) { liveProcessors.toList() }
        for (dsp in processors) {
            dsp.updateSettings(
                eightD = s.eightD.periodSeconds,
                space3D = s.space3D.periodSeconds,
                bassBoost = s.bassBoost,
            )
        }
    }

    private fun applyPlayerAndReverb(s: RemixSettings, forceReverbRecreate: Boolean) {
        val player = synchronized(lock) { activePlayer } ?: return

        // 1. Playback Speed & Pitch
        val targetParams = PlaybackParameters(s.speed, s.pitch)
        if (player.playbackParameters != targetParams) {
            runCatching { player.playbackParameters = targetParams }
        }

        // 2. Hardware Reverb
        applyReverb(player, s.reverb, forceRecreate = forceReverbRecreate)
    }

    private fun applyReverb(
        player: ExoPlayer,
        preset: ReverbPreset,
        forceRecreate: Boolean,
    ) {
        if (preset == ReverbPreset.OFF) {
            synchronized(lock) {
                runCatching { presetReverb?.enabled = false }
            }
            runCatching {
                player.setAuxEffectInfo(AuxEffectInfo(AuxEffectInfo.NO_AUX_EFFECT_ID, 0f))
            }
            _reverbSupported.value = true
            return
        }

        val applied = tryApplyReverb(player, preset, recreate = forceRecreate)
        if (!applied && !forceRecreate) {
            // Retry once with a fresh PresetReverb instance in case the native effect died or lost control.
            if (tryApplyReverb(player, preset, recreate = true)) return
        }
        if (!applied) {
            _reverbSupported.value = false
        }
    }

    private fun tryApplyReverb(
        player: ExoPlayer,
        preset: ReverbPreset,
        recreate: Boolean,
    ): Boolean {
        return synchronized(lock) {
            try {
                if (recreate) {
                    releaseReverbLocked()
                }
                val reverb = presetReverb ?: PresetReverb(0, 0).also { presetReverb = it }
                reverb.preset = preset.preset
                val enableResult = reverb.setEnabled(true)
                if (enableResult != AudioEffect.SUCCESS) {
                    Timber.tag(TAG).w("PresetReverb.setEnabled(true) returned status=%d", enableResult)
                    releaseReverbLocked()
                    return false
                }
                player.setAuxEffectInfo(AuxEffectInfo(reverb.id, 1f))
                _reverbSupported.value = true
                true
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Hardware preset reverb unavailable (recreate=%b)", recreate)
                releaseReverbLocked()
                false
            }
        }
    }

    private fun releaseReverbLocked() {
        try {
            presetReverb?.release()
        } catch (_: Exception) {
        }
        presetReverb = null
    }
}
