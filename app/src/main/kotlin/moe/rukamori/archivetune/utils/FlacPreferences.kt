/*
 * Ariya (2026) | by Vicky
 * YumaPlayer (2026) | Modified work by MuwMix
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.utils

import android.content.Context
import androidx.compose.runtime.Composable
import moe.rukamori.archivetune.constants.EnableLosslessKey
import moe.rukamori.archivetune.constants.EnableMonochromeKey
import moe.rukamori.archivetune.constants.EnableQobuzKey
import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.constants.PlaybackSourceKey
import moe.rukamori.archivetune.constants.QobuzAppIdKey
import moe.rukamori.archivetune.constants.QobuzAppSecretKey
import moe.rukamori.archivetune.constants.QobuzConnectedEmailKey
import moe.rukamori.archivetune.constants.QobuzUserAuthTokenKey
import moe.rukamori.archivetune.extensions.toEnum

@Composable
fun rememberCanDownloadFlac(): Boolean {
    val (enableLossless) = rememberPreference(EnableLosslessKey, false)
    val (playbackSource) = rememberEnumPreference(PlaybackSourceKey, PlaybackSource.YT_MUSIC)
    val (enableMonochrome) = rememberPreference(EnableMonochromeKey, true)
    val (enableQobuz) = rememberPreference(EnableQobuzKey, true)
    val (qobuzAppId) = rememberPreference(QobuzAppIdKey, "")
    val (qobuzAppSecret) = rememberPreference(QobuzAppSecretKey, "")
    val (qobuzUserAuthToken) = rememberPreference(QobuzUserAuthTokenKey, "")
    val (qobuzConnectedEmail) = rememberPreference(QobuzConnectedEmailKey, "")

    return isLosslessEnabled(enableLossless, playbackSource) &&
        hasConfiguredLosslessBackend(
            enableMonochrome = enableMonochrome,
            enableQobuz = enableQobuz,
            qobuzAppId = qobuzAppId,
            qobuzAppSecret = qobuzAppSecret,
            qobuzUserAuthToken = qobuzUserAuthToken,
            qobuzConnectedEmail = qobuzConnectedEmail,
        )
}

fun hasConfiguredLosslessBackend(
    enableMonochrome: Boolean,
    enableQobuz: Boolean,
    qobuzAppId: String,
    qobuzAppSecret: String,
    qobuzUserAuthToken: String,
    qobuzConnectedEmail: String,
): Boolean {
    val hasManualTriple =
        qobuzAppId.isNotBlank() &&
            qobuzAppSecret.isNotBlank() &&
            qobuzUserAuthToken.isNotBlank()
    val hasQobuz = enableQobuz && (hasManualTriple || qobuzConnectedEmail.isNotBlank())
    return enableMonochrome || hasQobuz
}

fun isLosslessEnabled(
    enableLossless: Boolean,
    playbackSource: PlaybackSource,
): Boolean = enableLossless || playbackSource == PlaybackSource.FLAC

suspend fun Context.isLosslessEnabled(): Boolean {
    val enableLossless = dataStore.getAsync(EnableLosslessKey, false)
    val playbackSource =
        dataStore
            .getAsync(PlaybackSourceKey, PlaybackSource.YT_MUSIC.name)
            .toEnum(PlaybackSource.YT_MUSIC)
    if (!isLosslessEnabled(enableLossless, playbackSource)) return false

    val enableMonochrome = dataStore.getAsync(EnableMonochromeKey, true)
    val enableQobuz = dataStore.getAsync(EnableQobuzKey, true)
    val qobuzAppId = dataStore.getAsync(QobuzAppIdKey, "")
    val qobuzAppSecret = dataStore.getAsync(QobuzAppSecretKey, "")
    val qobuzUserAuthToken = dataStore.getAsync(QobuzUserAuthTokenKey, "")
    val qobuzConnectedEmail = dataStore.getAsync(QobuzConnectedEmailKey, "")
    return hasConfiguredLosslessBackend(
        enableMonochrome = enableMonochrome,
        enableQobuz = enableQobuz,
        qobuzAppId = qobuzAppId,
        qobuzAppSecret = qobuzAppSecret,
        qobuzUserAuthToken = qobuzUserAuthToken,
        qobuzConnectedEmail = qobuzConnectedEmail,
    )
}
