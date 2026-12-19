/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.screens.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.screens.settings.components.playerAwareBottomInset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.ui.main.LocalPlayerConnection
import com.ariya.music.R
import moe.rukamori.archivetune.constants.*
import moe.rukamori.archivetune.discord.DiscordAuthCoordinator
import moe.rukamori.archivetune.discord.DiscordAuthorizationSession
import moe.rukamori.archivetune.discord.DiscordIpcPresenceClient
import moe.rukamori.archivetune.discord.DiscordOAuthRepository
import moe.rukamori.archivetune.playback.host.refreshDiscordNow
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.component.PreferenceEntry
import moe.rukamori.archivetune.ui.component.PreferenceGroup
import moe.rukamori.archivetune.ui.component.PreferenceGroupScope
import moe.rukamori.archivetune.ui.component.SwitchPreference
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.ArtworkStorage
import moe.rukamori.archivetune.utils.rememberPreference
import timber.log.Timber

enum class ActivitySource { ARTIST, ALBUM, SONG, APP }

private enum class DiscordAuthorizationUiMode { Idle, Waiting, Success, Failure }

internal val DiscordLargeTextOptions = listOf("song", "artist", "album", "app", "custom", "dontshow")
internal val DiscordImageTypeOptions = listOf("thumbnail", "artist", "appicon", "custom", "dontshow")

