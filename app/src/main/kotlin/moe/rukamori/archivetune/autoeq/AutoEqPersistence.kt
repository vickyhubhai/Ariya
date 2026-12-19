/*
 * Ariya (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.autoeq

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.audiodsp.FilterType
import moe.rukamori.archivetune.audiodsp.ParametricEQ
import moe.rukamori.archivetune.audiodsp.ParametricEQBand
import moe.rukamori.archivetune.audiodsp.ParametricEQParser

/**
 * Ranges the AutoEq editor will let a listener set, and the ranges [ParametricEQParser.validate]
 * will accept, are the same on purpose: a slider that can be dragged somewhere the DSP would
 * refuse to run is a control that lies about what it does.
 */
object AutoEqLimits {
    const val MIN_PREAMP_DB = -24.0
    const val MAX_PREAMP_DB = 12.0
    const val MIN_GAIN_DB = -24.0
    const val MAX_GAIN_DB = 18.0
    const val MIN_FREQUENCY_HZ = 20.0
    const val MAX_FREQUENCY_HZ = 20_000.0
    const val MIN_Q = 0.1
    const val MAX_Q = 12.0

    /** Kept below [ParametricEQ.MAX_BANDS] so a hand-built band always fits the DSP's budget. */
    const val MAX_EDITOR_BANDS = ParametricEQ.MAX_BANDS

    fun clampPreamp(db: Double): Double = if (db.isFinite()) db.coerceIn(MIN_PREAMP_DB, MAX_PREAMP_DB) else 0.0

    fun clampGain(db: Double): Double = if (db.isFinite()) db.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB) else 0.0

    fun clampFrequency(hz: Double): Double = if (hz.isFinite()) hz.coerceIn(MIN_FREQUENCY_HZ, MAX_FREQUENCY_HZ) else 1_000.0

    fun clampQ(q: Double): Double = if (q.isFinite()) q.coerceIn(MIN_Q, MAX_Q) else 1.0
}

/** One band as stored: the numbers the DSP will run, plus whether the listener muted it. */
@Serializable
data class AutoEqBandDto(
    val frequencyHz: Double,
    val gainDb: Double,
    val q: Double,
    val filterType: String = FilterType.PK.name,
    val enabled: Boolean = true,
) {
    fun toBand(): ParametricEQBand? {
        if (!frequencyHz.isFinite() || !gainDb.isFinite() || !q.isFinite()) return null
        val type = FilterType.entries.firstOrNull { it.name == filterType } ?: return null
        return ParametricEQBand(
            frequency = frequencyHz,
            gain = gainDb,
            q = q,
            filterType = type,
            enabled = enabled,
        )
    }

    companion object {
        fun from(band: ParametricEQBand): AutoEqBandDto =
            AutoEqBandDto(
                frequencyHz = band.frequency,
                gainDb = band.gain,
                q = band.q,
                filterType = band.filterType.name,
                enabled = band.enabled,
            )
    }
}

/**
 * The correction a listener is running: which headphone it is for, the lab's own text, and the
 * overrides that make a hand-edited curve survive a restart.
 *
 * [labText] is the published `ParametricEQ.txt` verbatim, so re-applying the correction after a
 * reboot, an update or a cleared cache needs no network and no trust in stored numbers.
 * [bands] is null while the lab's filters run untouched and holds the full list the moment a band
 * is edited, muted or added - a partial diff would have to re-derive the lab curve to know what to
 * play, and the lab curve is right there in the same record.
 */
@Serializable
data class AutoEqProfileDto(
    val name: String,
    val source: String,
    val rig: String? = null,
    val encodedPath: String,
    val labText: String,
    val preampOverrideDb: Double? = null,
    val bands: List<AutoEqBandDto>? = null,
    val isCustom: Boolean = false,
    val selectedAtMillis: Long = 0L,
) {
    val formFactor: AutoEqFormFactor
        get() = entry.formFactor

    /** Round-trips with [AutoEqIndexParser]-produced paths, so a stored profile is also a list row. */
    val entry: AutoEqEntry
        get() = AutoEqEntry(name = name, source = source, rig = rig, encodedPath = encodedPath)

    fun hasHeadphoneSource(): Boolean = !encodedPath.startsWith("imported/")
}

