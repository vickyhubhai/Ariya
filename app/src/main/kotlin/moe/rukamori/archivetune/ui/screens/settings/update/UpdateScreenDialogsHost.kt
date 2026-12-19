/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.ariya.music.R
import moe.rukamori.archivetune.constants.UpdateChannel
import moe.rukamori.archivetune.utils.AppUpdateInstaller

@Composable
internal fun UpdateScreenDialogsHost(
    enableNotificationDialog: MutableState<Boolean>,
    onConfirmEnableNotification: () -> Unit,
    showCheckingDialog: Boolean,
    downloadDialog: MutableState<Boolean>,
    onCancelDownload: () -> Unit,
    updateChannel: UpdateChannel = UpdateChannel.STABLE,
    latestCommitSha: String?,
    downloadVersion: String?,
    downloadProgress: AppUpdateInstaller.Progress?,
    downloadError: String? = null,
    onRetryDownload: (() -> Unit)? = null,
    upToDateDialog: MutableState<Boolean>,
    errorDialog: MutableState<Boolean>,
    errorMessage: String?,
) {
    if (enableNotificationDialog.value) {
        EnableUpdateNotificationConfirmDialog(
            onConfirm = { enableNotificationDialog.value = false; onConfirmEnableNotification() },
            onDismiss = { enableNotificationDialog.value = false },
        )
    }
    if (showCheckingDialog) UpdateCheckingDialog()
    if (downloadDialog.value) {
        UpdateDownloadDialog(
            updateChannel = updateChannel,
            latestCommitSha = latestCommitSha,
            version = downloadVersion,
            progress = downloadProgress?.fraction,
            downloadedBytes = downloadProgress?.downloadedBytes ?: 0L,
            totalBytes = downloadProgress?.totalBytes ?: 0L,
            step = downloadProgress?.step ?: if (downloadError != null) AppUpdateInstaller.DownloadStep.COMPLETED else AppUpdateInstaller.DownloadStep.CONNECTING,
            errorMessage = downloadError,
            onCancel = { downloadDialog.value = false; onCancelDownload() },
            onRetry = onRetryDownload,
        )
    }
    if (upToDateDialog.value) {
        UpdateUpToDateDialog(version = downloadVersion, onDismiss = { upToDateDialog.value = false })
    }
    if (errorDialog.value) {
        UpdateErrorDialog(errorMessage = errorMessage, onDismiss = { errorDialog.value = false })
    }
}

internal fun CoroutineScope.launchUpdateDownload(
    context: Context,
    url: String,
    onProgress: (AppUpdateInstaller.Progress) -> Unit,
    onSuccess: () -> Unit,
    onFailure: (String) -> Unit,
): Job = launch {
    AppUpdateInstaller.downloadAndInstall(context, url) { onProgress(it) }
        .onSuccess { onSuccess() }
        .onFailure { onFailure(it.message ?: context.getString(R.string.error_unknown)) }
}




