/*
 * Ariya (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.audiodsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Frequency response of a [ParametricEQ] as the DSP will actually run it.
 *
 * The point of this file is honesty: an imported AutoEq profile is a list of numbers, and a
 * listener who picks a headphone deserves to see what those numbers do to the signal, not what
 * the lab's marketing curve looks like. Every value here comes from the same
 * [BiquadCoefficients] that [CustomEqualizerAudioProcessor] computes on its audio thread, under
 * the same eligibility rules (enabled bands only, at or below Nyquist, at most
 * [ParametricEQ.MAX_BANDS] of them), so the drawn curve is the curve that plays.
 *
 * Pure JVM: no Android, no player, nothing to stub in a test.
 */
object ParametricEqResponse {
    /** Sample rate used for plotting when the caller has no real output rate to report. */
    const val DEFAULT_PLOT_SAMPLE_RATE = 48_000

    private const val MIN_DB = -60.0
    private const val MAX_DB = 60.0

    /**
     * Magnitude in dB at [frequencyHz] for the bands of [eq] alone. The preamp is left out
     * because it is flat gain: a curve of the shaping reads better without it, and a listener
     * who wants the total can add it from the profile summary.
     */
    fun bandsDb(
        eq: ParametricEQ,
        frequencyHz: Double,
        sampleRate: Int = DEFAULT_PLOT_SAMPLE_RATE,
    ): Double = installedBands(eq, sampleRate).sumOf { band -> bandDb(band, frequencyHz, sampleRate) }

    /** Magnitude in dB at [frequencyHz] including [ParametricEQ.preamp]. */
    fun totalDb(
        eq: ParametricEQ,
        frequencyHz: Double,
        sampleRate: Int = DEFAULT_PLOT_SAMPLE_RATE,
    ): Double = bandsDb(eq, frequencyHz, sampleRate) + eq.preamp

    /** Band response of [eq] sampled at [frequencies]; the array is usually a [logGrid]. */
    fun bandsCurve(
        eq: ParametricEQ,
        frequencies: DoubleArray,
        sampleRate: Int = DEFAULT_PLOT_SAMPLE_RATE,
    ): DoubleArray {
        val bands = installedBands(eq, sampleRate)
        return DoubleArray(frequencies.size) { index ->
            bands.sumOf { band -> bandDb(band, frequencies[index], sampleRate) }
        }
    }

    /**
     * One band's magnitude in dB. A peaking band measures its requested gain at its own center
     * frequency and a shelf measures its requested gain an octave below or above its corner,
     * which is exactly what the tests check.
     */
    fun bandDb(
        band: ParametricEQBand,
        frequencyHz: Double,
        sampleRate: Int = DEFAULT_PLOT_SAMPLE_RATE,
    ): Double {
        val omega = 2.0 * PI * frequencyHz / sampleRate
        val coefficients = BiquadCoefficients.compute(sampleRate, band.frequency, band.gain, band.q, band.filterType).values
        return magnitudeDb(coefficients, omega)
    }

    /**
     * Frequencies to plot against: [pointsPerOctave] logarithmic steps from [startHz] up to the
     * smaller of [endHz] and Nyquist, so a curve never asks about a tone the device cannot make.
     */
    fun logGrid(
        sampleRate: Int = DEFAULT_PLOT_SAMPLE_RATE,
        startHz: Double = 20.0,
        endHz: Double = 20_000.0,
        pointsPerOctave: Int = 12,
    ): DoubleArray {
        val nyquist = sampleRate / 2.0
        val top = endHz.coerceAtMost(nyquist)
        val bottom = startHz.coerceIn(1.0, top)
        if (top <= bottom) return doubleArrayOf(bottom)
        val octaves = log10(top / bottom) / log10(2.0)
        val count = (octaves * pointsPerOctave.coerceAtLeast(1)).toInt() + 2
        val last = count - 1
        return DoubleArray(count) { index -> bottom * 2.0.pow(index * octaves / last) }
    }

    /** The bands [CustomEqualizerAudioProcessor] would install for [eq] at [sampleRate]. */
    fun installedBands(
        eq: ParametricEQ,
        sampleRate: Int = DEFAULT_PLOT_SAMPLE_RATE,
    ): List<ParametricEQBand> =
        eq.bands
            .filter { it.enabled }
            .filter { it.frequency in 1.0..(sampleRate / 2.0) }
            .take(ParametricEQ.MAX_BANDS)

    /** |H(e^jw)| of normalised coefficients `[b0, b1, b2, a1, a2]` (a0 == 1), in decibels. */
    private fun magnitudeDb(
        coefficients: DoubleArray,
        omega: Double,
    ): Double {
        if (coefficients.size < 5) return 0.0
        val cosW = cos(omega)
        val sinW = sin(omega)
        val cos2W = 2.0 * cosW * cosW - 1.0
        val sin2W = 2.0 * sinW * cosW

        val numeratorRe = coefficients[0] + coefficients[1] * cosW + coefficients[2] * cos2W
        val numeratorIm = -(coefficients[1] * sinW + coefficients[2] * sin2W)
        val denominatorRe = 1.0 + coefficients[3] * cosW + coefficients[4] * cos2W
        val denominatorIm = -(coefficients[3] * sinW + coefficients[4] * sin2W)

        val numerator = numeratorRe * numeratorRe + numeratorIm * numeratorIm
        val denominator = denominatorRe * denominatorRe + denominatorIm * denominatorIm
        if (numerator <= 0.0 || denominator <= 0.0) return MIN_DB
        return (20.0 * log10(sqrt(numerator / denominator))).coerceIn(MIN_DB, MAX_DB)
    }
}
