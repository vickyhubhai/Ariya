/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings.player

import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.ariya.music.R
import moe.rukamori.archivetune.constants.DsdOutputMode
import moe.rukamori.archivetune.constants.DsdOutputModeKey
import moe.rukamori.archivetune.constants.MusicHapticsEnabledKey
import moe.rukamori.archivetune.constants.MusicHapticsIntensityKey
import moe.rukamori.archivetune.constants.MusicHapticsModeKey
import moe.rukamori.archivetune.playback.haptics.MusicHapticsIntensity
import moe.rukamori.archivetune.playback.haptics.MusicHapticsMode
import moe.rukamori.archivetune.ui.component.EnumListPreference
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.utils.BatteryOptimizationHelper
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
internal fun PlayerAudioSection(
    state: PlayerSettingsUiState,
    actions: PlayerSettingsUiActions,
    modifier: Modifier = Modifier,
) {
    var dsdModeId by rememberPreference(DsdOutputModeKey, defaultValue = DsdOutputMode.NATIVE.id)
    val dsdMode = DsdOutputMode.fromId(dsdModeId)
    var hapticsEnabled by rememberPreference(MusicHapticsEnabledKey, defaultValue = false)
    var hapticsModeRaw by rememberPreference(MusicHapticsModeKey, defaultValue = MusicHapticsMode.WHOLE_SONG.name)
    val hapticsMode = MusicHapticsMode.fromName(hapticsModeRaw)
    var hapticsIntensityRaw by rememberPreference(MusicHapticsIntensityKey, defaultValue = MusicHapticsIntensity.MEDIUM.name)
    val hapticsIntensity = MusicHapticsIntensity.fromName(hapticsIntensityRaw)
    val context = LocalContext.current
    var ignoringBattery by remember { mutableStateOf(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        ignoringBattery = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
    }

    PreferenceGroup(
        title = stringResource(R.string.player_and_audio),
        modifier = modifier,
    ) {
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.skip_silence)) },
                icon = { Icon(painterResource(R.drawable.skip_next), null) },
                checked = state.skipSilence,
                onCheckedChange = actions.onSkipSilenceChange,
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.resume_after_other_apps)) },
                description = stringResource(R.string.resume_after_other_apps_desc),
                icon = { Icon(painterResource(R.drawable.skip_next), null) },
                checked = state.resumeAfterOtherApps,
                onCheckedChange = actions.onResumeAfterOtherAppsChange,
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.audio_normalization)) },
                icon = { Icon(painterResource(R.drawable.volume_up), null) },
                checked = state.audioNormalization,
                onCheckedChange = actions.onAudioNormalizationChange,
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.prefer_usb_dac)) },
                description = stringResource(R.string.prefer_usb_dac_desc),
                icon = { Icon(painterResource(R.drawable.waves), null) },
                checked = state.preferUsbDac,
                onCheckedChange = actions.onPreferUsbDacChange,
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.bit_perfect_passthrough)) },
                description = stringResource(R.string.bit_perfect_passthrough_desc),
                icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                checked = state.usbPassthrough,
                onCheckedChange = actions.onUsbPassthroughChange,
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.hi_fi_resampler)) },
                description = stringResource(R.string.hi_fi_resampler_desc),
                icon = { Icon(painterResource(R.drawable.tune), null) },
                checked = state.hiFiResampler,
                onCheckedChange = actions.onHiFiResamplerChange,
            )
        }
        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.audiopass_hub_title)) },
                description = stringResource(R.string.bit_perfect_passthrough_desc),
                icon = { Icon(painterResource(R.drawable.waves), null) },
                onClick = actions.onAudioPassClick,
                showChevron = true,
            )
        }
        item {
            PreferenceEntry(
                title = { Text("Background battery usage") },
                description = if (ignoringBattery) {
                    "Unrestricted for stable background & USB DAC playback"
                } else {
                    "Restricted by battery optimization — tap to allow background playback"
                },
                icon = { Icon(painterResource(R.drawable.bolt), null) },
                onClick = { BatteryOptimizationHelper.requestIgnoreBatteryOptimizations(context) },
                showChevron = !ignoringBattery,
            )
        }
        item {
            PreferenceEntry(
                title = { Text(stringResource(R.string.equalizer)) },
                icon = { Icon(painterResource(R.drawable.equalizer), null) },
                onClick = actions.onEqualizerClick,
                showChevron = true,
            )
        }
        item {
            EnumListPreference(
                title = { Text("DSD output mode") },
                icon = { Icon(painterResource(R.drawable.waves), null) },
                selectedValue = dsdMode,
                onValueSelected = { dsdModeId = it.id },
                valueText = { it.title },
            )
        }
        item {
            SwitchPreference(
                title = { Text("Music haptics") },
                description = "Feel sub-bass beats and vocal peaks with tactile vibration",
                icon = { Icon(painterResource(R.drawable.tune), null) },
                checked = hapticsEnabled,
                onCheckedChange = { hapticsEnabled = it },
            )
        }
        if (hapticsEnabled) {
            item {
                EnumListPreference(
                    title = { Text("Haptics response") },
                    icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                    selectedValue = hapticsMode,
                    onValueSelected = { hapticsModeRaw = it.name },
                    valueText = { it.label },
                )
            }
            item {
                EnumListPreference(
                    title = { Text("Haptics intensity") },
                    icon = { Icon(painterResource(R.drawable.tune), null) },
                    selectedValue = hapticsIntensity,
                    onValueSelected = { hapticsIntensityRaw = it.name },
                    valueText = { it.label },
                )
            }
        }
    }
}




