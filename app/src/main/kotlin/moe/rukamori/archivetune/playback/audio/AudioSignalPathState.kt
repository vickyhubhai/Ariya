/*
 * Ariya (2026) | Modified from YumaPlayer & OpenTune
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

import androidx.compose.runtime.Immutable
import moe.rukamori.archivetune.playback.EqSettings
import moe.rukamori.archivetune.playback.audio.pass.AudioPass

@Immutable
data class AudioSignalPathState(
    val source: SourceStage = SourceStage(),
    val decoder: DecoderStage = DecoderStage(),
    val resampler: ResamplerStage = ResamplerStage(),
    val dsp: DspStage = DspStage(),
    val output: OutputDeviceStage = OutputDeviceStage(),
) {
    @Immutable
    data class SourceStage(
        val codec: String = "",
        val mimeType: String = "",
        val bitrateBps: Int = 0,
        val measuredBitrateKbps: Int? = null,
        val sampleRateHz: Int = 0,
        val bitsPerSample: Int = 0,
        val channels: Int = 0,
        val isLossless: Boolean = false,
        val sourceProvider: String = "",
        val pcmKbps: Long = 0L,
        val selectionDetail: String? = null,
    )

    @Immutable
    data class DecoderStage(
        val sampleRateHz: Int = 0,
        val bitDepth: Int = 0,
        val isFloat: Boolean = false,
        val channels: Int = 0,
        val decoderName: String = "",
        val decoderOutputLabel: String = "",
        val isOffload: Boolean = false,
    )

    enum class ResamplerType {
        NONE,
        SINC,
        ANDROID_MIXER,
    }

    @Immutable
    data class ResamplerStage(
        val isActive: Boolean = false,
        val inputSampleRateHz: Int = 0,
        val outputSampleRateHz: Int = 0,
        val resamplerType: ResamplerType = ResamplerType.NONE,
        val isDithered: Boolean = false,
        val isFloatOutput: Boolean = false,
        val filterTaps: Int = 0,
        val stopbandDb: Int = 0,
    )

    enum class DspProcessor {
        CUSTOM_EQ,
        STAGE,
        SPATIAL,
        REVERB,
        LOUDNESS,
        EIGHT_D,
        CROSSMIX,
        NORMALIZATION,
    }

    @Immutable
    data class DspStage(
        val activeProcessors: List<DspProcessor> = emptyList(),
        val isBitPerfect: Boolean = true,
        val pcmFormatLabel: String = "16-bit PCM",
        val speed: Float = 1f,
        val pitch: Float = 1f,
        val isNormalizationEnabled: Boolean = false,
        val loudnessGainDb: Float? = null,
        val isDithered: Boolean = false,
        val isSystemEffectsOpen: Boolean = false,
        val bufferMs: Int = 0,
        val bufferFrames: Int = 0,
    )

    enum class OutputDeviceKind {
        USB_DAC,
        WIRED,
        BLUETOOTH,
        SPEAKER,
        HDMI,
    }

    enum class OutputPathMode {
        ANDROID_MIXER,
        BIT_PERFECT_MIXER,
    }

    @Immutable
    data class OutputDeviceStage(
        val deviceName: String = "",
        val deviceKind: OutputDeviceKind = OutputDeviceKind.SPEAKER,
        val outputMode: OutputPathMode = OutputPathMode.ANDROID_MIXER,
        val passStatus: AudioPass.Status = AudioPass.Status.Off,
        val sampleRateHz: Int = 0,
        val bitDepth: Int = 0,
        val isFloat: Boolean = false,
        val isBitPerfect: Boolean = false,
        val audioTrackEncodingLabel: String = "",
        val mixerSampleRateHz: Int = 0,
        val isCasting: Boolean = false,
        val castDeviceName: String = "",
    )

    companion object {
        /**
         * Only reports processing that is attached to the live chain. A saved setting alone is
         * not enough: the DSP processor may be detached, a session effect may have failed to
         * open, and hardware reverb may be unavailable on this device.
         */
        internal fun activeProcessors(
            equalizerActive: Boolean,
            remixAttached: Boolean,
            reverbSupported: Boolean,
            virtualizerAvailable: Boolean,
            bassBoostAvailable: Boolean,
            loudnessEnhancerAvailable: Boolean,
            remix: RemixSettings,
            eq: EqSettings,
            isMixing: Boolean,
            normalizeAudio: Boolean,
            isPassPlaying: Boolean,
        ): List<DspProcessor> = buildList {
            if (equalizerActive) add(DspProcessor.CUSTOM_EQ)
            if ((remixAttached && remix.space3D != Space3DMode.OFF) ||
                (virtualizerAvailable && eq.virtualizerEnabled)
            ) {
                add(DspProcessor.SPATIAL)
            }
            if (remixAttached && reverbSupported && remix.reverb != ReverbPreset.OFF) {
                add(DspProcessor.REVERB)
            }
            if ((remixAttached && remix.bassBoost > 0f) ||
                (bassBoostAvailable && eq.bassBoostEnabled) ||
                (loudnessEnhancerAvailable && eq.outputGainEnabled)
            ) {
                add(DspProcessor.LOUDNESS)
            }
            if (remixAttached && remix.eightD != EightDSpeed.OFF) add(DspProcessor.EIGHT_D)
            if (isMixing) add(DspProcessor.CROSSMIX)
            if (normalizeAudio && !isPassPlaying) add(DspProcessor.NORMALIZATION)
        }
    }
}
