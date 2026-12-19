/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.audio

import moe.rukamori.archivetune.playback.EqSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSignalPathActiveProcessorsTest {
    private val flatEq =
        EqSettings(
            enabled = false,
            bandLevelsMb = emptyList(),
            outputGainEnabled = false,
            outputGainMb = 0,
            bassBoostEnabled = false,
            bassBoostStrength = 0,
            virtualizerEnabled = false,
            virtualizerStrength = 0,
        )

    private fun resolve(
        equalizerActive: Boolean = false,
        remixAttached: Boolean = false,
        reverbSupported: Boolean = true,
        virtualizerAvailable: Boolean = false,
        bassBoostAvailable: Boolean = false,
        loudnessEnhancerAvailable: Boolean = false,
        remix: RemixSettings = RemixSettings(),
        eq: EqSettings = flatEq,
        isMixing: Boolean = false,
        normalizeAudio: Boolean = false,
        isPassPlaying: Boolean = false,
    ) = AudioSignalPathState.activeProcessors(
        equalizerActive = equalizerActive,
        remixAttached = remixAttached,
        reverbSupported = reverbSupported,
        virtualizerAvailable = virtualizerAvailable,
        bassBoostAvailable = bassBoostAvailable,
        loudnessEnhancerAvailable = loudnessEnhancerAvailable,
        remix = remix,
        eq = eq,
        isMixing = isMixing,
        normalizeAudio = normalizeAudio,
        isPassPlaying = isPassPlaying,
    )

    @Test
    fun `saved effects are not reported when their processor or session is not live`() {
        val savedOnly =
            RemixSettings(
                reverb = ReverbPreset.LARGE_HALL,
                bassBoost = 0.8f,
                eightD = EightDSpeed.MEDIUM,
                space3D = Space3DMode.FAST,
            )

        assertTrue(resolve(remix = savedOnly).isEmpty())
        assertTrue(
            resolve(
                equalizerActive = false,
                virtualizerAvailable = false,
                bassBoostAvailable = false,
                loudnessEnhancerAvailable = false,
                eq = flatEq.copy(enabled = true, virtualizerEnabled = true, bassBoostEnabled = true),
            ).isEmpty(),
        )
    }

    @Test
    fun `live processors are listed in signal order`() {
        val remix =
            RemixSettings(
                reverb = ReverbPreset.PLATE,
                bassBoost = 0.5f,
                eightD = EightDSpeed.SLOW,
                space3D = Space3DMode.MEDIUM,
            )
        val eq =
            flatEq.copy(
                enabled = true,
                virtualizerEnabled = true,
                outputGainEnabled = true,
            )

        assertEquals(
            listOf(
                AudioSignalPathState.DspProcessor.CUSTOM_EQ,
                AudioSignalPathState.DspProcessor.SPATIAL,
                AudioSignalPathState.DspProcessor.REVERB,
                AudioSignalPathState.DspProcessor.LOUDNESS,
                AudioSignalPathState.DspProcessor.EIGHT_D,
                AudioSignalPathState.DspProcessor.CROSSMIX,
            ),
            resolve(
                equalizerActive = true,
                remixAttached = true,
                reverbSupported = true,
                virtualizerAvailable = true,
                bassBoostAvailable = true,
                loudnessEnhancerAvailable = true,
                remix = remix,
                eq = eq,
                isMixing = true,
            ),
        )
    }

    @Test
    fun `unavailable reverb and pass playback are not reported as active`() {
        val resolved =
            resolve(
                remixAttached = true,
                reverbSupported = false,
                remix = RemixSettings(reverb = ReverbPreset.LARGE_ROOM),
                normalizeAudio = true,
                isPassPlaying = true,
            )

        assertTrue(resolved.isEmpty())
    }
}
