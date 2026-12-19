/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.update

import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PlayUpdateStatus {
    data object Idle : PlayUpdateStatus
    data object Checking : PlayUpdateStatus
    data object UpdateAvailable : PlayUpdateStatus
    data class Downloading(val bytesDownloaded: Long, val totalBytesToDownload: Long) : PlayUpdateStatus
    data object Downloaded : PlayUpdateStatus
    data object Failed : PlayUpdateStatus
    data object Canceled : PlayUpdateStatus
}

class InAppUpdateCoordinator(
    activity: ComponentActivity,
) {
    val status: StateFlow<PlayUpdateStatus> = MutableStateFlow<PlayUpdateStatus>(PlayUpdateStatus.Idle).asStateFlow()

    fun register(launcher: ActivityResultLauncher<IntentSenderRequest>) {}
    fun unregister() {}
    fun checkForUpdate(force: Boolean = false) {}
    fun onResume() {}
    fun completeUpdate() {}
}

