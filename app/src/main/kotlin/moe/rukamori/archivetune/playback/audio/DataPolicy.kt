/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Data saver policy adapted for Ariya
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.audio

import moe.rukamori.archivetune.constants.DataSaver

object DataPolicy {
    fun decide(setting: DataSaver, metered: Boolean, systemSaver: Boolean): Boolean = when (setting) {
        DataSaver.OFF -> false
        DataSaver.MOBILE -> metered || systemSaver
        DataSaver.ALWAYS -> true
    }

    fun fromLegacyLowData(enabled: Boolean): DataSaver =
        if (enabled) DataSaver.MOBILE else DataSaver.OFF
}
