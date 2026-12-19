/*
 * Ariya (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.audiodsp

/**
 * A single parametric EQ band, matching the AutoEq / Equalizer APO filter model.
 */
data class ParametricEQBand(
    /** Center frequency in Hz. */
    val frequency: Double,
    /** Gain in dB. */
    val gain: Double,
    /** Q factor (bandwidth); defaults to the Butterworth-ish `sqrt(2)` used by AutoEq. */
    val q: Double = 1.41,
    /** Filter shape for this band. */
    val filterType: FilterType = FilterType.PK,
    /** Whether the band is active. */
    val enabled: Boolean = true,
)

/**
 * A complete parametric EQ configuration, typically parsed from an AutoEq
 * `...ParametricEQ.txt` preset. Kept free of serialization/Android dependencies so it
 * lives in the DSP module; the app maps its own persisted model onto this.
 */
data class ParametricEQ(
    /** Preamp gain in dB applied after the bands (used to keep output from clipping). */
    val preamp: Double,
    val bands: List<ParametricEQBand>,
    /** Free-form key/value lines captured from a preset file header. */
    val metadata: Map<String, String> = emptyMap(),
) {
    companion object {
        /** Upper bound on simultaneously processed bands. */
        const val MAX_BANDS = 20
    }
}
