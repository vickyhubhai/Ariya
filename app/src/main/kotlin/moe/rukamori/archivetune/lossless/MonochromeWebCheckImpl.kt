// YumaPlayer (2026) | Original work by MuwMix / GPL-3.0 License

package moe.rukamori.archivetune.lossless

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import moe.rukamori.archivetune.flaccore.monochrome.MonochromeWebCheck

class MonochromeWebCheckImpl(
    private val context: Context,
) : MonochromeWebCheck {

    override suspend fun run(url: String, tokenField: String): String? {
        if (!url.startsWith("https://")) return null
        val deferred = CompletableDeferred<String?>()
        MonochromeWebCheckActivity.begin(
            MonochromeWebCheckActivity.Request(url, tokenField, deferred),
        )
        try {
            context.startActivity(
                Intent(context, MonochromeWebCheckActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        } catch (e: Exception) {
            MonochromeWebCheckActivity.abandon(deferred)
            return null
        }
        val result = withTimeoutOrNull(TimeoutMs) { deferred.await() }
        if (result == null) MonochromeWebCheckActivity.finishActive()
        return result
    }

    private companion object {
        const val TimeoutMs = 90_000L
    }
}