/** A curve the listener saved under their own name, independent of any headphone. */
@Serializable
data class AutoEqSavedProfileDto(
    val id: String,
    val name: String,
    val profile: AutoEqProfileDto,
    val savedAtMillis: Long = 0L,
)

@Serializable
data class AutoEqSavedPayloadDto(
    val profiles: List<AutoEqSavedProfileDto> = emptyList(),
)

/** What the audio path needs: the curve to run, and what is wrong with it. */
data class ResolvedAutoEqProfile(
    val eq: ParametricEQ,
    /** Reasons the curve should not be trusted as-is, in the words [ParametricEQParser] used. */
    val problems: List<String>,
) {
    val isClean: Boolean
        get() = problems.isEmpty()

    /** True when running this would change the signal at all. */
    val shapesAudio: Boolean
        get() = eq.preamp != 0.0 || eq.bands.any { it.enabled && it.gain != 0.0 }
}

/** Reading and writing the stored records, and turning a record into a curve the DSP can run. */
object AutoEqCodec {
    val json: Json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun encode(profile: AutoEqProfileDto): String = runCatching { json.encodeToString(AutoEqProfileDto.serializer(), profile) }.getOrDefault("")

    /** Null on anything unreadable: a damaged record must not half-apply a curve. */
    fun decodeProfile(raw: String?): AutoEqProfileDto? {
        if (raw.isNullOrBlank()) return null
        val decoded = runCatching { json.decodeFromString(AutoEqProfileDto.serializer(), raw) }.getOrNull() ?: return null
        return decoded.takeIf { it.labText.isNotBlank() && it.name.isNotBlank() }
    }

    fun encodeSaved(profiles: List<AutoEqSavedProfileDto>): String =
        runCatching { json.encodeToString(AutoEqSavedPayloadDto.serializer(), AutoEqSavedPayloadDto(profiles)) }.getOrDefault("")

    fun decodeSaved(raw: String?): List<AutoEqSavedProfileDto> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(AutoEqSavedPayloadDto.serializer(), raw) }.getOrNull()?.profiles.orEmpty()
    }

    /**
     * The curve to hand to the DSP: the lab's filters, or the listener's own list when they have
     * edited it, with the preamp override on top when there is one.
     *
     * Bands that do not survive [AutoEqBandDto.toBand] are dropped rather than guessed at, and the
     * result is validated the way a freshly downloaded profile is, so an edited curve is judged by
     * the same rules as a published one.
     */
    fun resolve(profile: AutoEqProfileDto): ResolvedAutoEqProfile {
        val lab = ParametricEQParser.parseText(profile.labText)
        // A stored band list is used exactly as stored, even when it is empty: a listener who
        // deleted every band asked for no bands, and quietly getting the lab curve back would
        // be a surprise they cannot see.
        val bands = profile.bands?.mapNotNull(AutoEqBandDto::toBand) ?: lab.bands
        val preamp = profile.preampOverrideDb?.takeIf { it.isFinite() }?.let { AutoEqLimits.clampPreamp(it) } ?: lab.preamp
        val eq = lab.copy(preamp = preamp, bands = bands.take(AutoEqLimits.MAX_EDITOR_BANDS))
        val problems = ParametricEQParser.validate(eq).toMutableList()
        AutoEqProfiles.headroomWarning(eq)?.let(problems::add)
        return ResolvedAutoEqProfile(eq = eq, problems = problems)
    }

    /** Snapshot the currently running curve into an editable record, keeping the lab text as its origin. */
    fun editableCopy(
        profile: AutoEqProfileDto,
        change: (AutoEqProfileDto) -> AutoEqProfileDto,
    ): AutoEqProfileDto {
        val resolved = resolve(profile)
        return change(
            profile.copy(
                bands = resolved.eq.bands.map(AutoEqBandDto::from),
                preampOverrideDb = resolved.eq.preamp,
            ),
        ).copy(isCustom = true)
    }

    /** Back to the lab's published filters and preamp, dropping every hand edit. */
    fun resetToLab(profile: AutoEqProfileDto): AutoEqProfileDto = profile.copy(preampOverrideDb = null, bands = null, isCustom = false)
}
