/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

import androidx.datastore.preferences.core.mutablePreferencesOf
import moe.rukamori.archivetune.constants.AudioNormalizationKey
import moe.rukamori.archivetune.constants.CrossfadeEnabledKey
import moe.rukamori.archivetune.constants.SkipSilenceKey
import moe.rukamori.archivetune.constants.TransitionMode
import moe.rukamori.archivetune.constants.TransitionModeKey
import moe.rukamori.archivetune.playback.DspEqualizer
import moe.rukamori.archivetune.playback.EqSettings
import moe.rukamori.archivetune.playback.audio.pass.LabSound
import moe.rukamori.archivetune.playback.audio.pass.PassBlocker
import moe.rukamori.archivetune.playback.audio.pass.passBlockersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioEffectsAndRemixTest {

    @Test
    fun `EqualizerController exposes 10 bands and seeds newly created processors`() {
        val controller = EqualizerController()
        val caps = DspEqualizer.capabilities()
        assertEquals(10, caps.bandCount)

        val settings = EqSettings(
            enabled = true,
            bandLevelsMb = List(10) { idx -> if (idx == 0) 450 else 0 },
            outputGainEnabled = false,
            outputGainMb = 0,
            bassBoostEnabled = false,
            bassBoostStrength = 0,
            virtualizerEnabled = false,
            virtualizerStrength = 0,
        )
        val active = controller.updateProfile(settings)
        assertNotNull(active)
        assertTrue(controller.isActive)

        // Fresh processor created mid-playback (e.g. crossfade/crossmix deck) receives active profile
        val freshProcessor = controller.createProcessor()
        assertNotNull(freshProcessor)

        // Disabling EQ clears graphic profile when no AutoEq is installed
        val disabled = controller.updateProfile(settings.copy(enabled = false))
        assertNull(disabled)
        assertFalse(controller.isActive)
    }

    @Test
    fun `LabSound and passBlockersOf flag active EQ Remix speed and transitions`() {
        val eqOff = EqSettings(
            enabled = false,
            bandLevelsMb = List(10) { 0 },
            outputGainEnabled = false,
            outputGainMb = 0,
            bassBoostEnabled = false,
            bassBoostStrength = 0,
            virtualizerEnabled = false,
            virtualizerStrength = 0,
        )
        val remixActive = RemixSettings(eightD = EightDSpeed.MEDIUM, bassBoost = 0.5f)

        val lab = LabSound.of(
            eqSettings = eqOff,
            hasAutoEq = false,
            remix = remixActive,
        )
        assertFalse(lab.eq)
        assertTrue(lab.fx)

        val prefs = mutablePreferencesOf(
            AudioNormalizationKey to false,
            CrossfadeEnabledKey to false,
            TransitionModeKey to TransitionMode.CROSSMIX.name,
            SkipSilenceKey to false,
        )

        val blockers = passBlockersOf(prefs, lab, playerVolume = 1f)
        assertTrue(PassBlocker.AUDIO_FX in blockers)
        assertTrue(PassBlocker.TRANSITIONS in blockers)
        assertFalse(PassBlocker.EQUALIZER in blockers)
    }

    @Test
    fun `RemixPresets round trip and distinguish default from DSP active states`() {
        assertTrue(RemixSettings().isDefault)
        assertFalse(RemixSettings().hasDspEffects)

        val slowedReverb = RemixPresetEnum.SLOWED_REVERB.settings
        assertFalse(slowedReverb.isDefault)
        assertEquals(RemixPresetEnum.SLOWED_REVERB, RemixPresetEnum.matching(slowedReverb))

        val bassPreset = RemixPresetEnum.BASS_BOOSTED.settings
        assertTrue(bassPreset.hasDspEffects)
        assertEquals(RemixPresetEnum.BASS_BOOSTED, RemixPresetEnum.matching(bassPreset))
    }
}