private val DiscordBlurple = Color(0xFF5865F2)
private val DiscordBlurpleSoft = Color(0xFF949CF7)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordSettings(navController: NavController) {
    val playerConnection = LocalPlayerConnection.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val thresholdPx = remember(density) { with(density) { 48.dp.toPx() } }
    val songState = playerConnection?.currentSong?.collectAsStateWithLifecycle(initialValue = null)
    val playlistTitleState = playerConnection?.queueTitle?.collectAsStateWithLifecycle(initialValue = null)
    val song = songState?.value
    val playlistTitle = playlistTitleState?.value
    val currentPositionMs = playerConnection?.player?.currentPosition ?: 0L
    val isPlaying = playerConnection?.player?.isPlaying == true
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val localIpcAvailable = remember(context) { DiscordIpcPresenceClient.isAvailable(context) }

    var discordToken by rememberPreference(DiscordTokenKey, "")
    var discordUsername by rememberPreference(DiscordUsernameKey, "")
    var discordName by rememberPreference(DiscordNameKey, "")
    var discordAvatarUrl by rememberPreference(DiscordAvatarUrlKey, "")
    var authorizedToken by rememberSaveable { mutableStateOf("") }
    var authorizedUsername by rememberSaveable { mutableStateOf("") }
    var authorizedName by rememberSaveable { mutableStateOf("") }
    var authorizedAvatarUrl by rememberSaveable { mutableStateOf("") }
    var accountLookupError by rememberSaveable { mutableStateOf<String?>(null) }
    var isAccountLoading by remember { mutableStateOf(false) }
    var lookupRetryNonce by remember { mutableIntStateOf(0) }
    var showLogoutConfirm by rememberSaveable { mutableStateOf(false) }
    var savedAuthState by rememberSaveable { mutableStateOf("") }
    var savedAuthCodeVerifier by rememberSaveable { mutableStateOf("") }
    var authorizationSession by remember {
        mutableStateOf(
            DiscordOAuthRepository.restoreOrCreateAuthorizationSession(
                state = savedAuthState,
                codeVerifier = savedAuthCodeVerifier,
            ).also { session ->
                savedAuthState = session.state
                savedAuthCodeVerifier = session.codeVerifier
            },
        )
    }
    val rotateAuthorizationSession: () -> DiscordAuthorizationSession = {
        DiscordOAuthRepository.createAuthorizationSession().also { next ->
            savedAuthState = next.state
            savedAuthCodeVerifier = next.codeVerifier
            authorizationSession = next
        }
    }
    var authorizationUiModeName by rememberSaveable {
        mutableStateOf(DiscordAuthorizationUiMode.Idle.name)
    }
    var authorizationMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val authorizationUiMode =
        remember(authorizationUiModeName) {
            DiscordAuthorizationUiMode.entries.firstOrNull { it.name == authorizationUiModeName }
                ?: DiscordAuthorizationUiMode.Idle
        }

    val discordTokenExpiresAt by rememberPreference(DiscordTokenExpiresAtKey, 0L)

    LaunchedEffect(discordTokenExpiresAt) {
        currentTimeMillis = System.currentTimeMillis()
        if (discordTokenExpiresAt > currentTimeMillis) {
            delay((discordTokenExpiresAt - currentTimeMillis).coerceAtLeast(1_000L))
            currentTimeMillis = System.currentTimeMillis()
        }
    }

    LaunchedEffect(discordToken, lookupRetryNonce) {
        val token = discordToken
        if (token.isBlank()) {
            authorizedToken = ""
            authorizedUsername = ""
            authorizedName = ""
            authorizedAvatarUrl = ""
            accountLookupError = null
            isAccountLoading = false
            return@LaunchedEffect
        }

        if (token == authorizedToken) {
            authorizedToken = ""
        }

        isAccountLoading = true
        accountLookupError = null
        try {
            val activeToken = DiscordOAuthRepository.getValidAccessToken(context) ?: token
            val account = DiscordOAuthRepository.fetchAccount(activeToken)
            discordUsername = account.username
            discordName = account.displayName
            discordAvatarUrl = account.avatarUrl.orEmpty()
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Exception) {
            Timber.tag("DiscordSettings").w(err, "Discord account lookup failed")
            accountLookupError = err.message ?: context.getString(R.string.discord_account_lookup_failed)
        } finally {
            isAccountLoading = false
        }
    }

    val (discordRPC, onDiscordRPCChange) =
        rememberPreference(
            key = EnableDiscordRPCKey,
            defaultValue = true,
        )

    LaunchedEffect(discordToken, discordRPC) {
        if (discordRPC && (discordToken.isNotBlank() || localIpcAvailable)) {
            Timber.tag("DiscordSettings").d("Discord Rich Presence enabled, MusicService handles sync")
        } else {
            Timber.tag("DiscordSettings").d("Discord Rich Presence disabled or disconnected, MusicService handles stop")
        }
    }

    val activeDiscordToken = authorizedToken.ifBlank { discordToken }
    val activeDiscordUsername = authorizedUsername.ifBlank { discordUsername }
    val activeDiscordName = authorizedName.ifBlank { discordName }
    val activeDiscordAvatarUrl = authorizedAvatarUrl.ifBlank { discordAvatarUrl }
    val isLoggedIn = remember(activeDiscordToken) { activeDiscordToken.isNotBlank() }
    val isAccessTokenExpired =
        remember(isLoggedIn, discordTokenExpiresAt, currentTimeMillis) {
            isLoggedIn && DiscordOAuthRepository.isTokenExpired(discordTokenExpiresAt, currentTimeMillis)
        }
    val accountDisplayName =
        remember(isLoggedIn, activeDiscordName, activeDiscordUsername, context) {
            when {
                activeDiscordName.isNotBlank() -> activeDiscordName
                activeDiscordUsername.isNotBlank() -> activeDiscordUsername
                isLoggedIn -> context.getString(R.string.account)
                else -> context.getString(R.string.not_logged_in)
            }
        }

    val launchAuthorization: () -> Unit = {
        val session = rotateAuthorizationSession()
        authorizationMessage = null
        authorizationUiModeName = DiscordAuthorizationUiMode.Waiting.name

        runCatching {
            val intent =
                Intent(Intent.ACTION_VIEW, session.authorizationUri).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    if (context !is Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
            context.startActivity(intent)
        }.onFailure { err ->
            Timber.tag("DiscordSettings").w(err, "Unable to launch Discord authorization")
            authorizationUiModeName = DiscordAuthorizationUiMode.Failure.name
            authorizationMessage = err.message ?: context.getString(R.string.discord_authorization_failed)
        }
    }

    LaunchedEffect(authorizationSession.state, authorizationUiMode) {
        if (authorizationUiMode != DiscordAuthorizationUiMode.Waiting) {
            return@LaunchedEffect
        }

        DiscordAuthCoordinator.redirects.collectLatest { redirect ->
            if (redirect.getQueryParameter("state") != authorizationSession.state) {
                return@collectLatest
            }

            DiscordOAuthRepository
                .completeAuthorization(
                    context = context,
                    session = authorizationSession,
                    redirect = redirect,
                ).onSuccess { session ->
                    val account =
                        session.account
                            ?: runCatching { DiscordOAuthRepository.fetchAccount(session.accessToken) }.getOrNull()

                    authorizedToken = session.accessToken
                    authorizedUsername = account?.username.orEmpty()
                    authorizedName = account?.displayName.orEmpty()
                    authorizedAvatarUrl = account?.avatarUrl.orEmpty()
                    discordUsername = authorizedUsername
                    discordName = authorizedName
                    discordAvatarUrl = authorizedAvatarUrl
                    accountLookupError = null
                    authorizationMessage = context.getString(R.string.discord_authorization_success)
                    authorizationUiModeName = DiscordAuthorizationUiMode.Success.name
                    rotateAuthorizationSession()
                    coroutineScope.launch {
                        playerConnection?.service?.refreshDiscordNow()
                    }
                }.onFailure { err ->
                    Timber.tag("DiscordSettings").w(err, "Discord authorization completion failed")
                    authorizationMessage = err.message ?: context.getString(R.string.discord_authorization_failed)
                    authorizationUiModeName = DiscordAuthorizationUiMode.Failure.name
                    rotateAuthorizationSession()
                }
        }
    }

    LaunchedEffect(authorizationUiMode) {
        if (authorizationUiMode == DiscordAuthorizationUiMode.Success ||
            authorizationUiMode == DiscordAuthorizationUiMode.Failure
        ) {
            delay(3200)
            if (authorizationUiModeName == authorizationUiMode.name) {
                authorizationUiModeName = DiscordAuthorizationUiMode.Idle.name
                authorizationMessage = null
            }
        }
    }

    BackHandler(enabled = authorizationUiMode == DiscordAuthorizationUiMode.Waiting) {
        authorizationUiModeName = DiscordAuthorizationUiMode.Idle.name
        authorizationMessage = null
        rotateAuthorizationSession()
    }

    val largeImageType by rememberPreference(key = DiscordLargeImageTypeKey, defaultValue = "thumbnail")
    val smallImageType by rememberPreference(key = DiscordSmallImageTypeKey, defaultValue = "artist")
    LaunchedEffect(largeImageType, smallImageType) {
        ArtworkStorage.removeBySongId(context, song?.song?.id ?: return@LaunchedEffect)
    }

    val hazeState = remember { HazeState() }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.discord_integration)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        scrollable = false,
        hazeState = hazeState,
        scrollProgress = {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / thresholdPx).coerceIn(0f, 1f)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        actions = {
            var threeDotMenuExpanded by remember { mutableStateOf(false) }

            IconButton(onClick = { threeDotMenuExpanded = true }) {
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = null,
                )
            }

            DropdownMenu(
                expanded = threeDotMenuExpanded,
                onDismissRequest = { threeDotMenuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.experiment_settings)) },
                    onClick = {
                        threeDotMenuExpanded = false
                        navController.navigate("settings/discord/experimental")
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.experiment),
                            contentDescription = null,
                        )
                    },
                )
            }
        },
    ) { headerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    top = headerPadding.calculateTopPadding() + 8.dp,
                    bottom = SettingsDimensions.ScreenBottomPadding + playerAwareBottomInset(),
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
                item {
                    PreferenceGroup(title = stringResource(R.string.account)) {
                        DiscordAccountGroupCard(
                            displayName = accountDisplayName,
                            username = activeDiscordUsername,
                            avatarUrl = activeDiscordAvatarUrl.takeIf { it.isNotBlank() },
                            isLoggedIn = isLoggedIn,
                            localIpcAvailable = localIpcAvailable,
                            isAccountLoading = isAccountLoading,
                            accountLookupError = accountLookupError,
                            onRetryAccountLookup = { lookupRetryNonce++ },
                            authorizationUiMode = authorizationUiMode,
                            authorizationMessage = authorizationMessage,
                            isAccessTokenExpired = isAccessTokenExpired,
                            discordRpcEnabled = discordRPC,
                            onDiscordRpcEnabledChange = onDiscordRPCChange,
                            onReauthorize = launchAuthorization,
                            onPrimaryAction = {
                                if (isLoggedIn) {
                                    showLogoutConfirm = true
                                } else {
                                    launchAuthorization()
                                }
                            },
                            primaryActionEnabled = authorizationUiMode != DiscordAuthorizationUiMode.Waiting,
                        )
                    }
                }

                item {
                    DiscordRpcCustomizationContent(
                        song = song,
                        positionMs = currentPositionMs,
                        isPlaying = isPlaying,
                        playlistTitle = playlistTitle.orEmpty(),
                        canTestRpc = playerConnection != null,
                        onTestRpc = { playerConnection?.service?.refreshDiscordNow() ?: false },
                        onOpenExperimental = { navController.navigate("settings/discord/experimental") },
                        snackbarHostState = snackbarHostState,
                    )
                }
            }

            if (showLogoutConfirm) {
                AlertDialog(
                    onDismissRequest = { showLogoutConfirm = false },
                    title = { Text(stringResource(R.string.logout_confirm_title)) },
                    text = { Text(stringResource(R.string.logout_confirm_message)) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showLogoutConfirm = false
                                coroutineScope.launch {
                                    runCatching { DiscordOAuthRepository.clearSession(context) }
                                    runCatching { DiscordPresenceManager.clearNow(context) }
                                    DiscordPresenceManager.stop()
                                    playerConnection?.service?.refreshDiscordNow()
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.discord_disconnected_notice),
                                    )
                                }
                                authorizedToken = ""
                                authorizedUsername = ""
                                authorizedName = ""
                                authorizedAvatarUrl = ""
                                accountLookupError = null
                                authorizationUiModeName = DiscordAuthorizationUiMode.Idle.name
                                authorizationMessage = null
                                rotateAuthorizationSession()
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(stringResource(R.string.logout_confirm_yes))
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { showLogoutConfirm = false },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(stringResource(R.string.logout_confirm_no))
                        }
                    },
                )
            }
        }
}

