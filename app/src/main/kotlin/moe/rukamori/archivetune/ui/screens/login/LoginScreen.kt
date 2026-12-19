/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.login

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.ariya.music.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.auth.LoginEvent
import moe.rukamori.archivetune.auth.LoginScreenState
import moe.rukamori.archivetune.auth.LoginViewModel
import moe.rukamori.archivetune.innertube.utils.hasYouTubeLoginCookie
import moe.rukamori.archivetune.ui.component.IconButton
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.getCleanChromeUserAgent
import moe.rukamori.archivetune.utils.keepScrollGestures

const val LOGIN_ROUTE = "login"
const val LOGIN_URL_ARGUMENT = "url"

fun buildLoginRoute(startUrl: String? = null): String {
    val resolvedUrl = startUrl?.trim().takeUnless { it.isNullOrBlank() } ?: return LOGIN_ROUTE
    return "$LOGIN_ROUTE?$LOGIN_URL_ARGUMENT=${Uri.encode(resolvedUrl)}"
}

const val BROWSER_LOGIN_URL = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"

/**
 * Builds a Google sign-in URL with an email hint so the user's chosen account
 * is pre-selected in the sign-in form, eliminating the need to type an email.
 */
fun buildEmailHintLoginUrl(email: String): String {
    val encodedEmail = Uri.encode(email)
    return "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com&Email=$encodedEmail"
}

