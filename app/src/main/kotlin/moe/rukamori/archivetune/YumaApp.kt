package moe.rukamori.archivetune

import android.app.UiModeManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.first
import moe.rukamori.archivetune.app.init.rememberAppSplashState
import moe.rukamori.archivetune.constants.AmbientCanvasPresetKey
import moe.rukamori.archivetune.constants.AppFontPreference
import moe.rukamori.archivetune.constants.AppearanceStyleKey
import moe.rukamori.archivetune.constants.CropThumbnailToSquareKey
import moe.rukamori.archivetune.constants.CustomFontUriKey
import moe.rukamori.archivetune.constants.CustomThemeColorKey
import moe.rukamori.archivetune.constants.DarkModeKey
import moe.rukamori.archivetune.constants.DisableAnimationsKey
import moe.rukamori.archivetune.constants.DotMatrixAccentsKey
import moe.rukamori.archivetune.constants.DynamicThemeKey
import moe.rukamori.archivetune.constants.FontPreferenceKey
import moe.rukamori.archivetune.constants.HomeBackgroundBrightnessKey
import moe.rukamori.archivetune.constants.HomeBackgroundParallaxEnabledKey
import moe.rukamori.archivetune.constants.HomeBackgroundParallaxStrengthKey
import moe.rukamori.archivetune.constants.HomeBackgroundStyle
import moe.rukamori.archivetune.constants.HomeBackgroundStyleKey
import moe.rukamori.archivetune.constants.MarqueeEnabledKey
import moe.rukamori.archivetune.constants.PureBlackKey
import moe.rukamori.archivetune.constants.RandomHomeBackgroundOnStartupKey
import moe.rukamori.archivetune.constants.SwipeToSongKey
import moe.rukamori.archivetune.constants.UpdateChannelKey
import moe.rukamori.archivetune.constants.UseSystemFontKey
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.onboarding.OnboardingViewModel
import moe.rukamori.archivetune.download.DownloadUtil
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.ui.PlayerViewModel
import moe.rukamori.archivetune.ui.component.BottomSheetPageState
import moe.rukamori.archivetune.ui.component.LocalBottomSheetPageState
import moe.rukamori.archivetune.ui.component.LocalMenuState
import moe.rukamori.archivetune.ui.component.MenuState
import moe.rukamori.archivetune.ui.component.YumaAmbientCanvas
import moe.rukamori.archivetune.ui.component.YumaCanvasPreset
import moe.rukamori.archivetune.ui.main.InAppUpdateHost
import moe.rukamori.archivetune.ui.main.LocalCropThumbnailToSquare
import moe.rukamori.archivetune.ui.main.LocalDatabase
import moe.rukamori.archivetune.ui.main.LocalDownloadUtil
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import moe.rukamori.archivetune.ui.main.LocalPureBlack
import moe.rukamori.archivetune.ui.main.LocalSwipeToSong
import moe.rukamori.archivetune.ui.main.LocalSyncUtils
import moe.rukamori.archivetune.ui.rememberDynamicThemeColor
import moe.rukamori.archivetune.ui.scaffold.ScaffoldShell
import moe.rukamori.archivetune.ui.screens.onboarding.OnboardingRoute
import moe.rukamori.archivetune.ui.screens.settings.DarkMode
import moe.rukamori.archivetune.ui.system.SystemBarController
import moe.rukamori.archivetune.ui.theme.AppearanceStyle
import moe.rukamori.archivetune.ui.theme.ArchiveTuneTheme
import moe.rukamori.archivetune.ui.utils.LocalAppContentObscured
import moe.rukamori.archivetune.utils.SyncUtils
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.isLowRamDevice
import moe.rukamori.archivetune.utils.rememberEnumPreference
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
fun YumaApp(
    activity: ComponentActivity,
    database: MusicDatabase,
    downloadUtil: DownloadUtil,
    syncUtils: SyncUtils,
    playerConnection: PlayerConnection?,
    systemBarController: SystemBarController,
    playerViewModel: PlayerViewModel,
    onboardingViewModel: OnboardingViewModel,
    pendingIntent: Intent?,
    onClearPendingIntent: () -> Unit,
    pendingBackupRestoreUri: Uri?,
    onClearPendingBackupRestoreUri: () -> Unit,
    aodModeLaunchRequestCount: Int,
    onResetAodLaunchRequestCount: () -> Unit,
    onNavControllerCreated: (NavHostController) -> Unit,
    onHandleIntent: (Intent?, NavHostController) -> Unit,
    isOnboardingCompleted: Boolean?,
    isReady: Boolean,
    onReadyChange: (Boolean) -> Unit,
) {
    val navController = rememberNavController()
    DisposableEffect(navController) {
        onNavControllerCreated(navController)
        onDispose {}
    }

    var playerExpansionFractionProvider by remember { mutableStateOf<() -> Float>({ 0f }) }
    val isHomeScreenVisible by remember {
        derivedStateOf { playerExpansionFractionProvider() < 0.7f }
    }

    val updateChannel by rememberEnumPreference(UpdateChannelKey, defaultValue = defaultUpdateChannel)

    val bottomSheetPageState = remember { BottomSheetPageState() }
    val menuState = remember { MenuState() }

    val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
    val customThemeColorValue by rememberPreference(CustomThemeColorKey, defaultValue = "default")
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val defaultDisableAnimations = remember(activity) { activity.applicationContext.isLowRamDevice() }
    val disableAnimations by rememberPreference(
        DisableAnimationsKey,
        defaultValue = defaultDisableAnimations,
    )
    val marqueeEnabled by rememberPreference(
        MarqueeEnabledKey,
        defaultValue = true,
    )
    val splashState =
        rememberAppSplashState(
            activity = activity,
            isReady = isReady,
            disableAnimations = disableAnimations,
            onReadyChange = onReadyChange,
        )
    val homeBackgroundStyle by
    rememberEnumPreference(
        HomeBackgroundStyleKey,
        HomeBackgroundStyle.TONAL,
    )

    val randomHomeBackgroundOnStartup by
    rememberPreference(
        RandomHomeBackgroundOnStartupKey,
        defaultValue = false,
    )

    val randomStartupStyle =
        remember(randomHomeBackgroundOnStartup) {
            HomeBackgroundStyle.entries.filterNot { it == HomeBackgroundStyle.OFF }.random()
        }

    val effectiveHomeBackgroundStyle =
        if (randomHomeBackgroundOnStartup) {
            randomStartupStyle
        } else {
            homeBackgroundStyle
        }

    val homeBackgroundParallaxEnabled by
    rememberPreference(
        HomeBackgroundParallaxEnabledKey,
        defaultValue = true,
    )
    val homeBackgroundParallaxStrength by rememberPreference(HomeBackgroundParallaxStrengthKey, defaultValue = 0.6f)
    val homeBackgroundBrightness by rememberPreference(HomeBackgroundBrightnessKey, defaultValue = 1f)
    val fontPreference by rememberEnumPreference(FontPreferenceKey, defaultValue = AppFontPreference.DEFAULT)
    val customFontUri by rememberPreference(CustomFontUriKey, defaultValue = "")
    val dotMatrixAccents by rememberPreference(DotMatrixAccentsKey, defaultValue = true)
    val legacyUseSystemFont by rememberPreference(UseSystemFontKey, defaultValue = false)
    val appearanceStyle by rememberEnumPreference(AppearanceStyleKey, defaultValue = AppearanceStyle.FROSTED_GLASS)
    val isSystemInDarkTheme = isSystemInDarkTheme()
    val useDarkTheme =
        remember(darkTheme, isSystemInDarkTheme, appearanceStyle) {
            appearanceStyle == AppearanceStyle.DARK_AMOLED ||
                (if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON)
        }
    val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = false)
    val pureBlack = (pureBlackEnabled && useDarkTheme) || appearanceStyle == AppearanceStyle.DARK_AMOLED
    val swipeToSong by rememberPreference(SwipeToSongKey, defaultValue = false)
    val cropThumbnailToSquare by rememberPreference(CropThumbnailToSquareKey, defaultValue = false)
    val ambientCanvasPresetName by rememberPreference(
        AmbientCanvasPresetKey,
        defaultValue = YumaCanvasPreset.None.name,
    )
    val ambientCanvasPreset = remember(ambientCanvasPresetName) {
        YumaCanvasPreset.entries.firstOrNull { it.name == ambientCanvasPresetName } ?: YumaCanvasPreset.None
    }
    val isPlaying = playerConnection?.isPlaying?.collectAsStateWithLifecycle()?.value ?: false

    val dynamicThemeColorState =
        rememberDynamicThemeColor(
            activity = activity,
            playerConnection = playerConnection,
            enableDynamicTheme = enableDynamicTheme,
            customThemeColorValue = customThemeColorValue,
            isSystemInDarkTheme = isSystemInDarkTheme,
        )

    LaunchedEffect(legacyUseSystemFont) {
        if (!legacyUseSystemFont) return@LaunchedEffect
        val preferences = activity.dataStore.data.first()
        if (preferences[FontPreferenceKey] == null) {
            activity.dataStore.edit { it[FontPreferenceKey] = AppFontPreference.SYSTEM.name }
        }
    }

    LaunchedEffect(isReady, darkTheme, appearanceStyle) {
        if (!isReady) return@LaunchedEffect
        val effectiveNightMode = if (appearanceStyle == AppearanceStyle.DARK_AMOLED) DarkMode.ON else darkTheme
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            activity.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(
                when (effectiveNightMode) {
                    DarkMode.ON -> UiModeManager.MODE_NIGHT_YES
                    DarkMode.OFF -> UiModeManager.MODE_NIGHT_NO
                    DarkMode.AUTO -> UiModeManager.MODE_NIGHT_AUTO
                },
            )
        } else {
            AppCompatDelegate.setDefaultNightMode(
                when (effectiveNightMode) {
                    DarkMode.ON -> AppCompatDelegate.MODE_NIGHT_YES
                    DarkMode.OFF -> AppCompatDelegate.MODE_NIGHT_NO
                    DarkMode.AUTO -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                },
            )
        }
    }

    ArchiveTuneTheme(
        darkTheme = useDarkTheme,
        pureBlack = pureBlack,
        appearanceStyle = appearanceStyle,
        themeColor = dynamicThemeColorState.themeColor,
        seedPalette = if (!enableDynamicTheme) dynamicThemeColorState.seedPalette else null,
        useSystemDynamicColor = dynamicThemeColorState.useSystemDynamicColor,
        disableAnimations = disableAnimations,
        fontPreference = fontPreference,
        customFontUri = customFontUri,
        dotMatrixAccents = dotMatrixAccents,
    ) {
        val appContext = androidx.compose.ui.platform.LocalContext.current
        LaunchedEffect(playerConnection) {
            if (playerConnection != null) {
                moe.rukamori.archivetune.together.nostr.Together.attach(playerConnection)
            } else {
                moe.rukamori.archivetune.together.nostr.Together.detach()
            }
        }
        LaunchedEffect(Unit) {
            moe.rukamori.archivetune.together.nostr.Together.notices.collect { notice ->
                android.widget.Toast.makeText(appContext, notice, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        CompositionLocalProvider(
            LocalAnimationsDisabled provides disableAnimations,
            LocalMarqueeEnabled provides marqueeEnabled,
            LocalDatabase provides database,
            LocalPlayerConnection provides playerConnection,
            LocalDownloadUtil provides downloadUtil,
            LocalSyncUtils provides syncUtils,
            LocalBottomSheetPageState provides bottomSheetPageState,
            LocalMenuState provides menuState,
            LocalPlayerAwareWindowInsets provides WindowInsets.systemBars,
            LocalPureBlack provides pureBlack,
            LocalSwipeToSong provides swipeToSong,
            LocalCropThumbnailToSquare provides cropThumbnailToSquare,
        ) {
            if (isOnboardingCompleted == null || !isReady) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator()
                }
                return@CompositionLocalProvider
            }

            if (isOnboardingCompleted == false || activity.intent.getBooleanExtra("force_onboarding", false)) {
                OnboardingRoute(viewModel = onboardingViewModel)
                return@CompositionLocalProvider
            }

            Box(modifier = Modifier.fillMaxSize()) {
                if (ambientCanvasPreset != YumaCanvasPreset.None) {
                    val isObscured = LocalAppContentObscured.current.value || playerExpansionFractionProvider() > 0.001f
                    YumaAmbientCanvas(
                        preset = ambientCanvasPreset,
                        isPlaying = isPlaying,
                        pureBlack = pureBlack,
                        isObscured = isObscured,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                ScaffoldShell(
                    activity = activity,
                    navController = navController,
                    database = database,
                    downloadUtil = downloadUtil,
                    syncUtils = syncUtils,
                    playerConnection = playerConnection,
                    systemBarController = systemBarController,
                    playerViewModel = playerViewModel,
                    bottomSheetPageState = bottomSheetPageState,
                    menuState = menuState,
                    updateChannel = updateChannel,
                    isHomeScreenVisible = isHomeScreenVisible,
                    playerExpansionFraction = { playerExpansionFractionProvider() },
                    onExpansionFraction = { playerExpansionFractionProvider = it },
                    disableAnimations = disableAnimations,
                    marqueeEnabled = marqueeEnabled,
                    splashEnabled = splashState.splashEnabled,
                    useDarkTheme = useDarkTheme,
                    pureBlack = pureBlack,
                    hasAmbientCanvas = ambientCanvasPreset != YumaCanvasPreset.None,
                    homeBackgroundStyle = effectiveHomeBackgroundStyle,
                    homeBackgroundParallaxEnabled = homeBackgroundParallaxEnabled,
                    homeBackgroundParallaxStrength = homeBackgroundParallaxStrength,
                    homeBackgroundBrightness = homeBackgroundBrightness,
                    contentAlpha = splashState.contentAlpha,
                    contentVisible = splashState.contentVisible,
                    onBurstStart = splashState.onBurstStart,
                    splashDone = splashState.splashDone,
                    onSplashDismiss = splashState.onSplashDismiss,
                    pendingIntent = pendingIntent,
                    onClearPendingIntent = onClearPendingIntent,
                    pendingBackupRestoreUri = pendingBackupRestoreUri,
                    onClearPendingBackupRestoreUri = onClearPendingBackupRestoreUri,
                    aodModeLaunchRequestCount = aodModeLaunchRequestCount,
                    onResetAodLaunchRequestCount = onResetAodLaunchRequestCount,
                    onHandleIntent = onHandleIntent,
                )
                InAppUpdateHost(
                    activity = activity,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

