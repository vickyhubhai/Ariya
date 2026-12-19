/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package moe.rukamori.archivetune.ui.screens.settings.player

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import com.ariya.music.R
import moe.rukamori.archivetune.constants.AudioNormalizationKey
import moe.rukamori.archivetune.constants.AudioQuality
import moe.rukamori.archivetune.constants.AudioQualityKey
import moe.rukamori.archivetune.constants.AutoSkipNextOnErrorKey
import moe.rukamori.archivetune.constants.AutoStartOnBluetoothKey
import moe.rukamori.archivetune.constants.AutomixEnabledKey
import moe.rukamori.archivetune.constants.AutomixTransitionDuration
import moe.rukamori.archivetune.constants.AutomixTransitionDurationKey
import moe.rukamori.archivetune.constants.CrossfadeDurationKey
import moe.rukamori.archivetune.constants.CrossfadeEnabledKey
import moe.rukamori.archivetune.constants.CrossfadeGaplessKey
import moe.rukamori.archivetune.constants.DownloadLocationUriKey
import moe.rukamori.archivetune.constants.EnableLosslessKey
import moe.rukamori.archivetune.constants.FlacDownloadQualityKey
import moe.rukamori.archivetune.constants.FlacQuality
import moe.rukamori.archivetune.constants.FlacStreamingQualityKey
import moe.rukamori.archivetune.constants.HiFiResamplerKey
import moe.rukamori.archivetune.constants.JioSaavnFallbackKey
import moe.rukamori.archivetune.constants.LowDataModeKey
import moe.rukamori.archivetune.constants.MemoryCacheToggleKey
import moe.rukamori.archivetune.constants.PauseOnDeviceMuteKey
import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.constants.PlaybackSourceKey
import moe.rukamori.archivetune.constants.PreferUsbDacKey
import moe.rukamori.archivetune.constants.QobuzAppIdKey
import moe.rukamori.archivetune.constants.QobuzAppSecretKey
import moe.rukamori.archivetune.constants.QobuzUserAuthTokenKey
import moe.rukamori.archivetune.constants.SkipSilenceKey
import moe.rukamori.archivetune.constants.StopMusicOnTaskClearKey
import moe.rukamori.archivetune.constants.TransitionMode
import moe.rukamori.archivetune.constants.TransitionModeKey
import moe.rukamori.archivetune.constants.UsbPassthroughKey
import moe.rukamori.archivetune.constants.WakelockKey
import moe.rukamori.archivetune.sponsorblock.normalizeSponsorBlockApiUrl
import moe.rukamori.archivetune.ui.component.TextFieldDialog
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.rememberEnumPreference
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.sponsorblock.SponsorBlockCategoryUiModel
import moe.rukamori.archivetune.sponsorblock.SponsorBlockSettingsScreenState
import moe.rukamori.archivetune.sponsorblock.SponsorBlockSettingsViewModel
import moe.rukamori.archivetune.viewmodels.QobuzAccountViewModel

