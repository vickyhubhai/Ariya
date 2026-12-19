/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import moe.rukamori.archivetune.ui.component.GlassDefaults
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalPlayerAwareWindowInsets
import com.ariya.music.R
import moe.rukamori.archivetune.network.ApiHealthDiagnostics
import moe.rukamori.archivetune.network.ApiHealthState
import moe.rukamori.archivetune.constants.DiscordNameKey
import moe.rukamori.archivetune.constants.DiscordTokenKey
import moe.rukamori.archivetune.constants.DiscordUsernameKey
import moe.rukamori.archivetune.constants.EnableDiscordRPCKey
import moe.rukamori.archivetune.constants.ListenBrainzEnabledKey
import moe.rukamori.archivetune.constants.ListenBrainzTokenKey
import moe.rukamori.archivetune.discord.DiscordIpcPresenceClient
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.InfoLabel
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.ui.component.TextFieldDialog
import moe.rukamori.archivetune.ui.theme.ThemePreviews
import moe.rukamori.archivetune.ui.theme.TestThemeWrapper
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import androidx.navigation.compose.rememberNavController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntegrationScreen(navController: NavController) {
    val context = LocalContext.current
    val (listenBrainzEnabled, onListenBrainzEnabledChange) = rememberPreference(ListenBrainzEnabledKey, false)
    val (listenBrainzToken, onListenBrainzTokenChange) = rememberPreference(ListenBrainzTokenKey, "")
    val discordToken = rememberPreference(DiscordTokenKey, "").value
    val discordName = rememberPreference(DiscordNameKey, "").value
    val discordUsername = rememberPreference(DiscordUsernameKey, "").value
    val discordRpcEnabled = rememberPreference(EnableDiscordRPCKey, true).value
    val localIpcAvailable = remember(context) { DiscordIpcPresenceClient.isAvailable(context) }

    val discordSubtitle =
        when {
            discordToken.isNotBlank() && discordUsername.isNotBlank() ->
                "${discordName.ifBlank { discordUsername }} (@$discordUsername)"
            discordToken.isNotBlank() -> stringResource(R.string.discord_status_connected_badge)
            localIpcAvailable -> stringResource(R.string.discord_status_local_badge)
            !discordRpcEnabled -> stringResource(R.string.discord_rpc_disconnected)
            else -> stringResource(R.string.not_logged_in)
        }

    var showListenBrainzTokenEditor = remember { mutableStateOf(false) }

    // API health diagnostics (migration parity with OpenTune service checks)
    var apiHealthSnapshot by remember { mutableStateOf<moe.rukamori.archivetune.network.ApiHealthSnapshot?>(null) }
    var apiHealthLoading by remember { mutableStateOf(false) }
    var apiHealthError by remember { mutableStateOf<String?>(null) }
    val diagnosticsScope = rememberCoroutineScope()
    val apiHealthStateLabels = mapOf(
        moe.rukamori.archivetune.network.ApiHealthState.REACHABLE to stringResource(R.string.api_diagnostics_reachable),
        moe.rukamori.archivetune.network.ApiHealthState.DEGRADED to stringResource(R.string.api_diagnostics_degraded),
        moe.rukamori.archivetune.network.ApiHealthState.UNREACHABLE to stringResource(R.string.api_diagnostics_unreachable),
    )

    fun runApiDiagnostics() {
        if (apiHealthLoading) return
        diagnosticsScope.launch {
            apiHealthLoading = true
            apiHealthError = null
            try {
                apiHealthSnapshot = moe.rukamori.archivetune.network.ApiHealthDiagnostics.runDiagnostics()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                apiHealthError = e.message ?: e.javaClass.simpleName
            } finally {
                apiHealthLoading = false
            }
        }
    }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.integration)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
    ) {
        PreferenceGroup(title = stringResource(R.string.general)) {
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.discord_integration)) },
                        description = discordSubtitle,
                        icon = { Icon(painterResource(R.drawable.discord), null) },
                        onClick = {
                            navController.navigate("settings/discord")
                        },
                        showChevron = true,
                    )
                }

                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.subsonic_title)) },
                        description = stringResource(R.string.subsonic_subtitle),
                        icon = { Icon(painterResource(R.drawable.library_music), null) },
                        onClick = {
                            navController.navigate("subsonic")
                        },
                        showChevron = true,
                    )
                }
            }

            PreferenceGroup(title = stringResource(R.string.scrobbling)) {
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.lastfm_integration)) },
                        icon = { Icon(painterResource(R.drawable.token), null) },
                        onClick = {
                            navController.navigate("settings/lastfm")
                        },
                        showChevron = true,
                    )
                }

                item {
                    SwitchPreference(
                        title = { Text(stringResource(R.string.listenbrainz_scrobbling)) },
                        description = stringResource(R.string.listenbrainz_scrobbling_description),
                        icon = { Icon(painterResource(R.drawable.token), null) },
                        checked = listenBrainzEnabled,
                        onCheckedChange = onListenBrainzEnabledChange,
                    )
                }

                item {
                    PreferenceEntry(
                        title = {
                            Text(
                                if (listenBrainzToken.isBlank()) {
                                    stringResource(
                                        R.string.set_listenbrainz_token,
                                    )
                                } else {
                                    stringResource(R.string.edit_listenbrainz_token)
                                },
                            )
                        },
                        icon = { Icon(painterResource(R.drawable.token), null) },
                        onClick = { showListenBrainzTokenEditor.value = true },
                    )
                }
            }

            PreferenceGroup(title = stringResource(R.string.api_diagnostics_section)) {
                item {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.api_diagnostics_title)) },
                        description =
                            when {
                                apiHealthLoading -> stringResource(R.string.api_diagnostics_running)
                                apiHealthError != null -> apiHealthError
                                apiHealthSnapshot != null ->
                                    stringResource(
                                        R.string.api_diagnostics_summary,
                                        apiHealthSnapshot?.reachableCount ?: 0,
                                        apiHealthSnapshot?.totalCount ?: 0,
                                    )
                                else -> stringResource(R.string.api_diagnostics_description)
                            },
                        icon = {
                            if (apiHealthLoading) {
                                CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                            } else {
                                Icon(painterResource(R.drawable.ic_settings_outline), null)
                            }
                        },
                        onClick = { runApiDiagnostics() },
                    )
                }

                apiHealthSnapshot?.results?.forEach { result ->
                    item {
                        PreferenceEntry(
                            title = { Text(result.endpoint.name) },
                            description =
                                buildString {
                                    append(apiHealthStateLabels[result.state].orEmpty())
                                    append(" · HTTP ")
                                    append(result.httpCode?.toString() ?: "—")
                                    append(" · ")
                                    append(result.latencyMs)
                                    append(" ms")
                                    result.detail?.takeIf { it.isNotBlank() }?.let {
                                        append(" · ")
                                        append(it)
                                    }
                                },
                            icon = {
                                Icon(
                                    painter =
                                        painterResource(
                                            when (result.state) {
                                                ApiHealthState.REACHABLE -> R.drawable.check
                                                ApiHealthState.DEGRADED -> R.drawable.error
                                                ApiHealthState.UNREACHABLE -> R.drawable.close
                                            },
                                        ),
                                    contentDescription = null,
                                )
                            },
                        )
                    }
                }
            }
        }

    if (showListenBrainzTokenEditor.value) {
        TextFieldDialog(
            initialTextFieldValue =
                androidx.compose.ui.text.input
                    .TextFieldValue(listenBrainzToken),
            onDone = { data ->
                onListenBrainzTokenChange(data)
                showListenBrainzTokenEditor.value = false
            },
            onDismiss = { showListenBrainzTokenEditor.value = false },
            singleLine = true,
            maxLines = 1,
            isInputValid = {
                it.isNotEmpty()
            },
            extraContent = {
                InfoLabel(text = stringResource(R.string.listenbrainz_scrobbling_description))
            },
        )
    }
}

@ThemePreviews
@Composable
private fun IntegrationScreenPreview() {
    TestThemeWrapper {
        IntegrationScreen(navController = rememberNavController())
    }
}




