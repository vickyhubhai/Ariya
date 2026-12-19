package com.music.bitchord.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.nio.file.Path

private sealed interface UpdateStage {
    data object Idle : UpdateStage
    data object Downloading : UpdateStage
    data class Ready(val file: Path, val message: String) : UpdateStage
    data class Failed(val message: String) : UpdateStage
}

/**
 * The update prompt, from the metadata check through the verified download. It is one dialog
 * rather than a settings page because the update is only ever offered once per launch.
 */
@Composable
internal fun DesktopUpdateDialogHost() {
    var update by remember { mutableStateOf<DesktopUpdateChecker.UpdateInfo?>(null) }
    var stage by remember { mutableStateOf<UpdateStage>(UpdateStage.Idle) }
    var job by remember { mutableStateOf<Job?>(null) }
    val progress = remember { MutableStateFlow(0f) }
    val progressValue by progress.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { update = DesktopUpdateChecker.check() }
    val info = update ?: return

    fun dismiss() {
        job?.cancel()
        job = null
        update = null
        stage = UpdateStage.Idle
        progress.value = 0f
    }

    fun start() {
        job = scope.launch {
            stage = UpdateStage.Downloading
            progress.value = 0f
            try {
                when (val result = DesktopUpdateInstaller.downloadAndVerify(info) { done, total ->
                        progress.value = if (total != null && total > 0) {
                            (done.toFloat() / total).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                    }) {
                    is DesktopUpdateResult.Failed -> stage = UpdateStage.Failed(result.message)
                    is DesktopUpdateResult.Ready -> {
                        val launched = DesktopUpdateInstaller.launch(result)
                        stage = if (launched.isSuccess) {
                            UpdateStage.Ready(result.file, readyMessage(result))
                        } else {
                            UpdateStage.Failed(
                                "The update was verified and saved at ${result.file}, but it could " +
                                    "not be opened. Open it from that folder to finish.",
                            )
                        }
                    }
                }
            } finally {
                job = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (stage != UpdateStage.Downloading) dismiss() },
        title = {
            Text(DesktopStrings.format("update_available", info.version, fallback = "Update available: v%1\$s"))
        },
        text = {
            Column {
                Text(
                    DesktopStrings.format(
                        "update_available_body",
                        info.version,
                        fallback = "Ariya %1\$s is available to download.",
                    ) + " You have ${DesktopUpdateChecker.currentVersion}.",
                )
                info.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        notes.take(600),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                when (val current = stage) {
                    UpdateStage.Idle -> Unit
                    UpdateStage.Downloading -> {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            DesktopStrings.format(
                                "update_downloading_body",
                                info.version,
                                fallback = "Downloading Ariya %1\$s…",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(6.dp))
                        if (progressValue > 0f) {
                            LinearProgressIndicator(
                                progress = { progressValue },
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp))
                        }
                    }
                    is UpdateStage.Ready -> {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            DesktopStrings.format(
                                "update_ready_body",
                                info.version,
                                fallback = "Ariya %1\$s is ready to install.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(current.message, style = MaterialTheme.typography.bodySmall)
                    }
                    is UpdateStage.Failed -> {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            DesktopStrings.format(
                                "update_failed_body",
                                info.version,
                                fallback = "Couldn’t download Ariya %1\$s.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(current.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            when (stage) {
                UpdateStage.Idle -> TextButton(onClick = {
                    if (info.checksumUrl == null) {
                        DesktopExternalLinks.open(info.releaseUrl)
                        dismiss()
                    } else {
                        start()
                    }
                }) {
                    Text(
                        if (info.checksumUrl == null) {
                            DesktopStrings["open_releases_page", "Open Releases Page"]
                        } else {
                            DesktopStrings["download_now", "Download Now"]
                        },
                    )
                }
                UpdateStage.Downloading -> TextButton(onClick = {
                    job?.cancel()
                    job = null
                    stage = UpdateStage.Idle
                    progress.value = 0f
                }) { Text(DesktopStrings["cancel", "Cancel"]) }
                is UpdateStage.Ready -> TextButton(onClick = ::dismiss) {
                    Text(DesktopStrings["close", "Close"])
                }
                is UpdateStage.Failed -> TextButton(onClick = {
                    if (info.checksumUrl == null) {
                        DesktopExternalLinks.open(info.releaseUrl)
                        dismiss()
                    } else {
                        start()
                    }
                }) {
                    Text(
                        if (info.checksumUrl == null) {
                            DesktopStrings["open_releases_page", "Open Releases Page"]
                        } else {
                            DesktopStrings["try_again", "Try Again"]
                        },
                    )
                }
            }
        },
        dismissButton = when (stage) {
            UpdateStage.Downloading, is UpdateStage.Ready -> null
            else -> {
                {
                    TextButton(onClick = {
                        if (stage is UpdateStage.Failed) {
                            DesktopExternalLinks.open(info.releaseUrl)
                        }
                        dismiss()
                    }) { Text(DesktopStrings["later", "Later"]) }
                }
            }
        },
    )
}

private fun readyMessage(ready: DesktopUpdateResult.Ready): String = when (ready.delivery) {
    DesktopUpdateDelivery.WINDOWS_INSTALLER ->
        "The verified installer is opening. Follow its prompts to finish the update."

    DesktopUpdateDelivery.MACOS_DISK_IMAGE ->
        "The verified disk image is open. Drag Ariya to Applications to finish; Gatekeeper " +
            "still checks the app when it launches."

    DesktopUpdateDelivery.MANUAL ->
        if (ready.file.fileName.toString().endsWith(".zip", ignoreCase = true)) {
            "The verified portable build is saved at ${ready.file}. Unzip it over the current app " +
                "to update."
        } else {
            "The verified file is saved at ${ready.file}. Install it with your system's own tools."
        }
}