private fun PreferenceGroupScope.DiscordAccountGroupCard(
    displayName: String,
    username: String,
    avatarUrl: String?,
    isLoggedIn: Boolean,
    localIpcAvailable: Boolean,
    isAccountLoading: Boolean,
    accountLookupError: String?,
    onRetryAccountLookup: () -> Unit,
    authorizationUiMode: DiscordAuthorizationUiMode,
    authorizationMessage: String?,
    isAccessTokenExpired: Boolean,
    discordRpcEnabled: Boolean,
    onDiscordRpcEnabledChange: (Boolean) -> Unit,
    onReauthorize: () -> Unit,
    onPrimaryAction: () -> Unit,
    primaryActionEnabled: Boolean,
) {
    item {
        val context = LocalContext.current
        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val avatarImageRequest =
            remember(context, avatarUrl) {
                avatarUrl?.takeIf { it.isNotBlank() }?.let {
                    ImageRequest
                        .Builder(context)
                        .data(it)
                        .size(256, 256)
                        .build()
                }
            }
        val statusDotColor =
            when {
                isLoggedIn && !isAccessTokenExpired -> Color(0xFF23A55A)
                isAccessTokenExpired || authorizationUiMode == DiscordAuthorizationUiMode.Waiting -> Color(0xFFF0B232)
                authorizationUiMode == DiscordAuthorizationUiMode.Failure -> Color(0xFFF23F43)
                localIpcAvailable -> Color(0xFF23A55A)
                else -> MaterialTheme.colorScheme.outline
            }
        val statusBadgeText =
            when {
                isLoggedIn && isAccessTokenExpired -> stringResource(R.string.discord_status_expired_badge)
                isLoggedIn -> stringResource(R.string.discord_status_connected_badge)
                localIpcAvailable -> stringResource(R.string.discord_status_local_badge)
                else -> stringResource(R.string.discord_status_offline_badge)
            }
        val badgeBgColor =
            when {
                isLoggedIn && isAccessTokenExpired -> MaterialTheme.colorScheme.errorContainer
                isLoggedIn || localIpcAvailable -> Color(0xFF23A55A).copy(alpha = 0.16f)
                else -> MaterialTheme.colorScheme.surfaceContainerHighest
            }
        val badgeContentColor =
            when {
                isLoggedIn && isAccessTokenExpired -> MaterialTheme.colorScheme.onErrorContainer
                isLoggedIn || localIpcAvailable -> if (isDark) Color(0xFF6CE59A) else Color(0xFF147D3F)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
        val dotCutoutColor = MaterialTheme.colorScheme.surfaceContainerLow

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(modifier = Modifier.size(54.dp)) {
                    if (avatarImageRequest != null) {
                        AsyncImage(
                            model = avatarImageRequest,
                            contentDescription = displayName,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(DiscordBlurple.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.discord),
                                contentDescription = null,
                                tint = if (isDark) DiscordBlurpleSoft else DiscordBlurple,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Box(
                        modifier =
                            Modifier
                                .size(15.dp)
                                .align(Alignment.BottomEnd)
                                .clip(CircleShape)
                                .background(dotCutoutColor)
                                .padding(2.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(statusDotColor),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (username.isNotBlank()) {
                        Text(
                            text = "@$username",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = badgeBgColor,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            text = statusBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeContentColor,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            val helperCopy =
                when {
                    isLoggedIn && !isAccessTokenExpired -> stringResource(R.string.discord_account_ready)
                    isLoggedIn && isAccessTokenExpired -> stringResource(R.string.discord_reauthorize_required_description)
                    localIpcAvailable -> stringResource(R.string.discord_local_ipc_available)
                    else -> stringResource(R.string.discord_not_connected_hint)
                }
            Text(
                text = helperCopy,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isLoggedIn) {
                    OutlinedButton(
                        onClick = onPrimaryAction,
                        enabled = primaryActionEnabled,
                        modifier = Modifier.weight(1f),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.logout),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.discord_disconnect_action),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isAccessTokenExpired) {
                        Button(
                            onClick = onReauthorize,
                            enabled = primaryActionEnabled,
                            modifier = Modifier.weight(1f),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text(
                                text = stringResource(R.string.discord_reauthorize_action),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onPrimaryAction,
                        enabled = primaryActionEnabled,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = DiscordBlurple,
                                contentColor = Color.White,
                            ),
                        modifier = Modifier.fillMaxWidth(),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.login),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.discord_connect_action),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    item(
        visible = authorizationUiMode != DiscordAuthorizationUiMode.Idle || isAccountLoading || accountLookupError != null,
    ) {
        AnimatedVisibility(visible = true) {
            when {
                authorizationUiMode != DiscordAuthorizationUiMode.Idle -> {
                    val sessionSummary =
                        when (authorizationUiMode) {
                            DiscordAuthorizationUiMode.Waiting -> stringResource(R.string.discord_waiting_for_authorization)
                            DiscordAuthorizationUiMode.Success -> authorizationMessage ?: stringResource(R.string.discord_authorization_success)
                            DiscordAuthorizationUiMode.Failure -> authorizationMessage ?: stringResource(R.string.discord_authorization_failed)
                            DiscordAuthorizationUiMode.Idle -> ""
                        }
                    PreferenceEntry(
                        title = { Text(sessionSummary) },
                        icon = {
                            if (authorizationUiMode == DiscordAuthorizationUiMode.Waiting) {
                                CircularWavyProgressIndicator(modifier = Modifier.size(24.dp))
                            } else {
                                Icon(
                                    painter =
                                        painterResource(
                                            when (authorizationUiMode) {
                                                DiscordAuthorizationUiMode.Success -> R.drawable.check
                                                DiscordAuthorizationUiMode.Failure -> R.drawable.close
                                                DiscordAuthorizationUiMode.Idle,
                                                DiscordAuthorizationUiMode.Waiting,
                                                -> R.drawable.discord
                                            },
                                        ),
                                    contentDescription = null,
                                )
                            }
                        },
                    )
                }

                isAccountLoading -> {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.discord_account_checking)) },
                        icon = { CircularWavyProgressIndicator(modifier = Modifier.size(24.dp)) },
                    )
                }

                accountLookupError != null -> {
                    PreferenceEntry(
                        title = { Text(stringResource(R.string.discord_account_lookup_failed)) },
                        description = accountLookupError,
                        icon = { Icon(painterResource(R.drawable.error), null) },
                        trailingContent = {
                            TextButton(
                                onClick = onRetryAccountLookup,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(R.string.retry))
                            }
                        },
                    )
                }
            }
        }
    }

    item {
        SwitchPreference(
            title = { Text(stringResource(R.string.enable_discord_rpc)) },
            description =
                when {
                    isLoggedIn && !isAccessTokenExpired -> stringResource(R.string.discord_account_ready)
                    localIpcAvailable -> stringResource(R.string.discord_local_ipc_available)
                    else -> stringResource(R.string.discord_login_description)
                },
            icon = { Icon(painterResource(R.drawable.status), null) },
            checked = discordRpcEnabled,
            onCheckedChange = onDiscordRpcEnabledChange,
        )
    }
}

@Composable
internal fun activitySourceLabel(source: ActivitySource): String =
    when (source) {
        ActivitySource.ARTIST -> stringResource(R.string.artist_name)
        ActivitySource.ALBUM -> stringResource(R.string.album_name)
        ActivitySource.SONG -> stringResource(R.string.song_title)
        ActivitySource.APP -> stringResource(R.string.app_name)
    }

@Composable
internal fun discordPresenceStatusLabel(value: String): String =
    when (value) {
        "online" -> stringResource(R.string.discord_presence_online)
        "dnd" -> stringResource(R.string.discord_presence_do_not_disturb)
        "idle" -> stringResource(R.string.discord_presence_idle)
        "streaming" -> stringResource(R.string.discord_presence_streaming)
        else -> stringResource(R.string.discord_presence_online)
    }

@Composable
internal fun discordPlatformLabel(value: String): String =
    when (value) {
        "desktop" -> stringResource(R.string.discord_platform_desktop)
        "xbox" -> stringResource(R.string.discord_platform_xbox)
        "samsung" -> stringResource(R.string.discord_platform_samsung)
        "ios" -> stringResource(R.string.discord_platform_ios)
        "android" -> stringResource(R.string.discord_platform_android)
        "embedded" -> stringResource(R.string.discord_platform_embedded)
        "ps4" -> stringResource(R.string.discord_platform_ps4)
        "ps5" -> stringResource(R.string.discord_platform_ps5)
        else -> stringResource(R.string.discord_platform_android)
    }

@Composable
internal fun discordActivityTypeLabel(value: String): String =
    when (value) {
        "PLAYING" -> stringResource(R.string.discord_activity_type_playing_label)
        "STREAMING" -> stringResource(R.string.discord_activity_type_streaming_label)
        "LISTENING" -> stringResource(R.string.discord_activity_type_listening_label)
        "WATCHING" -> stringResource(R.string.discord_activity_type_watching_label)
        "COMPETING" -> stringResource(R.string.discord_activity_type_competing_label)
        else -> value
    }

@Composable
internal fun discordImageTypeLabel(value: String): String =
    when (value.lowercase()) {
        "thumbnail" -> stringResource(R.string.discord_image_album_artwork)
        "artist" -> stringResource(R.string.discord_image_artist_artwork)
        "appicon" -> stringResource(R.string.app_icon)
        "custom" -> stringResource(R.string.custom)
        "dontshow" -> stringResource(R.string.dont_show)
        else -> value
    }

@Composable
internal fun discordLargeTextSourceLabel(value: String): String =
    when (value.lowercase()) {
        "song" -> stringResource(R.string.song_title)
        "artist" -> stringResource(R.string.artist_name)
        "album" -> stringResource(R.string.album_name)
        "app" -> stringResource(R.string.app_name)
        "custom" -> stringResource(R.string.custom)
        "dontshow" -> stringResource(R.string.dont_show)
        else -> value
    }
