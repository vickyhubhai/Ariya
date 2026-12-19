/*
 * Ariya (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.audiodsp

/**
 * Parametric filter band kinds, using the AutoEq / Equalizer APO naming so imported
 * `ParametricEQ.txt` profiles can be parsed verbatim.
 *
 * The real-time [CustomEqualizerAudioProcessor] shapes audio with all five shapes.
 * [LPQ] and [HPQ] are resonant filters, so [ParametricEQBand.gain] is not part of their
 * response, matching Equalizer APO's own handling of those lines.
 */
enum class FilterType {
    /** Peaking filter - boosts or cuts around a center frequency. */
    PK,

    /** Low-shelf filter - affects frequencies below the cutoff. */
    LSC,

    /** High-shelf filter - affects frequencies above the cutoff. */
    HSC,

    /** Low-pass filter - attenuates frequencies above the cutoff. */
    LPQ,

    /** High-pass filter - attenuates frequencies below the cutoff. */
    HPQ,
}
