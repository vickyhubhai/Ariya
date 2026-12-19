/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.update

import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallState
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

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
    private val appUpdateManager: AppUpdateManager = AppUpdateManagerFactory.create(activity)
    private val _status = MutableStateFlow<PlayUpdateStatus>(PlayUpdateStatus.Idle)
    val status: StateFlow<PlayUpdateStatus> = _status.asStateFlow()

    private var updateLauncher: ActivityResultLauncher<IntentSenderRequest>? = null
    private var hasPromptedUpdate = false

    private val installStateUpdatedListener = InstallStateUpdatedListener { state: InstallState ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                _status.value = PlayUpdateStatus.Downloading(
                    bytesDownloaded = state.bytesDownloaded(),
                    totalBytesToDownload = state.totalBytesToDownload(),
                )
            }
            InstallStatus.DOWNLOADED -> {
                _status.value = PlayUpdateStatus.Downloaded
            }
            InstallStatus.FAILED -> {
                _status.value = PlayUpdateStatus.Failed
            }
            InstallStatus.CANCELED -> {
                _status.value = PlayUpdateStatus.Canceled
            }
            else -> {}
        }
    }

    fun register(launcher: ActivityResultLauncher<IntentSenderRequest>) {
        this.updateLauncher = launcher
        appUpdateManager.registerListener(installStateUpdatedListener)
    }

    fun unregister() {
        appUpdateManager.unregisterListener(installStateUpdatedListener)
        this.updateLauncher = null
    }

    fun checkForUpdate(force: Boolean = false) {
        if (hasPromptedUpdate && !force) return
        _status.value = PlayUpdateStatus.Checking

        appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
            if (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE) {
                val priority = info.updatePriority()
                val isHighPriority = priority >= 4

                val updateType = if (isHighPriority && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                    AppUpdateType.IMMEDIATE
                } else if (info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) {
                    AppUpdateType.FLEXIBLE
                } else if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                    AppUpdateType.IMMEDIATE
                } else {
                    null
                }

                if (updateType != null) {
                    hasPromptedUpdate = true
                    _status.value = PlayUpdateStatus.UpdateAvailable
                    startUpdateFlow(info, updateType)
                } else {
                    _status.value = PlayUpdateStatus.Idle
                }
            } else {
                _status.value = PlayUpdateStatus.Idle
            }
        }.addOnFailureListener { error ->
            Timber.tag("PlayUpdate").w(error, "Failed to check for Google Play in-app update")
            _status.value = PlayUpdateStatus.Idle
        }
    }

    fun onResume() {
        appUpdateManager.appUpdateInfo.addOnSuccessListener { info ->
            if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
                startUpdateFlow(info, AppUpdateType.IMMEDIATE)
            } else if (info.installStatus() == InstallStatus.DOWNLOADED) {
                _status.value = PlayUpdateStatus.Downloaded
            }
        }.addOnFailureListener { error ->
            Timber.tag("PlayUpdate").w(error, "Failed to query Play update info on resume")
        }
    }

    private fun startUpdateFlow(info: AppUpdateInfo, updateType: Int) {
        val launcher = updateLauncher ?: return
        runCatching {
            appUpdateManager.startUpdateFlowForResult(
                info,
                launcher,
                AppUpdateOptions.defaultOptions(updateType),
            )
        }.onFailure { throwable ->
            Timber.tag("PlayUpdate").e(throwable, "Failed to launch in-app update flow")
            _status.value = PlayUpdateStatus.Failed
        }
    }

    fun completeUpdate() {
        appUpdateManager.completeUpdate()
    }
}

