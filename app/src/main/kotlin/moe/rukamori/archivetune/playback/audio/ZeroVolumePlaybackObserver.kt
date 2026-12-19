/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlin.math.ceil

/**
 * Watches system media stream volume via `VOLUME_CHANGED_ACTION` and `Settings.System` so
 * zero-volume auto-pause and non-zero auto-resume respond immediately across all OEMs, enforcing
 * a 10% floor when auto-resuming so playback is never inaudible.
 */
class ZeroVolumePlaybackObserver(
    private val context: Context? = null,
    private val audioManager: AudioManager? = null,
    private val isPauseOnZeroVolumeEnabled: () -> Boolean,
    private val isPlaying: () -> Boolean,
    private val onPausePlayback: () -> Unit,
    private val onResumePlayback: () -> Unit,
    initialVolume: Int? = null,
) {
    private val hasExplicitInitialVolume = initialVolume != null

    @Volatile
    var lastKnownVolume: Int = initialVolume ?: if (isPauseOnZeroVolumeEnabled()) {
        readEffectiveStreamVolume()
    } else {
        0
    }
        internal set

    @Volatile
    var pausedByZeroVolume: Boolean = false
        internal set

    private val blockedPlay = Channel<Unit>(Channel.CONFLATED)
    val snackbarEvent = blockedPlay.receiveAsFlow()

    internal fun getCurrentStreamVolume(): Int =
        audioManager?.let {
            runCatching { it.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
        } ?: lastKnownVolume

    internal fun isStreamMuted(): Boolean =
        audioManager?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { it.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrDefault(false)
            } else {
                false
            }
        } ?: false

    private fun readEffectiveStreamVolume(): Int {
        if (audioManager == null) return 0
        return if (isStreamMuted()) 0 else getCurrentStreamVolume()
    }

    fun onVolumeChanged(
        currentVolume: Int = getCurrentStreamVolume(),
        isMuted: Boolean = isStreamMuted(),
    ) {
        val isZero = currentVolume <= 0 || isMuted
        val wasPositive = lastKnownVolume > 0
        var effectiveVolume = if (isZero) 0 else currentVolume

        if (isPauseOnZeroVolumeEnabled()) {
            if (wasPositive && isZero) {
                if (isPlaying()) {
                    pausedByZeroVolume = true
                    onPausePlayback()
                }
            } else if (lastKnownVolume <= 0 && !isZero) {
                if (pausedByZeroVolume) {
                    audioManager?.let { am ->
                        val maxVolume = runCatching { am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(0)
                        if (maxVolume > 0) {
                            val tenPercentVolume = ceil(maxVolume * 0.10).toInt().coerceIn(1, maxVolume)
                            if (currentVolume < tenPercentVolume) {
                                runCatching {
                                    am.setStreamVolume(AudioManager.STREAM_MUSIC, tenPercentVolume, 0)
                                }
                                effectiveVolume = tenPercentVolume
                            }
                        }
                    }
                    pausedByZeroVolume = false
                    onResumePlayback()
                }
            }
        } else {
            pausedByZeroVolume = false
        }

        lastKnownVolume = effectiveVolume
    }

    fun shouldBlockPlayAction(): Boolean {
        if (!isPauseOnZeroVolumeEnabled()) return false
        val currentVolume = getCurrentStreamVolume()
        val isMuted = isStreamMuted()
        if (currentVolume <= 0 || isMuted) {
            blockedPlay.trySend(Unit)
            return true
        }
        return false
    }

    fun onManualAction() {
        pausedByZeroVolume = false
    }

    private var isRegistered = false
    private var volumeReceiver: BroadcastReceiver? = null
    private var contentObserver: ContentObserver? = null

    @Synchronized
    fun register() {
        if (isRegistered) return
        if (!hasExplicitInitialVolume && audioManager != null) {
            lastKnownVolume = readEffectiveStreamVolume()
        }
        val ctx = context ?: return
        isRegistered = true

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                    onVolumeChanged()
                }
            }
        }
        volumeReceiver = receiver
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            } else {
                ctx.registerReceiver(receiver, filter)
            }
        } catch (_: Exception) {
            runCatching { ctx.registerReceiver(receiver, filter) }
        }

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                onVolumeChanged()
            }
        }
        contentObserver = observer
        runCatching {
            ctx.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                observer,
            )
        }
    }

    @Synchronized
    fun unregister() {
        onManualAction()
        if (!isRegistered) return
        isRegistered = false
        volumeReceiver?.let {
            runCatching { context?.unregisterReceiver(it) }
            volumeReceiver = null
        }
        contentObserver?.let {
            runCatching { context?.contentResolver?.unregisterContentObserver(it) }
            contentObserver = null
        }
    }
}