@Composable
fun PlayerSettings(navController: NavController) {
    val context = LocalContext.current

    val (playbackSource, onPlaybackSourceChange) = rememberEnumPreference(
        PlaybackSourceKey,
        defaultValue = PlaybackSource.YT_MUSIC,
    )
    val (flacStreamingQuality, onFlacStreamingQualityChange) = rememberEnumPreference(
        FlacStreamingQualityKey,
        defaultValue = FlacQuality.CD,
    )
    val (flacDownloadQuality, onFlacDownloadQualityChange) = rememberEnumPreference(
        FlacDownloadQualityKey,
        defaultValue = FlacQuality.HI_RES,
    )
    val (audioQuality, onAudioQualityChange) = rememberEnumPreference(
        AudioQualityKey,
        defaultValue = AudioQuality.AUTO,
    )
    val (jioSaavnFallback, onJioSaavnFallbackChange) = rememberPreference(
        JioSaavnFallbackKey,
        defaultValue = false,
    )
    val (legacyLowDataMode, onLegacyLowDataModeChange) = rememberPreference(
        LowDataModeKey,
        defaultValue = true,
    )
    val (dataSaverRaw, onDataSaverRawChange) = rememberPreference(
        moe.rukamori.archivetune.constants.DataSaverKey,
        defaultValue = "",
    )
    val dataSaver = remember(dataSaverRaw, legacyLowDataMode) {
        moe.rukamori.archivetune.constants.DataSaver.entries.firstOrNull { it.name == dataSaverRaw }
            ?: moe.rukamori.archivetune.playback.audio.DataPolicy.fromLegacyLowData(legacyLowDataMode)
    }
    val onDataSaverChange = remember(onDataSaverRawChange, onLegacyLowDataModeChange) {
        { value: moe.rukamori.archivetune.constants.DataSaver ->
            onDataSaverRawChange(value.name)
            onLegacyLowDataModeChange(value != moe.rukamori.archivetune.constants.DataSaver.OFF)
        }
    }
    val (resumeAfterOtherApps, onResumeAfterOtherAppsChange) = rememberPreference(
        moe.rukamori.archivetune.constants.ResumeAfterOtherAppsKey,
        defaultValue = false,
    )
    val (skipSilence, onSkipSilenceChange) = rememberPreference(
        SkipSilenceKey,
        defaultValue = false,
    )
    val (audioNormalization, onAudioNormalizationChange) = rememberPreference(
        AudioNormalizationKey,
        defaultValue = true,
    )
    val (preferUsbDac, onPreferUsbDacChange) = rememberPreference(
        PreferUsbDacKey,
        defaultValue = false,
    )
    val (usbPassthrough, onUsbPassthroughChange) = rememberPreference(
        UsbPassthroughKey,
        defaultValue = false,
    )
    val (hiFiResampler, onHiFiResamplerChange) = rememberPreference(
        HiFiResamplerKey,
        defaultValue = false,
    )
    val (autoSkipNextOnError, onAutoSkipNextOnErrorChange) = rememberPreference(
        AutoSkipNextOnErrorKey,
        defaultValue = false,
    )
    val (pauseOnDeviceMute, onPauseOnDeviceMuteChange) = rememberPreference(
        PauseOnDeviceMuteKey,
        defaultValue = false,
    )
    val (autoStartOnBluetooth, onAutoStartOnBluetoothChange) = rememberPreference(
        AutoStartOnBluetoothKey,
        defaultValue = false,
    )
    val (stopMusicOnTaskClear, onStopMusicOnTaskClearChange) = rememberPreference(
        StopMusicOnTaskClearKey,
        defaultValue = false,
    )
    val (wakelockEnabled, onWakelockChange) = rememberPreference(
        WakelockKey,
        defaultValue = false,
    )

    val (crossfadeEnabled, onCrossfadeEnabledChange) = rememberPreference(
        CrossfadeEnabledKey,
        defaultValue = false,
    )
    val (crossfadeDurationSeconds, onCrossfadeDurationSecondsChange) = rememberPreference(
        CrossfadeDurationKey,
        defaultValue = 5f,
    )
    val (crossfadeGapless, onCrossfadeGaplessChange) = rememberPreference(
        CrossfadeGaplessKey,
        defaultValue = true,
    )
    val (automixEnabled, onAutomixEnabledChange) = rememberPreference(
        AutomixEnabledKey,
        defaultValue = false,
    )
    val (automixTransitionDurationStr, onAutomixTransitionDurationChangeStr) = rememberPreference(
        AutomixTransitionDurationKey,
        defaultValue = AutomixTransitionDuration.AUTO.value,
    )
    val automixTransitionDuration = remember(automixTransitionDurationStr) {
        AutomixTransitionDuration.entries.find { it.value.equals(automixTransitionDurationStr, ignoreCase = true) }
            ?: AutomixTransitionDuration.AUTO
    }

    val (_, onEnableLosslessChange) = rememberPreference(EnableLosslessKey, false)
    val (memoryCacheToggle, onMemoryCacheToggleChange) = rememberPreference(MemoryCacheToggleKey, false)
    val (downloadLocationUri, onDownloadLocationUriChange) = rememberPreference(DownloadLocationUriKey, "")

    val flacFolderPath = remember(downloadLocationUri, context) {
        resolveFlacFolderPath(context, downloadLocationUri)
    }
    val (qobuzAppId, onQobuzAppIdChange) = rememberPreference(QobuzAppIdKey, "")
    val (qobuzAppSecret, onQobuzAppSecretChange) = rememberPreference(QobuzAppSecretKey, "")
    val (qobuzUserAuthToken, onQobuzUserAuthTokenChange) = rememberPreference(QobuzUserAuthTokenKey, "")
    val qobuzAccountViewModel: QobuzAccountViewModel = hiltViewModel()
    val qobuzAccountState by qobuzAccountViewModel.uiState.collectAsStateWithLifecycle()

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { uri ->
            uri?.let {
                onDownloadLocationUriChange(it.toString())
                try {
                    context.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (e: SecurityException) {
                    Toast.makeText(context, context.getString(R.string.folder_persist_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    )

    val onEqualizerClick = remember(context) {
        {
            val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                Toast.makeText(
                    context,
                    context.getString(R.string.equalizer),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val state = PlayerSettingsUiState(
        playbackSource = playbackSource,
        flacStreamingQuality = flacStreamingQuality,
        flacDownloadQuality = flacDownloadQuality,
        audioQuality = audioQuality,
        jioSaavnFallback = jioSaavnFallback,
        dataSaver = dataSaver,
        resumeAfterOtherApps = resumeAfterOtherApps,
        skipSilence = skipSilence,
        audioNormalization = audioNormalization,
        preferUsbDac = preferUsbDac,
        usbPassthrough = usbPassthrough,
        hiFiResampler = hiFiResampler,
        autoSkipNextOnError = autoSkipNextOnError,
        pauseOnDeviceMute = pauseOnDeviceMute,
        autoStartOnBluetooth = autoStartOnBluetooth,
        stopMusicOnTaskClear = stopMusicOnTaskClear,
        wakelockEnabled = wakelockEnabled,
        crossfadeEnabled = crossfadeEnabled,
        crossfadeDurationSeconds = crossfadeDurationSeconds,
        crossfadeGapless = crossfadeGapless,
        automixEnabled = automixEnabled,
        automixTransitionDuration = automixTransitionDuration,
        transitionMode = rememberEnumPreference(TransitionModeKey, defaultValue = TransitionMode.OFF).value,
        memoryCacheToggle = memoryCacheToggle,
        downloadLocationUri = downloadLocationUri,
        flacFolderPath = flacFolderPath,
        qobuzAppId = qobuzAppId,
        qobuzAppSecret = qobuzAppSecret,
        qobuzUserAuthToken = qobuzUserAuthToken,
        qobuzConnectedEmail = qobuzAccountState.connectedEmail,
        qobuzLoginLoading = qobuzAccountState.isLoading,
        qobuzLoginError = qobuzAccountState.error,
    )

    val actions = remember(
        navController,
        folderPickerLauncher,
        onEqualizerClick,
        onAutomixTransitionDurationChangeStr,
        onDataSaverChange,
        onResumeAfterOtherAppsChange,
        qobuzAccountViewModel,
    ) {
        PlayerSettingsUiActions(
            onNavigateUp = navController::navigateUp,
            onNavigateHome = navController::backToMain,
            onPlaybackSourceChange = onPlaybackSourceChange,
            onEnableLosslessChange = onEnableLosslessChange,
            onFlacStreamingQualityChange = onFlacStreamingQualityChange,
            onFlacDownloadQualityChange = onFlacDownloadQualityChange,
            onAudioQualityChange = onAudioQualityChange,
            onJioSaavnFallbackChange = onJioSaavnFallbackChange,
            onDataSaverChange = onDataSaverChange,
            onResumeAfterOtherAppsChange = onResumeAfterOtherAppsChange,
            onSkipSilenceChange = onSkipSilenceChange,
            onAudioNormalizationChange = onAudioNormalizationChange,
            onPreferUsbDacChange = onPreferUsbDacChange,
            onUsbPassthroughChange = onUsbPassthroughChange,
            onHiFiResamplerChange = onHiFiResamplerChange,
            onAutoSkipNextOnErrorChange = onAutoSkipNextOnErrorChange,
            onPauseOnDeviceMuteChange = onPauseOnDeviceMuteChange,
            onAutoStartOnBluetoothChange = onAutoStartOnBluetoothChange,
            onStopMusicOnTaskClearChange = onStopMusicOnTaskClearChange,
            onWakelockChange = onWakelockChange,
            onCrossfadeEnabledChange = onCrossfadeEnabledChange,
            onCrossfadeDurationSecondsChange = onCrossfadeDurationSecondsChange,
            onCrossfadeGaplessChange = onCrossfadeGaplessChange,
            onAutomixEnabledChange = onAutomixEnabledChange,
            onAutomixTransitionDurationChange = { newDuration ->
                onAutomixTransitionDurationChangeStr(newDuration.value)
            },
            onMemoryCacheToggleChange = onMemoryCacheToggleChange,
            onSelectFlacDownloadFolder = { folderPickerLauncher.launch(null) },
            onQobuzAppIdChange = onQobuzAppIdChange,
            onQobuzAppSecretChange = onQobuzAppSecretChange,
            onQobuzUserAuthTokenChange = onQobuzUserAuthTokenChange,
            onQobuzConnect = qobuzAccountViewModel::connect,
            onQobuzDisconnect = qobuzAccountViewModel::disconnect,
            onQobuzLoginErrorClear = qobuzAccountViewModel::clearError,
            onEqualizerClick = onEqualizerClick,
            onAudioPassClick = { navController.navigate("settings/audio_lab/pass") },
            onAudioQualitySourcesClick = { navController.navigate("settings/audio_lab/quality") },
            onTransitionsClick = { navController.navigate("settings/audio_lab/transitions") },
        )
    }

    val sponsorBlockViewModel: SponsorBlockSettingsViewModel = hiltViewModel()
    val sponsorBlockState by sponsorBlockViewModel.uiState.collectAsStateWithLifecycle()

    val onSponsorBlockEnabledChange = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onEnabledChange
    }
    val onSponsorBlockCategorySheetOpen = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onCategorySheetOpen
    }
    val onSponsorBlockCategorySheetDismiss = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onCategorySheetDismiss
    }
    val onSponsorBlockCategoryCheckedChange = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onCategoryOptionCheckedChange
    }
    val onSponsorBlockCategorySelectionConfirm = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onCategorySelectionConfirm
    }
    val onSponsorBlockApiUrlEditorOpen = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onApiUrlEditorOpen
    }
    val onSponsorBlockApiUrlEditorDismiss = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onApiUrlEditorDismiss
    }
    val onSponsorBlockApiUrlDraftChange = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onApiUrlDraftChange
    }
    val onSponsorBlockApiUrlConfirm = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::onApiUrlConfirm
    }
    val onSponsorBlockRetry = remember(sponsorBlockViewModel) {
        sponsorBlockViewModel::retry
    }

    SponsorBlockApiUrlDialog(
        state = sponsorBlockState,
        onValueChange = onSponsorBlockApiUrlDraftChange,
        onConfirm = onSponsorBlockApiUrlConfirm,
        onDismiss = onSponsorBlockApiUrlEditorDismiss,
    )

    PlayerSettingsScreen(
        state = state,
        actions = actions,
        sponsorBlockState = sponsorBlockState,
        onSponsorBlockEnabledChange = onSponsorBlockEnabledChange,
        onCategorySheetOpen = onSponsorBlockCategorySheetOpen,
        onCategorySheetDismiss = onSponsorBlockCategorySheetDismiss,
        onCategoryCheckedChange = onSponsorBlockCategoryCheckedChange,
        onCategorySelectionConfirm = onSponsorBlockCategorySelectionConfirm,
        onApiUrlEditorOpen = onSponsorBlockApiUrlEditorOpen,
        onRetry = onSponsorBlockRetry,
    )
}

