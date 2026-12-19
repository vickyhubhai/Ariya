/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings.account.modals

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import com.ariya.music.R
import moe.rukamori.archivetune.spotify.SpotifyAccountUiState
import moe.rukamori.archivetune.spotify.SpotifyAccountViewModel
import moe.rukamori.archivetune.ui.screens.login.BROWSER_LOGIN_URL
import moe.rukamori.archivetune.ui.screens.login.LOGIN_ROUTE
import moe.rukamori.archivetune.ui.screens.login.buildLoginRoute
import moe.rukamori.archivetune.ui.screens.login.buildEmailHintLoginUrl
import moe.rukamori.archivetune.ui.screens.settings.AccountDialogsActions
import moe.rukamori.archivetune.ui.screens.settings.AccountDialogsState
import moe.rukamori.archivetune.ui.screens.settings.TokenEditorDialogActions
import moe.rukamori.archivetune.ui.screens.settings.TokenEditorDialogState
import moe.rukamori.archivetune.ui.screens.settings.account.session.AccountSessionData
import moe.rukamori.archivetune.ui.screens.settings.previewSecureValue
import kotlin.time.Duration.Companion.milliseconds

internal class AccountModalsWiring(
    val showAccountMenu: Boolean,
    val openAccountMenu: () -> Unit,
    val dismissAccountMenu: () -> Unit,
    val showToken: Boolean,
    val tokenActionTitle: String,
    val tokenPreview: String?,
    val revealToken: () -> Unit,
    val hideToken: () -> Unit,
    val openTokenEditor: () -> Unit,
    val openSpotifyLogin: () -> Unit,
    val openSpotifyOptions: () -> Unit,
    val openLoginChoice: () -> Unit,
    val openUnsavedAccountDialog: () -> Unit,
    val dialogsState: AccountDialogsState,
    val dialogsActions: AccountDialogsActions,
)

