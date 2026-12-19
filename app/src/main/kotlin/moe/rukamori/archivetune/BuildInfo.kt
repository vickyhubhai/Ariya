/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune
import com.ariya.music.BuildConfig

import moe.rukamori.archivetune.constants.UpdateChannel

internal val defaultUpdateChannel: UpdateChannel
    get() = UpdateChannel.STABLE

internal val currentBuildHash: String?
    get() = null

internal fun formatVersionName(
    versionName: String = BuildConfig.VERSION_NAME,
    buildHash: String? = currentBuildHash,
): String = listOfNotNull(versionName.takeIf { it.isNotBlank() }, buildHash).joinToString(" ")