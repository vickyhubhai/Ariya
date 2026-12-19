package moe.rukamori.archivetune.playback.resolvers

import moe.rukamori.archivetune.innertube.PlaybackAuthState
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking

internal fun PlaybackAuthState.resolveExtractorPoToken(): String? =
    resolveExtractorGvsToken()
        ?: poTokenPlayer.normalizeExtractorRequestValue()

internal fun PlaybackAuthState.resolveExtractorGvsToken(): String? =
    resolveGvsPoToken().normalizeExtractorRequestValue()
        ?: poTokenGvs.normalizeExtractorRequestValue()
        ?: poToken.normalizeExtractorRequestValue()

internal fun PlaybackAuthState.resolveExtractorCookies(): String? = cookie.normalizeExtractorRequestValue()

internal fun String?.normalizeExtractorRequestValue(): String? {
    val trimmed = this?.trim()
    return trimmed?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
}

internal fun String.toYouTubeWatchUrl(): String = "https://music.youtube.com/watch?v=$this"

internal fun Throwable.isNetworkConnectionFailure(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is ConnectException || current is UnknownHostException) return true
        current = current.cause
    }
    return false
}

internal fun Throwable.isRequestTimeout(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is SocketTimeoutException) return true
        if (current.message?.contains("Request timeout has expired", ignoreCase = true) == true) return true
        current = current.cause
    }
    return false
}

/**
 * True when [failure] is the player tearing the load down rather than a real stream
 * problem. Media3 stops an in-flight load by interrupting the loading thread
 * (`Loader.cancelLoading`/`Loader.release`), and a `runBlocking` resolve step on that
 * thread then reports it as a kotlinx `JobCancellationException` wrapping an
 * [InterruptedException]. A timeout is deliberately not a cancellation: it must keep
 * travelling as an error so the existing timeout mapping still applies.
 */
internal fun Throwable.isLoaderCancellation(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is InterruptedException) return true
        if (current is CancellationException && current.isJobCancellation()) return true
        current = current.cause
    }
    return false
}

private fun CancellationException.isJobCancellation(): Boolean =
    this !is TimeoutCancellationException &&
        (javaClass.simpleName == "JobCancellationException" || cause is InterruptedException)

/**
 * Restates a loader cancellation the way Media3 expects it. `Loader` only routes
 * `IOException` into its cancel/error handling; any other throwable is wrapped in
 * `UnexpectedLoaderException`, which `DefaultLoadErrorHandlingPolicy` treats as
 * non-retriable and the player surfaces as `ERROR_CODE_SOURCE_ERROR`. Media3's own
 * sources throw `InterruptedIOException` for exactly this case (see
 * `DefaultExtractorInput.readFromUpstream` and `CacheWriter.throwIfCanceled`).
 */
internal fun Throwable.asLoaderCancellation(): InterruptedIOException {
    Thread.interrupted()
    val interrupt =
        generateSequence(this) { it.cause }
            .firstOrNull { it is InterruptedException }
            ?: InterruptedException(message)
    return InterruptedIOException("Playback load cancelled").apply { initCause(interrupt) }
}

/**
 * [runBlocking] for resolve steps that run on a Media3 loading thread, so that a
 * cancellation of the load leaves the thread as an [InterruptedIOException] instead of
 * a source error.
 */
internal fun <T> loaderBlocking(
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend CoroutineScope.() -> T,
): T =
    try {
        runBlocking(context, block)
    } catch (failure: Throwable) {
        if (failure.isLoaderCancellation()) throw failure.asLoaderCancellation() else throw failure
    }