@Composable
private fun SponsorBlockApiUrlDialog(
    state: SponsorBlockSettingsScreenState,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val data = (state as? SponsorBlockSettingsScreenState.Success)?.data ?: return
    if (!data.isApiUrlEditorVisible) return

    val isInputValid = remember(data.isApiUrlDraftValid) {
        { input: String -> normalizeSponsorBlockApiUrl(input) != null }
    }

    TextFieldDialog(
        title = { Text(stringResource(R.string.sponsor_block_api_url)) },
        initialTextFieldValue = TextFieldValue(
            text = data.apiUrlDraft,
            selection = TextRange(data.apiUrlDraft.length),
        ),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
        ),
        isInputValid = isInputValid,
        onDone = { value ->
            onValueChange(value)
            onConfirm()
        },
        onDismiss = onDismiss,
    )
}

@Composable
internal fun PlayerSettingsScreen(
    state: PlayerSettingsUiState,
    actions: PlayerSettingsUiActions,
    sponsorBlockState: SponsorBlockSettingsScreenState = SponsorBlockSettingsScreenState.Loading,
    onSponsorBlockEnabledChange: (Boolean) -> Unit = {},
    onCategorySheetOpen: () -> Unit = {},
    onCategorySheetDismiss: () -> Unit = {},
    onCategoryCheckedChange: (SponsorBlockCategoryUiModel, Boolean) -> Unit = { _, _ -> },
    onCategorySelectionConfirm: () -> Unit = {},
    onApiUrlEditorOpen: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.player_and_audio)) },
        onBackClick = actions.onNavigateUp,
        onBackLongClick = actions.onNavigateHome,
    ) {
        PlayerSettingsContent(
            state = state,
            actions = actions,
            sponsorBlockState = sponsorBlockState,
            onSponsorBlockEnabledChange = onSponsorBlockEnabledChange,
            onCategorySheetOpen = onCategorySheetOpen,
            onCategorySheetDismiss = onCategorySheetDismiss,
            onCategoryCheckedChange = onCategoryCheckedChange,
            onCategorySelectionConfirm = onCategorySelectionConfirm,
            onApiUrlEditorOpen = onApiUrlEditorOpen,
            onRetry = onRetry,
        )
    }
}

@ThemePreviews
@Composable
private fun PlayerSettingsPreview() {
    TestThemeWrapper {
        PlayerSettings(navController = rememberNavController())
    }
}

private fun resolveFlacFolderPath(context: Context, downloadLocationUri: String): String? {
    if (downloadLocationUri.isBlank()) {
        return null
    }
    return runCatching {
        val uri = Uri.parse(downloadLocationUri)
        val docFile = DocumentFile.fromTreeUri(context, uri)
        val name = docFile?.name?.takeIf { it.isNotBlank() }
        val rawPath = uri.lastPathSegment?.substringAfterLast(":")?.takeIf { it.isNotBlank() }
        name ?: rawPath ?: downloadLocationUri
    }.getOrNull() ?: downloadLocationUri
}