@Composable
internal fun rememberAccountModalsCoordinator(
    session: AccountSessionData,
    spotifyAccountViewModel: SpotifyAccountViewModel,
    spotifyState: SpotifyAccountUiState,
    navController: NavController,
    onSaveCurrentAccount: () -> Unit,
): AccountModalsWiring {
    var showAccountMenu by remember { mutableStateOf(false) }
    var showSpotifyOptionsDialog by remember { mutableStateOf(false) }
    var showSpotifyLogin by rememberSaveable { mutableStateOf(false) }
    var showToken by remember { mutableStateOf(false) }
    var showTokenEditor by remember { mutableStateOf(false) }
    var showUnsavedAccountDialog by remember { mutableStateOf(false) }
    var showLoginChoiceDialog by remember { mutableStateOf(false) }
    var nativePickerLaunched by remember { mutableStateOf(false) }

    val nativeAccountLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            nativePickerLaunched = false
            val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (result.resultCode == Activity.RESULT_OK && !email.isNullOrBlank()) {
                showLoginChoiceDialog = false
                navigateToLogin(navController, buildLoginRoute(buildEmailHintLoginUrl(email)))
            } else {
                // Backed out of the system picker: reopen the dark choice dialog. Toggling the
                // flag (it was cleared before launching) re-creates its window on return.
                showLoginChoiceDialog = true
            }
        }

    val launchNativeAccountPicker = {
        if (!nativePickerLaunched) {
            nativePickerLaunched = true
            // Close the dialog before the external activity. A dialog window left open while the
            // app is stopped is not re-attached on return, which would leave the screen inert.
            showLoginChoiceDialog = false
            // Framework account chooser: no GET_ACCOUNTS permission is required, and it only
            // lists accounts already registered on this device.
            val intent =
                AccountManager.newChooseAccountIntent(
                    null,
                    null,
                    arrayOf("com.google"),
                    null,
                    null,
                    null,
                    null,
                )
            runCatching { nativeAccountLauncher.launch(intent) }
                .onFailure {
                    nativePickerLaunched = false
                    showLoginChoiceDialog = false
                    navigateToLogin(navController, buildLoginRoute(BROWSER_LOGIN_URL))
                }
        }
    }

    LaunchedEffect(session.isLoggedIn) {
        if (!session.isLoggedIn) {
            showToken = false
        }
    }

    LaunchedEffect(showToken) {
        if (showToken) {
            delay(5000.milliseconds)
            showToken = false
        }
    }

    val tokenActionTitle =
        when {
            !session.isLoggedIn -> stringResource(R.string.advanced_login)
            showToken -> stringResource(R.string.token_shown)
            else -> stringResource(R.string.token_hidden)
        }

    val tokenPreview =
        if (session.isLoggedIn && session.innerTubeCookie.isNotBlank()) {
            previewSecureValue(session.innerTubeCookie)
        } else {
            null
        }

    val dialogsState =
        AccountDialogsState(
            showSpotifyLogin = showSpotifyLogin,
            showSpotifyOptionsDialog = showSpotifyOptionsDialog,
            showLoginChoiceDialog = showLoginChoiceDialog,
            showTokenEditor = showTokenEditor,
            showUnsavedAccountDialog = showUnsavedAccountDialog,
            spotifyState = spotifyState,
            showSpotifyPlaylists = session.showSpotifyPlaylists,
            tokenEditorState =
                TokenEditorDialogState(
                    innerTubeCookie = session.innerTubeCookie,
                    visitorData = session.visitorData,
                    dataSyncId = session.dataSyncId,
                    accountNamePref = session.accountNamePref,
                    accountEmail = session.accountEmail,
                    accountChannelHandle = session.accountChannelHandle,
                ),
        )

    val dialogsActions =
        AccountDialogsActions(
            onDismissSpotifyLogin = { showSpotifyLogin = false },
            onSpotifyEmailLogin = spotifyAccountViewModel::loginWithEmail,
            onSpotifyPasswordLogin = spotifyAccountViewModel::loginWithPassword,
            onSpotifyGoogleLogin = spotifyAccountViewModel::loginWithGoogle,
            onSpotifyOtpSubmit = spotifyAccountViewModel::submitOtpCode,
            onSpotifyCancelLogin = spotifyAccountViewModel::cancelLogin,
            onShowSpotifyPlaylistsChange = session.onShowSpotifyPlaylistsChange,
            onConnectSpotify = {
                showSpotifyOptionsDialog = false
                showSpotifyLogin = true
            },
            onSpotifyLogout = {
                spotifyAccountViewModel.logout()
                showSpotifyOptionsDialog = false
            },
            onDismissSpotifyOptions = { showSpotifyOptionsDialog = false },
            onDismissLoginChoice = { showLoginChoiceDialog = false },
            onBrowserLogin = {
                showLoginChoiceDialog = false
                navigateToLogin(navController, buildLoginRoute(BROWSER_LOGIN_URL))
            },
            onAdvancedLogin = {
                showLoginChoiceDialog = false
                showTokenEditor = true
            },
            // Opens the system account chooser; the dark dialog is reopened if the user cancels.
            onPickNativeAccount = { launchNativeAccountPicker() },
            tokenEditorActions =
                TokenEditorDialogActions(
                    onInnerTubeCookieChange = session.onInnerTubeCookieChange,
                    onPoTokenChange = session.onLegacyPoTokenChange,
                    onVisitorDataChange = session.onVisitorDataChange,
                    onDataSyncIdChange = session.onDataSyncIdChange,
                    onAccountNameChange = session.onAccountNameChange,
                    onAccountEmailChange = session.onAccountEmailChange,
                    onAccountChannelHandleChange = session.onAccountChannelHandleChange,
                    onDismiss = { showTokenEditor = false },
                ),
            onDismissUnsavedAccount = { showUnsavedAccountDialog = false },
            onCancelUnsavedAccount = { showUnsavedAccountDialog = false },
            onNoThanksUnsavedAccount = {
                showUnsavedAccountDialog = false
                navigateToLogin(navController, buildLoginRoute())
            },
            onSaveYesUnsavedAccount = {
                showUnsavedAccountDialog = false
                onSaveCurrentAccount()
                navigateToLogin(navController, buildLoginRoute())
            },
        )

    return AccountModalsWiring(
        showAccountMenu = showAccountMenu,
        openAccountMenu = { showAccountMenu = true },
        dismissAccountMenu = { showAccountMenu = false },
        showToken = showToken,
        tokenActionTitle = tokenActionTitle,
        tokenPreview = tokenPreview,
        revealToken = { showToken = true },
        hideToken = { showToken = false },
        openTokenEditor = { showTokenEditor = true },
        openSpotifyLogin = { showSpotifyLogin = true },
        openSpotifyOptions = { showSpotifyOptionsDialog = true },
        openLoginChoice = { showLoginChoiceDialog = true },
        openUnsavedAccountDialog = { showUnsavedAccountDialog = true },
        dialogsState = dialogsState,
        dialogsActions = dialogsActions,
    )
}

private fun navigateToLogin(navController: NavController, route: String) {
    if (navController.currentDestination?.route?.startsWith(LOGIN_ROUTE) == true) return
    navController.navigate(route) { launchSingleTop = true }
}