private val YOUTUBE_COOKIE_URLS =
    listOf(
        "https://music.youtube.com",
        "https://www.youtube.com",
        "https://youtube.com",
    )

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    navController: NavController,
    startUrl: String? = null,
    viewModel: LoginViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val screenState by viewModel.screenState.collectAsStateWithLifecycle()
    val backgroundColor = MaterialTheme.colorScheme.background

    val loginSuccessMessage = stringResource(R.string.login_success)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var pagePainted by remember { mutableStateOf(false) }
    var webError by remember { mutableStateOf<String?>(null) }
    // A route without an explicit account starts on the system account chooser, so the user
    // never has to type an email into Google's web form. The WebView stays dark until then.
    var webViewUrl by rememberSaveable {
        mutableStateOf(startUrl?.trim()?.takeIf { it.isNotBlank() })
    }
    var accountPickerRequested by rememberSaveable { mutableStateOf(false) }

    val accountPickerLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (result.resultCode == Activity.RESULT_OK && !email.isNullOrBlank()) {
                webViewUrl = buildEmailHintLoginUrl(email)
            } else {
                // Cancel means "not now": leave instead of falling back to Google's
                // typed-email form, which the user explicitly did not ask for.
                navController.navigateUp()
            }
        }

    LaunchedEffect(startUrl) {
        if (webViewUrl != null) return@LaunchedEffect
        // Process death can restore the "picker requested" flag without its result; keep the
        // screen usable instead of leaving a permanently blank WebView.
        if (accountPickerRequested) {
            webViewUrl = BROWSER_LOGIN_URL
            return@LaunchedEffect
        }
        accountPickerRequested = true
        val launched =
            runCatching {
                accountPickerLauncher.launch(
                    // Framework account chooser; no GET_ACCOUNTS permission is required.
                    AccountManager.newChooseAccountIntent(
                        null,
                        null,
                        arrayOf("com.google"),
                        null,
                        null,
                        null,
                        null,
                    ),
                )
            }.isSuccess
        if (!launched) webViewUrl = BROWSER_LOGIN_URL
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                destroy()
            }
            webView = null
        }
    }

    LaunchedEffect(viewModel, loginSuccessMessage) {
        viewModel.events.collect { event ->
            when (event) {
                LoginEvent.Completed -> {
                    Toast.makeText(context, loginSuccessMessage, Toast.LENGTH_SHORT).show()
                    // Keep the dark success overlay visible while the page behind settles, so the
                    // hand-off to the previous screen does not expose a half-rendered Google page.
                    delay(700L)
                    val route = navController.currentDestination?.route
                    if (route == null || route.startsWith(LOGIN_ROUTE)) {
                        navController.navigateUp()
                    }
                }
            }
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.login)) },
                navigationIcon = {
                    IconButton(
                        onClick = navController::navigateUp,
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(
                            painterResource(R.drawable.arrow_back),
                            contentDescription = null,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .background(backgroundColor),
        ) {
            AndroidView(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(backgroundColor),
                factory = { context ->
                    WebView(context).apply {
                        setBackgroundColor(backgroundColor.toArgb())
                        keepScrollGestures()
                        val cookieManager = CookieManager.getInstance()
                        // Google's sign-in flow crosses accounts.google.com → youtube.com.
                        // Without third-party cookies the redirect can loop, which looks like a
                        // refresh flicker and can leave the login half-finished.
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)
                        var extractionJob: Job? = null
                        var lastSubmittedCookie: String? = null

                        fun submitLoginCookie(cookie: String?) {
                            if (cookie.isNullOrBlank() || cookie == lastSubmittedCookie) return
                            if (!hasYouTubeLoginCookie(cookie)) return
                            lastSubmittedCookie = cookie
                            viewModel.onCookiesCaptured(cookie)
                        }

                        fun startSessionExtraction(view: WebView, currentUrl: String?, restart: Boolean = false) {
                            val isYouTubePage = currentUrl?.contains("youtube.com", ignoreCase = true) == true
                            if (!isYouTubePage) return
                            if (viewModel.screenState.value is LoginScreenState.Success) return
                            if (!restart && extractionJob?.isActive == true) return

                            extractionJob?.cancel()
                            extractionJob = coroutineScope.launch {
                                repeat(20) {
                                    if (viewModel.screenState.value is LoginScreenState.Success) return@launch
                                    val pageUrl = view.url ?: currentUrl
                                    submitLoginCookie(mergeYouTubeCookies(cookieManager, pageUrl))
                                    view.loadUrl(
                                        "javascript:void((function(){try{var c=window.ytcfg;if(c&&c.get){var v=c.get('VISITOR_DATA');if(v){Android.onRetrieveVisitorData(v);return}}var y=window.yt&&window.yt.config_;if(y&&y.VISITOR_DATA){Android.onRetrieveVisitorData(y.VISITOR_DATA);return}var s=document.querySelectorAll('script');for(var i=0;i<s.length;i++){var m=s[i].textContent.match(/\"VISITOR_DATA\":\"([^\"]+)\"/);if(m){Android.onRetrieveVisitorData(m[1]);return}}}catch(e){}})())",
                                    )
                                    view.loadUrl(
                                        "javascript:void((function(){try{var c=window.ytcfg;if(c&&c.get){var d=c.get('DATASYNC_ID');if(d){Android.onRetrieveDataSyncId(d);return}}var y=window.yt&&window.yt.config_;if(y&&y.DATASYNC_ID){Android.onRetrieveDataSyncId(y.DATASYNC_ID);return}var s=document.querySelectorAll('script');for(var i=0;i<s.length;i++){var m=s[i].textContent.match(/[\\\"'](?:DATASYNC_ID|dataSyncId)[\\\"']\\s*:\\s*[\\\"']([^\\\"']+)[\\\"']/);if(m){Android.onRetrieveDataSyncId(m[1]);return}}}catch(e){}})())",
                                    )
                                    view.loadUrl(
                                        "javascript:void((function(){try{var c=window.ytcfg;if(c&&c.get){var t=c.get('PO_TOKEN');if(t){Android.onRetrievePoToken(t);return}}var s=document.querySelectorAll('script');for(var i=0;i<s.length;i++){var m=s[i].textContent.match(/\"PO_TOKEN\":\"([^\"]+)\"/);if(m){Android.onRetrievePoToken(m[1]);return}}}catch(e){}})())",
                                    )
                                    delay(500L)
                                }
                            }
                        }

                        webViewClient =
                            object : WebViewClient() {
                                override fun onPageStarted(
                                    view: WebView,
                                    url: String?,
                                    favicon: android.graphics.Bitmap?,
                                ) {
                                    webError = null
                                }

                                override fun onPageCommitVisible(
                                    view: WebView,
                                    url: String?,
                                ) {
                                    pagePainted = true
                                }

                                override fun onPageFinished(
                                    view: WebView,
                                    url: String?,
                                ) {
                                    pagePainted = true
                                    // Re-run extraction on every YouTube page instead of only the
                                    // first one: a consent/redirect page would otherwise mark the
                                    // session as "already extracted" and the login would hang.
                                    startSessionExtraction(view, url, restart = true)
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        webError = error?.description?.toString()
                                    }
                                }
                            }
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            userAgentString = getCleanChromeUserAgent(context)
                        }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onRetrieveVisitorData(visitorData: String) {
                                    viewModel.onVisitorDataExtracted(visitorData)
                                }

                                @JavascriptInterface
                                fun onRetrieveDataSyncId(dataSyncId: String) {
                                    viewModel.onDataSyncIdExtracted(dataSyncId)
                                }

                                @JavascriptInterface
                                fun onRetrievePoToken(poToken: String) {
                                    viewModel.onPoTokenExtracted(poToken)
                                }
                            },
                            "Android",
                        )
                        webView = this
                    }
                },
                update = { view ->
                    val target = webViewUrl
                    if (target != null && view.tag != target) {
                        view.tag = target
                        view.loadUrl(target)
                    }
                },
            )

            // An auth Error stays behind the live page on purpose: the page keeps running and
            // can recover on the next cookie/dataSyncId extraction. Only a failed page load or
            // an in-flight/successful login covers the WebView.
            val showStatusOverlay =
                !pagePainted ||
                    screenState is LoginScreenState.Loading ||
                    screenState is LoginScreenState.Success ||
                    webError != null
            AnimatedVisibility(
                visible = showStatusOverlay,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                LoginStatusOverlay(
                    state = screenState,
                    pageError = webError,
                    onRetry = {
                        webError = null
                        pagePainted = false
                        webView?.reload()
                    },
                )
            }
        }

    }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }
}

