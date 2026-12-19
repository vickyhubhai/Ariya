/*
 * Ariya (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback

/**
 * Fixed configuration for the device-independent parametric equalizer that replaces the
 * old `android.media.audiofx.Equalizer`. Because the DSP runs entirely in the app's audio
 * chain, the band count, center frequencies and level range are constants rather than
 * hardware capabilities, so every device exposes the same ten-band graphic EQ.
 *
 * The center frequencies follow the classic ten-band ISO layout; levels are stored in
 * millibels (1/100 dB) to reuse the existing `EqualizerBandLevelsMbKey` preference and the
 * saved user profiles unchanged.
 */
object DspEqualizer {
    const val BAND_COUNT = 10

    /** Band center frequencies in Hz, matching the [BAND_COUNT] sliders. */
    val CENTER_FREQ_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    const val MIN_LEVEL_MB = -1500
    const val MAX_LEVEL_MB = 1500

    /** Q factor for the graphic peaking bands. */
    const val BAND_Q = 1.0

    /**
     * Built-in preset curves, replacing the per-device hardware presets. Each curve holds
     * exactly [BAND_COUNT] levels in millibels applied at [CENTER_FREQ_HZ].
     */
    val PRESETS: List<Pair<String, List<Int>>> =
        listOf(
            "Bass boost" to listOf(600, 500, 400, 200, 0, 0, -100, -100, -100, -100),
            "Rock" to listOf(500, 400, 200, 0, -200, -200, 0, 300, 400, 500),
            "Pop" to listOf(-100, 0, 200, 400, 400, 200, 0, -100, 0, 200),
            "Jazz" to listOf(300, 200, 100, 0, -100, 0, 100, 200, 300, 400),
            "Classical" to listOf(300, 200, 100, 0, 0, 0, 100, 200, 300, 400),
            "Vocal" to listOf(-200, -100, 0, 200, 400, 400, 200, 0, -100, -200),
            "Treble boost" to listOf(-100, -100, -100, 0, 0, 200, 400, 500, 600, 600),
        )

    /** Capabilities advertised to the existing equalizer UI; constant on every device. */
    fun capabilities(): EqCapabilities =
        EqCapabilities(
            bandCount = BAND_COUNT,
            minBandLevelMb = MIN_LEVEL_MB,
            maxBandLevelMb = MAX_LEVEL_MB,
            centerFreqHz = CENTER_FREQ_HZ,
            systemPresets = PRESETS.map { it.first },
        )

    /** Linear resample of stored levels onto the fixed [BAND_COUNT] bands by index. */
    fun resampleLevelsMb(levelsMb: List<Int>): List<Int> {
        if (levelsMb.isEmpty()) return List(BAND_COUNT) { 0 }
        if (levelsMb.size == BAND_COUNT) return levelsMb
        val lastIndex = levelsMb.lastIndex.toFloat().coerceAtLeast(1f)
        return List(BAND_COUNT) { i ->
            val pos = i.toFloat() * lastIndex / (BAND_COUNT - 1).toFloat()
            val lo = kotlin.math.floor(pos).toInt().coerceIn(0, levelsMb.lastIndex)
            val hi = kotlin.math.ceil(pos).toInt().coerceIn(0, levelsMb.lastIndex)
            val t = (pos - lo.toFloat()).coerceIn(0f, 1f)
            (levelsMb[lo] + ((levelsMb[hi] - levelsMb[lo]) * t)).toInt()
        }
    }
}
