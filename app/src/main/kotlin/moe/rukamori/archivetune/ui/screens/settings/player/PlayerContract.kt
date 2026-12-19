/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings.player

import androidx.compose.runtime.Immutable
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
import moe.rukamori.archivetune.constants.DataSaver
import moe.rukamori.archivetune.constants.DataSaverKey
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
import moe.rukamori.archivetune.constants.PreferUsbDacKey
import moe.rukamori.archivetune.constants.PlaybackSourceKey
import moe.rukamori.archivetune.constants.QobuzAppIdKey
import moe.rukamori.archivetune.constants.QobuzAppSecretKey
import moe.rukamori.archivetune.constants.QobuzConnectedEmailKey
import moe.rukamori.archivetune.constants.QobuzUserAuthTokenKey
import moe.rukamori.archivetune.constants.ResumeAfterOtherAppsKey
import moe.rukamori.archivetune.constants.SkipSilenceKey
import moe.rukamori.archivetune.constants.StopMusicOnTaskClearKey
import moe.rukamori.archivetune.constants.TransitionMode
import moe.rukamori.archivetune.constants.UsbPassthroughKey
import moe.rukamori.archivetune.constants.WakelockKey
import moe.rukamori.archivetune.viewmodels.QobuzLoginError

internal object PlayerContract {
    val PlaybackSource = PlaybackSourceKey
    val FlacStreamingQuality = FlacStreamingQualityKey
    val FlacDownloadQuality = FlacDownloadQualityKey
    val AudioQuality = AudioQualityKey
    val JioSaavnFallback = JioSaavnFallbackKey
    val LowDataMode = LowDataModeKey
    val DataSaver = DataSaverKey
    val ResumeAfterOtherApps = ResumeAfterOtherAppsKey
    val SkipSilence = SkipSilenceKey
    val AudioNormalization = AudioNormalizationKey
    val PreferUsbDac = PreferUsbDacKey
    val UsbPassthrough = UsbPassthroughKey
    val HiFiResampler = HiFiResamplerKey
    val AutoSkipNextOnError = AutoSkipNextOnErrorKey
    val PauseOnDeviceMute = PauseOnDeviceMuteKey
    val AutoStartOnBluetooth = AutoStartOnBluetoothKey
    val StopMusicOnTaskClear = StopMusicOnTaskClearKey
    val Wakelock = WakelockKey
    val CrossfadeEnabled = CrossfadeEnabledKey
    val CrossfadeDuration = CrossfadeDurationKey
    val CrossfadeGapless = CrossfadeGaplessKey
    val AutomixEnabled = AutomixEnabledKey
    val AutomixTransitionDuration = AutomixTransitionDurationKey
    val EnableLossless = EnableLosslessKey
    val MemoryCacheToggle = MemoryCacheToggleKey
    val DownloadLocationUri = DownloadLocationUriKey
    val QobuzAppId = QobuzAppIdKey
    val QobuzAppSecret = QobuzAppSecretKey
    val QobuzUserAuthToken = QobuzUserAuthTokenKey
    val QobuzConnectedEmail = QobuzConnectedEmailKey
}

@Immutable
data class PlayerSettingsUiState(
    val playbackSource: PlaybackSource = PlaybackSource.YT_MUSIC,
    val flacStreamingQuality: FlacQuality = FlacQuality.CD,
    val flacDownloadQuality: FlacQuality = FlacQuality.HI_RES,
    val audioQuality: AudioQuality = AudioQuality.AUTO,
    val jioSaavnFallback: Boolean = false,
    val dataSaver: DataSaver = DataSaver.MOBILE,
    val resumeAfterOtherApps: Boolean = false,
    val skipSilence: Boolean = false,
    val audioNormalization: Boolean = true,
    val preferUsbDac: Boolean = false,
    val usbPassthrough: Boolean = false,
    val hiFiResampler: Boolean = false,
    val autoSkipNextOnError: Boolean = false,
    val pauseOnDeviceMute: Boolean = false,
    val autoStartOnBluetooth: Boolean = false,
    val stopMusicOnTaskClear: Boolean = false,
    val wakelockEnabled: Boolean = false,
    val crossfadeEnabled: Boolean = false,
    val crossfadeDurationSeconds: Float = 5f,
    val crossfadeGapless: Boolean = true,
    val automixEnabled: Boolean = false,
    val automixTransitionDuration: AutomixTransitionDuration = AutomixTransitionDuration.AUTO,
    val transitionMode: TransitionMode = TransitionMode.OFF,
    val memoryCacheToggle: Boolean = false,
    val downloadLocationUri: String = "",
    val flacFolderPath: String? = null,
    val qobuzAppId: String = "",
    val qobuzAppSecret: String = "",
    val qobuzUserAuthToken: String = "",
    val qobuzConnectedEmail: String = "",
    val qobuzLoginLoading: Boolean = false,
    val qobuzLoginError: QobuzLoginError? = null,
)

@Immutable
data class PlayerSettingsUiActions(
    val onNavigateUp: () -> Unit = {},
    val onNavigateHome: () -> Unit = {},
    val onPlaybackSourceChange: (PlaybackSource) -> Unit = {},
    val onEnableLosslessChange: (Boolean) -> Unit = {},
    val onFlacStreamingQualityChange: (FlacQuality) -> Unit = {},
    val onFlacDownloadQualityChange: (FlacQuality) -> Unit = {},
    val onAudioQualityChange: (AudioQuality) -> Unit = {},
    val onJioSaavnFallbackChange: (Boolean) -> Unit = {},
    val onDataSaverChange: (DataSaver) -> Unit = {},
    val onResumeAfterOtherAppsChange: (Boolean) -> Unit = {},
    val onSkipSilenceChange: (Boolean) -> Unit = {},
    val onAudioNormalizationChange: (Boolean) -> Unit = {},
    val onPreferUsbDacChange: (Boolean) -> Unit = {},
    val onUsbPassthroughChange: (Boolean) -> Unit = {},
    val onHiFiResamplerChange: (Boolean) -> Unit = {},
    val onAutoSkipNextOnErrorChange: (Boolean) -> Unit = {},
    val onPauseOnDeviceMuteChange: (Boolean) -> Unit = {},
    val onAutoStartOnBluetoothChange: (Boolean) -> Unit = {},
    val onStopMusicOnTaskClearChange: (Boolean) -> Unit = {},
    val onWakelockChange: (Boolean) -> Unit = {},
    val onCrossfadeEnabledChange: (Boolean) -> Unit = {},
    val onCrossfadeDurationSecondsChange: (Float) -> Unit = {},
    val onCrossfadeGaplessChange: (Boolean) -> Unit = {},
    val onAutomixEnabledChange: (Boolean) -> Unit = {},
    val onAutomixTransitionDurationChange: (AutomixTransitionDuration) -> Unit = {},
    val onMemoryCacheToggleChange: (Boolean) -> Unit = {},
    val onSelectFlacDownloadFolder: () -> Unit = {},
    val onQobuzAppIdChange: (String) -> Unit = {},
    val onQobuzAppSecretChange: (String) -> Unit = {},
    val onQobuzUserAuthTokenChange: (String) -> Unit = {},
    val onQobuzConnect: (String, String) -> Unit = { _, _ -> },
    val onQobuzDisconnect: () -> Unit = {},
    val onQobuzLoginErrorClear: () -> Unit = {},
    val onEqualizerClick: () -> Unit = {},
    val onAudioPassClick: () -> Unit = {},
    val onAudioQualitySourcesClick: () -> Unit = {},
    val onTransitionsClick: () -> Unit = {},
)

typealias PlayerSettingsActions = PlayerSettingsUiActions




