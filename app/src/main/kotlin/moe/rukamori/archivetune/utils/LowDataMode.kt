/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import moe.rukamori.archivetune.constants.DataSaver
import moe.rukamori.archivetune.constants.DataSaverKey
import moe.rukamori.archivetune.constants.LowDataModeKey
import moe.rukamori.archivetune.playback.audio.DataPolicy

fun Context.isMeteredNetworkNow(): Boolean {
    val connectivityManager = applicationContext.getSystemService<ConnectivityManager>() ?: return false
    val activeNetwork = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
    return connectivityManager.isActiveNetworkMetered ||
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
}

fun Context.isSystemDataSaverOn(): Boolean {
    val connectivityManager = applicationContext.getSystemService<ConnectivityManager>() ?: return false
    return runCatching {
        connectivityManager.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }.getOrDefault(false)
}

fun Context.currentDataSaver(): DataSaver {
    val raw = dataStore[DataSaverKey]
    return raw?.let { DataSaver.entries.firstOrNull { candidate -> candidate.name == raw } }
        ?: DataPolicy.fromLegacyLowData(dataStore.get(LowDataModeKey, true))
}

fun Context.isLowDataModeActive(): Boolean =
    DataPolicy.decide(currentDataSaver(), isMeteredNetworkNow(), isSystemDataSaverOn())

fun Context.isLowDataModeActive(enabled: Boolean): Boolean =
    DataPolicy.decide(DataPolicy.fromLegacyLowData(enabled), isMeteredNetworkNow(), isSystemDataSaverOn())

fun Context.isLowDataModeActive(saver: DataSaver): Boolean =
    DataPolicy.decide(saver, isMeteredNetworkNow(), isSystemDataSaverOn())

@Composable
fun rememberLowDataModeActive(): Boolean {
    val legacyEnabled by rememberPreference(LowDataModeKey, true)
    val saverRaw by rememberPreference(DataSaverKey, "")
    val saver = remember(saverRaw, legacyEnabled) {
        DataSaver.entries.firstOrNull { it.name == saverRaw }
            ?: DataPolicy.fromLegacyLowData(legacyEnabled)
    }
    return rememberLowDataModeActive(saver)
}

@Composable
fun rememberLowDataModeActive(enabled: Boolean): Boolean =
    rememberLowDataModeActive(DataPolicy.fromLegacyLowData(enabled))

@Composable
fun rememberLowDataModeActive(saver: DataSaver): Boolean {
    val appContext = LocalContext.current.applicationContext
    var active by remember(appContext, saver) {
        mutableStateOf(appContext.isLowDataModeActive(saver))
    }

    DisposableEffect(appContext, saver) {
        val connectivityManager = appContext.getSystemService<ConnectivityManager>()
        if (connectivityManager == null || saver == DataSaver.OFF) {
            active = false
            return@DisposableEffect onDispose {}
        }

        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    active = appContext.isLowDataModeActive(saver)
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    active = appContext.isLowDataModeActive(saver)
                }

                override fun onLost(network: Network) {
                    active = appContext.isLowDataModeActive(saver)
                }
            }

        active = appContext.isLowDataModeActive(saver)
        val request =
            NetworkRequest
                .Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

        runCatching {
            connectivityManager.registerNetworkCallback(request, callback)
        }.onFailure {
            active = appContext.isLowDataModeActive(saver)
        }

        onDispose {
            runCatching {
                connectivityManager.unregisterNetworkCallback(callback)
            }
        }
    }

    return active
}




