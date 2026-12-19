/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.onboarding.pages

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavHostController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import moe.rukamori.archivetune.App.Companion.forgetAccount
import com.ariya.music.R
import moe.rukamori.archivetune.constants.EnableMonochromeKey
import moe.rukamori.archivetune.constants.EnableQobuzKey
import moe.rukamori.archivetune.constants.HomeBackgroundStyle
import moe.rukamori.archivetune.constants.MonochromeServersKey
import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.onboarding.OnboardingUiState
import moe.rukamori.archivetune.spotify.SpotifyAccountViewModel
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.screens.audiolab.quality.MonochromeConfigSheet
import moe.rukamori.archivetune.ui.screens.audiolab.quality.QobuzConfigSheet
import moe.rukamori.archivetune.ui.screens.login.LoginScreen
import moe.rukamori.archivetune.ui.screens.onboarding.components.ExpressivePageHeader
import moe.rukamori.archivetune.ui.screens.onboarding.components.OnboardingContentMaxWidth
import moe.rukamori.archivetune.ui.screens.settings.DarkMode
import moe.rukamori.archivetune.ui.screens.settings.SpotifyLoginSheet
import moe.rukamori.archivetune.ui.screens.settings.account.component.ExpressiveSegmentedRow
import moe.rukamori.archivetune.ui.screens.settings.account.header.ProfileIdentityCard
import moe.rukamori.archivetune.ui.screens.settings.account.providers.TokenEditorDialog
import moe.rukamori.archivetune.utils.PreferenceStore
import moe.rukamori.archivetune.utils.SavedAccount
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.encodeSavedAccounts
import moe.rukamori.archivetune.utils.putLegacyPoToken
import moe.rukamori.archivetune.utils.rememberPreference
import moe.rukamori.archivetune.viewmodels.QobuzAccountViewModel
import java.util.UUID

