/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Dolby codec naming adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.audio

object DolbyCodec {
    val MIMES = setOf("audio/ac3", "audio/eac3", "audio/eac3-joc", "audio/ac4")

    fun isDolby(mimeType: String?, codec: String?): Boolean {
        val m = mimeType?.lowercase().orEmpty()
        val c = codec?.lowercase().orEmpty()
        return m in MIMES || c.contains("ac3") || c.contains("ac4") || c.contains("ec3") || c.contains("eac3")
    }

    fun isAc4(mimeType: String?, codec: String?): Boolean =
        mimeType?.lowercase() == "audio/ac4" || codec?.lowercase()?.contains("ac4") == true

    fun isUnplayable(mimeType: String?, codec: String?): Boolean = isAc4(mimeType, codec)

    fun nameFor(mimeType: String?, codec: String?): String? {
        if (!isDolby(mimeType, codec)) return null
        val c = codec?.lowercase().orEmpty()
        val m = mimeType?.lowercase().orEmpty()
        return when {
            isAc4(mimeType, codec) -> "Dolby AC-4"
            c.contains("joc") || m.contains("joc") -> "Dolby Atmos (E-AC-3 JOC)"
            c.startsWith("eac3") || c.startsWith("ec3") || m == "audio/eac3" -> "Dolby Digital Plus (E-AC-3)"
            else -> "Dolby Digital (AC-3)"
        }
    }
}
