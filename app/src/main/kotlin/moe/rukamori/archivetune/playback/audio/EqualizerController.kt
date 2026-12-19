/*
 * Ariya (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(UnstableApi::class)

package moe.rukamori.archivetune.playback.audio

import androidx.media3.common.util.UnstableApi
import javax.inject.Inject
import javax.inject.Singleton
import moe.rukamori.archivetune.audiodsp.CustomEqualizerAudioProcessor
import moe.rukamori.archivetune.audiodsp.FilterType
import moe.rukamori.archivetune.audiodsp.ParametricEQ
import moe.rukamori.archivetune.audiodsp.ParametricEQBand
import moe.rukamori.archivetune.playback.DspEqualizer
import moe.rukamori.archivetune.playback.EqSettings

/**
 * Device-independent owner of the equalizer configuration. Unlike the removed
 * `android.media.audiofx.Equalizer`, shaping happens in [CustomEqualizerAudioProcessor]
 * instances that live inside each [androidx.media3.exoplayer.ExoPlayer]'s audio chain, so
 * the EQ behaves identically on every device and output path.
 *
 * Two things can ask for shaping, and only one of them gets the audio:
 *
 *  - the ten-band graphic sliders, kept as [EqSettings] in preferences and mapped onto fixed
 *    centers by [buildProfile], and
 *  - a parametric curve, published by AutoEq or imported by the listener, handed over by
 *    [updateParametricProfile].
 *
 * The parametric curve wins while it runs, because a headphone correction is expressed in the
 * filters the lab measured for that headphone and re-expressing it as ten graphic bands would
 * change it. The two never fight: whichever one is active is what [activeProfile] returns, and
 * the service pushes that single answer to every live processor.
 *
 * The controller keeps configuration only (never a player reference, so it is safe as a
 * [Singleton]) and hands freshly built processors a copy of it through [createProcessor].
 */
@Singleton
class EqualizerController
    @Inject
    constructor() {
        @Volatile
        private var graphicProfile: ParametricEQ? = null

        @Volatile
        private var parametricProfile: ParametricEQ? = null

        /** True when a non-transparent profile is currently active. */
        val isActive: Boolean
            get() = activeProfile() != null

        /**
         * The profile that shapes audio right now: the parametric correction when one is running,
         * otherwise the graphic bands. Null means the processors pass audio through untouched.
         */
        fun activeProfile(): ParametricEQ? = parametricProfile ?: graphicProfile

        /**
         * Build a processor for a new player and seed it with the active profile so a deck
         * created mid-playback (for example a crossfade standby player) starts equalized.
         */
        fun createProcessor(): CustomEqualizerAudioProcessor {
            val processor = CustomEqualizerAudioProcessor()
            activeProfile()?.let(processor::applyProfile)
            return processor
        }

        /**
         * Recompute the graphic profile from [settings] and remember it. Returns the profile the
         * service should push to live processors, which is the active one rather than the graphic
         * one: a running parametric correction is not displaced by a slider edit.
         */
        fun updateProfile(settings: EqSettings): ParametricEQ? {
            graphicProfile =
                if (settings.enabled && settings.bandLevelsMb.any { it != 0 }) {
                    buildProfile(settings)
                } else {
                    null
                }
            return activeProfile().also(ParametricEqNative::publishProfile)
        }

        /**
         * Install [profile] as the parametric correction, or clear it when it is `null` or shapes
         * nothing. Returns the profile the service should push to live processors.
         */
        fun updateParametricProfile(profile: ParametricEQ?): ParametricEQ? {
            parametricProfile = profile?.takeIf { it.shapesAudio() }
            return activeProfile().also(ParametricEqNative::publishProfile)
        }

        /** Apply [profile] to [processor], disabling shaping when it is `null`. */
        fun applyTo(
            processor: CustomEqualizerAudioProcessor,
            profile: ParametricEQ?,
        ) {
            if (profile != null) processor.applyProfile(profile) else processor.disable()
        }

        private fun buildProfile(settings: EqSettings): ParametricEQ {
            val levels = DspEqualizer.resampleLevelsMb(settings.bandLevelsMb)
            val bands =
                levels.mapIndexed { index, levelMb ->
                    ParametricEQBand(
                        frequency = DspEqualizer.CENTER_FREQ_HZ[index].toDouble(),
                        gain = levelMb.coerceIn(DspEqualizer.MIN_LEVEL_MB, DspEqualizer.MAX_LEVEL_MB) / 100.0,
                        q = DspEqualizer.BAND_Q,
                        filterType = FilterType.PK,
                    )
                }
            return ParametricEQ(preamp = 0.0, bands = bands)
        }

        /**
         * Whether a profile would alter the signal. A profile whose bands are all muted or flat and
         * whose preamp is unity is a pass-through, and installing one would needlessly take the
         * audio chain through the float path.
         */
        private fun ParametricEQ.shapesAudio(): Boolean = preamp != 0.0 || bands.any { it.enabled && it.gain != 0.0 }
    }