@Composable
internal fun CustomizationPage(
    uiState: OnboardingUiState,
    pageIndex: Int,
) {
    val page = uiState.pages[pageIndex]
    val context = LocalContext.current

    val accountSettingsViewModel: moe.rukamori.archivetune.ui.screens.settings.account.AccountSettingsViewModel = hiltViewModel()
    val accountUiState by accountSettingsViewModel.uiState.collectAsStateWithLifecycle()

    val spotifyAccountViewModel: SpotifyAccountViewModel = hiltViewModel()
    val spotifyState by spotifyAccountViewModel.uiState.collectAsStateWithLifecycle()

    val qobuzAccountViewModel: QobuzAccountViewModel = hiltViewModel()
    val qobuzAccountState by qobuzAccountViewModel.uiState.collectAsStateWithLifecycle()

    val homeViewModel: moe.rukamori.archivetune.home.HomeViewModel = hiltViewModel()
    val accountNameFromViewModel by homeViewModel.accountName.collectAsStateWithLifecycle()
    val accountImageUrl by homeViewModel.accountImageUrl.collectAsStateWithLifecycle()
    val accountChannelsState by homeViewModel.accountChannelsState.collectAsStateWithLifecycle()

    val (accountNamePref, onAccountNameChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.AccountNameKey, "")
    val (accountEmail, onAccountEmailChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.AccountEmailKey, "")
    val (accountChannelHandle, onAccountChannelHandleChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.AccountChannelHandleKey, "")
    val (innerTubeCookie, onInnerTubeCookieChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.InnerTubeCookieKey, "")
    val (visitorData, onVisitorDataChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.VisitorDataKey, "")
    val (dataSyncId, onDataSyncIdChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.DataSyncIdKey, "")
    val (savedAccountsJson, onSavedAccountsJsonChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.SavedAccountsKey, "")

    val savedAccounts = remember(savedAccountsJson) {
        moe.rukamori.archivetune.utils.SavedAccountCollection(moe.rukamori.archivetune.utils.decodeSavedAccounts(savedAccountsJson))
    }

    val isLoggedIn = remember(innerTubeCookie) {
        moe.rukamori.archivetune.innertube.utils.hasYouTubeLoginCookie(innerTubeCookie)
    }

    val displayName = when {
        accountNameFromViewModel.isNotBlank() -> accountNameFromViewModel
        accountNamePref.isNotBlank() -> accountNamePref
        isLoggedIn -> stringResource(R.string.account)
        else -> stringResource(R.string.login)
    }

    val (darkMode, onDarkModeChange) = moe.rukamori.archivetune.utils.rememberEnumPreference<DarkMode>(moe.rukamori.archivetune.constants.DarkModeKey, defaultValue = DarkMode.AUTO)
    val (homeBackgroundStyle, onHomeBackgroundStyleChange) = moe.rukamori.archivetune.utils.rememberEnumPreference<HomeBackgroundStyle>(moe.rukamori.archivetune.constants.HomeBackgroundStyleKey, defaultValue = HomeBackgroundStyle.TONAL)

    val (useSpotifyHome, onUseSpotifyHomeChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.UseSpotifyHomeKey, false)

    val (playbackSource, onPlaybackSourceChange) = moe.rukamori.archivetune.utils.rememberEnumPreference<PlaybackSource>(
        moe.rukamori.archivetune.constants.PlaybackSourceKey,
        defaultValue = PlaybackSource.YT_MUSIC,
    )
    val (enableLossless, onEnableLosslessChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.EnableLosslessKey, defaultValue = false)
    val (enableMonochrome, onEnableMonochromeChange) = rememberPreference(EnableMonochromeKey, true)
    val (monochromeServers, onMonochromeServersChange) = rememberPreference(MonochromeServersKey, "")
    val (enableQobuz, onEnableQobuzChange) = rememberPreference(EnableQobuzKey, true)

    val (qobuzAppId, onQobuzAppIdChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.QobuzAppIdKey, "")
    val (qobuzAppSecret, onQobuzAppSecretChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.QobuzAppSecretKey, "")
    val (qobuzUserAuthToken, onQobuzUserAuthTokenChange) = moe.rukamori.archivetune.utils.rememberPreference(moe.rukamori.archivetune.constants.QobuzUserAuthTokenKey, "")

    var activeLosslessSheet by remember { mutableStateOf<String?>(null) }
    var showTokenEditor by remember { mutableStateOf(false) }
    var showSpotifyLogin by remember { mutableStateOf(false) }
    var showWebViewLogin by remember { mutableStateOf(false) }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            showWebViewLogin = false
        }
    }

    val onLegacyPoTokenChange: (String) -> Unit = { value ->
        PreferenceStore.launchEdit(context.dataStore) {
            putLegacyPoToken(value)
        }
    }

    val saveCurrentAccount: () -> Unit = {
        val existing = moe.rukamori.archivetune.utils.decodeSavedAccounts(savedAccountsJson)
        if (isLoggedIn && existing.none { it.innerTubeCookie == innerTubeCookie }) {
            val newAccount =
                SavedAccount(
                    id = UUID.randomUUID().toString(),
                    name = if (accountNameFromViewModel.isNotBlank()) accountNameFromViewModel else accountNamePref,
                    email = accountEmail,
                    channelHandle = accountChannelHandle,
                    innerTubeCookie = innerTubeCookie,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId,
                    ytmSync = true,
                    selectedYtmPlaylists = "",
                )
            onSavedAccountsJsonChange(encodeSavedAccounts(existing + newAccount))
        }
    }

    val lazyListState = rememberLazyListState()

    LaunchedEffect(playbackSource) {
        if (playbackSource == PlaybackSource.FLAC) {
            lazyListState.animateScrollToItem(2)
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = page.id.name, contentType = "header") {
            Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                ExpressivePageHeader(
                    iconResId = page.iconResId,
                    titleResId = page.titleResId,
                    subtitleResId = page.subtitleResId,
                )
            }
        }

        item(key = "look_preview", contentType = "lookPreview") {
            OnboardingLookPreviewCard(
                darkMode = darkMode,
                homeBackgroundStyle = homeBackgroundStyle,
                useSpotifyHome = useSpotifyHome,
                playbackSource = playbackSource,
                modifier =
                    Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(max = OnboardingContentMaxWidth)
                        .fillMaxWidth(),
            )
        }

        item(contentType = "customizationGroup") {
            moe.rukamori.archivetune.ui.component.PreferenceGroup(
                modifier = Modifier.widthIn(max = OnboardingContentMaxWidth).fillMaxWidth()
            ) {
                item {
                    ProfileIdentityCard(
                        isLoggedIn = isLoggedIn,
                        accountName = displayName,
                        accountEmail = accountEmail,
                        accountHandle = accountChannelHandle,
                        accountImageUrl = accountImageUrl,
                        savedAccounts = savedAccounts,
                        activeInnerTubeCookie = innerTubeCookie,
                        activeDataSyncId = dataSyncId,
                        accountChannelsState = accountChannelsState,
                        extractedColorHex = accountUiState.extractedColorHex,
                        onAvatarPixelsReady = accountSettingsViewModel::processAvatarPixels,
                        onPrimaryAction = {
                            if (!isLoggedIn) {
                                showWebViewLogin = true
                            }
                        },
                        onSecondaryAction = {
                            if (isLoggedIn) {
                                onInnerTubeCookieChange("")
                                forgetAccount(context, clearWebAuthSession = true)
                            } else {
                                showTokenEditor = true
                            }
                        },
                        onSaveAccount = saveCurrentAccount,
                        onSwitchAccount = { account ->
                            homeViewModel.switchToAccount(
                                account = account,
                                forceSyncOnSwitch = false,
                            )
                        },
                        onSwitchAccountChannel = { channel ->
                            homeViewModel.switchToAccountChannel(
                                channel = channel,
                                forceSyncOnSwitch = false,
                            )
                        },
                        onRemoveAccount = { account ->
                            val existing = moe.rukamori.archivetune.utils.decodeSavedAccounts(savedAccountsJson)
                            onSavedAccountsJsonChange(encodeSavedAccounts(existing.filter { it.id != account.id }))
                        },
                        onAddAnotherAccount = {
                            showWebViewLogin = true
                        },
                    )
                }

                item {
                    ExpressiveSegmentedRow(
                        icon = painterResource(if (useSpotifyHome) R.drawable.spotify_icon else R.drawable.yt_music_icon),
                        title = stringResource(R.string.home_screen_provider),
                        subtitle = stringResource(R.string.home_screen_provider_desc),
                        selectedValue = useSpotifyHome,
                        onValueSelected = { isSpotify ->
                            if (isSpotify && !spotifyState.isAuthenticated) {
                                showSpotifyLogin = true
                            } else {
                                onUseSpotifyHomeChange(isSpotify)
                            }
                        },
                    )
                }

                item {
                    moe.rukamori.archivetune.ui.screens.settings.DarkModeSelector(
                        darkMode = darkMode,
                        onDarkModeChange = onDarkModeChange
                    )
                }

                item {
                    moe.rukamori.archivetune.ui.screens.settings.HomeBackgroundSelector(
                        homeBackgroundStyle = homeBackgroundStyle,
                        onHomeBackgroundStyleChange = onHomeBackgroundStyleChange
                    )
                }

                item {
                    moe.rukamori.archivetune.ui.screens.settings.player.PlaybackSourceSelector(
                        playbackSource = playbackSource,
                        onPlaybackSourceChange = onPlaybackSourceChange,
                        onEnableLosslessChange = onEnableLosslessChange
                    )
                }
                item(visible = enableLossless || playbackSource == PlaybackSource.FLAC) {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.provider_monochrome)) },
                        icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                        onClick = { activeLosslessSheet = "monochrome" },
                        showChevron = true,
                    )
                }

                item(visible = enableLossless || playbackSource == PlaybackSource.FLAC) {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.provider_qobuz)) },
                        description = qobuzAccountState.connectedEmail.takeIf { it.isNotBlank() },
                        icon = { Icon(painterResource(R.drawable.graphic_eq), null) },
                        onClick = { activeLosslessSheet = "qbdlx" },
                        showChevron = true,
                    )
                }
            }
        }
    }

    if (showTokenEditor) {
        TokenEditorDialog(
            innerTubeCookie = innerTubeCookie,
            visitorData = visitorData,
            dataSyncId = dataSyncId,
            accountNamePref = accountNamePref,
            accountEmail = accountEmail,
            accountChannelHandle = accountChannelHandle,
            onInnerTubeCookieChange = onInnerTubeCookieChange,
            onPoTokenChange = onLegacyPoTokenChange,
            onVisitorDataChange = onVisitorDataChange,
            onDataSyncIdChange = onDataSyncIdChange,
            onAccountNameChange = onAccountNameChange,
            onAccountEmailChange = onAccountEmailChange,
            onAccountChannelHandleChange = onAccountChannelHandleChange,
            onDismiss = { showTokenEditor = false },
        )
    }

    if (showSpotifyLogin) {
        SpotifyLoginSheet(
            uiState = spotifyState,
            onLoginWithEmail = spotifyAccountViewModel::loginWithEmail,
            onLoginWithPassword = spotifyAccountViewModel::loginWithPassword,
            onSubmitOtpCode = spotifyAccountViewModel::submitOtpCode,
            onCancelLogin = spotifyAccountViewModel::cancelLogin,
            onDismiss = { showSpotifyLogin = false },
            onLoginWithGoogle = spotifyAccountViewModel::loginWithGoogle,
            onConnected = {
                onUseSpotifyHomeChange(true)
            },
        )
    }

    if (activeLosslessSheet == "monochrome") {
        MonochromeConfigSheet(
            enabled = enableMonochrome,
            onEnabledChange = onEnableMonochromeChange,
            serversRaw = monochromeServers,
            onServersRawChange = onMonochromeServersChange,
        ) { activeLosslessSheet = null }
    }

    if (activeLosslessSheet == "qbdlx") {
        QobuzConfigSheet(
            enabled = enableQobuz,
            onEnabledChange = onEnableQobuzChange,
            connectedEmail = qobuzAccountState.connectedEmail,
            isLoading = qobuzAccountState.isLoading,
            error = qobuzAccountState.error,
            onConnect = qobuzAccountViewModel::connect,
            onDisconnect = qobuzAccountViewModel::disconnect,
            onClearError = qobuzAccountViewModel::clearError,
            appId = qobuzAppId,
            onAppIdChange = onQobuzAppIdChange,
            appSecret = qobuzAppSecret,
            onAppSecretChange = onQobuzAppSecretChange,
            userAuthToken = qobuzUserAuthToken,
            onUserAuthTokenChange = onQobuzUserAuthTokenChange,
        ) { activeLosslessSheet = null }
    }

    if (showWebViewLogin) {
        Dialog(
            onDismissRequest = { showWebViewLogin = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val loginNavController = remember(context) {
                object : NavHostController(context) {
                    override fun navigateUp(): Boolean {
                        showWebViewLogin = false
                        return true
                    }
                    override fun popBackStack(): Boolean {
                        showWebViewLogin = false
                        return true
                    }
                }.apply {
                    navigatorProvider.addNavigator(androidx.navigation.compose.ComposeNavigator())
                    navigatorProvider.addNavigator(androidx.navigation.compose.DialogNavigator())
                }
            }
            LoginScreen(
                navController = loginNavController,
            )
        }
    }
}

