/*
 * Ariya (2026) | by Vicky
 * LastWave-Native (GPL-3.0) ReplayGain loudness normalization adaptation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.audio

import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import kotlin.math.log10
import kotlin.math.pow

enum class ReplayGainMode {
    TRACK,
    ALBUM,
}

data class ReplayGainTags(
    val trackGainDb: Float? = null,
    val albumGainDb: Float? = null,
    val trackPeak: Float? = null,
    val albumPeak: Float? = null,
) {
    val hasGain: Boolean get() = trackGainDb != null || albumGainDb != null
}

/**
 * Parses ReplayGain 1.0/2.0 tags embedded in local FLAC/Ogg/Opus/MP3/M4A files via Media3 [Format]
 * metadata and computes peak-guarded gain adjustments aligned to YouTube Music's -14 LUFS target.
 */
object LoudnessNormalizer {
    private const val KEY_TRACK_GAIN = "REPLAYGAIN_TRACK_GAIN"
    private const val KEY_ALBUM_GAIN = "REPLAYGAIN_ALBUM_GAIN"
    private const val KEY_TRACK_PEAK = "REPLAYGAIN_TRACK_PEAK"
    private const val KEY_ALBUM_PEAK = "REPLAYGAIN_ALBUM_PEAK"

    const val TARGET_LUFS = -14f
    private const val REPLAYGAIN_REFERENCE_LUFS = -18f
    const val GAIN_CLAMP_DB = 15f

    fun parseDbString(value: String?): Float? {
        if (value.isNullOrBlank()) return null
        var text = value.trim().lowercase()
        if (text.endsWith("db")) text = text.removeSuffix("db").trim()
        val parsed = text.toFloatOrNull() ?: return null
        if (!parsed.isFinite() || parsed < -51f || parsed > 51f) return null
        return parsed
    }

    fun parsePeakString(value: String?): Float? {
        if (value.isNullOrBlank()) return null
        val text = value.trim()
        if (text.lowercase().endsWith("db")) {
            val db = parseDbString(text) ?: return null
            val linear = 10f.pow(db / 20f)
            return linear.takeIf { it.isFinite() && it > 0f && it <= 100f }
        }
        val linear = text.toFloatOrNull() ?: return null
        return linear.takeIf { it.isFinite() && it > 0f && it <= 100f }
    }

    fun parseFromMap(tags: Map<String, String>): ReplayGainTags {
        if (tags.isEmpty()) return ReplayGainTags()
        val normalized = HashMap<String, String>(tags.size)
        for ((key, value) in tags) {
            val clean = key.trim().uppercase()
            if (clean.isNotEmpty() && !normalized.containsKey(clean)) {
                normalized[clean] = value
            }
        }
        return ReplayGainTags(
            trackGainDb = parseDbString(normalized[KEY_TRACK_GAIN]),
            albumGainDb = parseDbString(normalized[KEY_ALBUM_GAIN]),
            trackPeak = parsePeakString(normalized[KEY_TRACK_PEAK]),
            albumPeak = parsePeakString(normalized[KEY_ALBUM_PEAK]),
        )
    }

    @UnstableApi
    fun parseFromFormat(format: Format?): ReplayGainTags {
        val metadata = format?.metadata ?: return ReplayGainTags()
        if (metadata.length() == 0) return ReplayGainTags()
        val tags = HashMap<String, String>()
        for (index in 0 until metadata.length()) {
            when (val entry = metadata.get(index)) {
                is VorbisComment -> {
                    val key = entry.key.trim()
                    if (key.isNotEmpty() && !tags.containsKey(key)) {
                        tags[key] = entry.value
                    }
                }
                is TextInformationFrame -> {
                    val key = if (entry.id == "TXXX") entry.description.orEmpty() else entry.id
                    val value = entry.values.firstOrNull().orEmpty()
                    if (key.isNotBlank() && value.isNotBlank() && !tags.containsKey(key)) {
                        tags[key] = value
                    }
                }
            }
        }
        return parseFromMap(tags)
    }

    fun gainForTags(
        tags: ReplayGainTags?,
        mode: ReplayGainMode = ReplayGainMode.TRACK,
        preampDb: Float = 0f,
    ): Float? {
        if (tags == null || !tags.hasGain) return null
        val selectedGain = when (mode) {
            ReplayGainMode.ALBUM -> tags.albumGainDb ?: tags.trackGainDb
            ReplayGainMode.TRACK -> tags.trackGainDb ?: tags.albumGainDb
        } ?: return null
        val selectedPeak = when (mode) {
            ReplayGainMode.ALBUM -> tags.albumPeak ?: tags.trackPeak
            ReplayGainMode.TRACK -> tags.trackPeak ?: tags.albumPeak
        }
        val safePreamp = if (preampDb.isFinite()) preampDb.coerceIn(-12f, 12f) else 0f
        val referenceOffset = TARGET_LUFS - REPLAYGAIN_REFERENCE_LUFS
        val clampedDb = (selectedGain + referenceOffset + safePreamp).coerceIn(-GAIN_CLAMP_DB, GAIN_CLAMP_DB)
        return applyPeakGuard(clampedDb, selectedPeak)
    }

    fun applyPeakGuard(
        gainDb: Float,
        peakLinear: Float?,
    ): Float {
        if (!gainDb.isFinite()) return 0f
        val peak = peakLinear?.takeIf { it.isFinite() && it > 0f } ?: return gainDb
        val ceilingDb = 20f * log10(1f / peak)
        return if (ceilingDb.isFinite()) minOf(gainDb, ceilingDb) else gainDb
    }

    fun linearFactorFromFormat(
        format: Format?,
        mode: ReplayGainMode = ReplayGainMode.TRACK,
    ): Float? {
        val tags = parseFromFormat(format)
        val gainDb = gainForTags(tags, mode) ?: return null
        val rawFactor = 10f.pow(gainDb / 20f)
        return rawFactor
            .takeIf { it.isFinite() }
            ?.coerceIn(
                AudioPolicyConstants.MIN_AUDIO_NORMALIZATION_FACTOR,
                AudioPolicyConstants.MAX_AUDIO_NORMALIZATION_FACTOR,
            )
    }
}