@Composable
private fun LoginStatusOverlay(
    state: LoginScreenState,
    pageError: String?,
    onRetry: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                state is LoginScreenState.Success -> {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(56.dp),
                    )
                    Text(
                        text = stringResource(R.string.login_status_signed_in),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = state.account.email.ifBlank { state.account.name },
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                pageError != null -> {
                    Icon(
                        Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = scheme.error,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = stringResource(R.string.login_status_failed),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.login_status_page_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.retry))
                    }
                }
                state is LoginScreenState.Loading -> {
                    CircularProgressIndicator()
                    Text(
                        text = stringResource(R.string.login_status_signing_in),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.login_status_signing_in_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    Text(
                        text = stringResource(R.string.login_status_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun mergeYouTubeCookies(
    cookieManager: CookieManager,
    currentUrl: String? = null,
): String? {
    val cookieParts = linkedMapOf<String, String>()
    val candidateUrls = linkedSetOf<String>()

    currentUrl.toYouTubeCookieOrigin()?.let(candidateUrls::add)
    candidateUrls.addAll(YOUTUBE_COOKIE_URLS)

    cookieManager.flush()

    candidateUrls.forEach { url ->
        cookieManager
            .getCookie(url)
            ?.split(";")
            ?.map(String::trim)
            ?.filter(String::isNotBlank)
            ?.forEach { part ->
                val separatorIndex = part.indexOf('=')
                if (separatorIndex <= 0) return@forEach

                val key = part.substring(0, separatorIndex).trim()
                val value = part.substring(separatorIndex + 1).trim()
                if (key.isNotEmpty()) {
                    cookieParts[key] = value
                }
            }
    }

    return cookieParts
        .takeIf { it.isNotEmpty() }
        ?.entries
        ?.joinToString(separator = "; ") { (key, value) -> "$key=$value" }
}

private fun String?.toYouTubeCookieOrigin(): String? {
    val parsed = this?.let(Uri::parse) ?: return null
    val host = parsed.host?.lowercase() ?: return null
    if (host != "youtube.com" && !host.endsWith(".youtube.com")) return null

    val scheme =
        parsed.scheme
            ?.takeIf { it.equals("https", ignoreCase = true) || it.equals("http", ignoreCase = true) }
            ?: "https"

    return "$scheme://$host"
}