@Composable
private fun OnboardingLookPreviewCard(
    darkMode: DarkMode,
    homeBackgroundStyle: HomeBackgroundStyle,
    useSpotifyHome: Boolean,
    playbackSource: PlaybackSource,
    modifier: Modifier = Modifier,
) {
    val systemDark = isSystemInDarkTheme()
    val previewDark =
        when (darkMode) {
            DarkMode.ON -> true
            DarkMode.OFF -> false
            DarkMode.AUTO -> systemDark
        }
    val surfaceColor by animateColorAsState(
        targetValue = if (previewDark) Color(0xFF0D0D18) else Color(0xFFF3EFFB),
        label = "PreviewSurface",
    )
    val accentTop by animateColorAsState(
        targetValue =
            when (homeBackgroundStyle) {
                HomeBackgroundStyle.OFF -> surfaceColor
                HomeBackgroundStyle.LAVA -> Color(0xFF3E1838)
                HomeBackgroundStyle.SPACE -> Color(0xFF101936)
                HomeBackgroundStyle.MESH -> Color(0xFF28184B)
                HomeBackgroundStyle.CIRCLES, HomeBackgroundStyle.RINGS -> Color(0xFF23163D)
                else -> if (previewDark) Color(0xFF1A0F2E) else Color(0xFFE3D7FA)
            },
        label = "PreviewAccentTop",
    )
    val textColor = if (previewDark) Color.White else Color(0xFF14121E)
    val mutedColor = if (previewDark) Color.White.copy(alpha = 0.72f) else Color(0xFF534E68)
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier =
            modifier
                .clip(shape)
                .background(Brush.verticalGradient(listOf(accentTop, surfaceColor)))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    shape = shape,
                )
                .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                    )
                    Text(
                        text = stringResource(R.string.onboarding_look_preview_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = mutedColor,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                ) {
                    Text(
                        text =
                            if (useSpotifyHome) {
                                stringResource(R.string.onboarding_look_preview_spotify)
                            } else {
                                stringResource(R.string.onboarding_look_preview_yt)
                            },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        Color(0xFF4F2CA8),
                                    ),
                                ),
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.music_note),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ariya",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            buildString {
                                append(
                                    if (playbackSource == PlaybackSource.FLAC) {
                                        stringResource(R.string.onboarding_look_preview_flac)
                                    } else {
                                        stringResource(R.string.onboarding_look_preview_yt_source)
                                    },
                                )
                                append(" · ")
                                append(homeBackgroundStyle.name.lowercase().replaceFirstChar { it.uppercase() })
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}





