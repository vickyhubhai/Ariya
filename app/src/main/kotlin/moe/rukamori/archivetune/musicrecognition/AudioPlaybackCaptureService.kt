/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.musicrecognition

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ariya.music.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Foreground service of type `mediaProjection` required by Android 10+ before obtaining a
 * [android.media.projection.MediaProjection] for internal playback audio capture.
 */
class AudioPlaybackCaptureService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        _isForegroundReady.value = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        _isForegroundReady.value = false
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.music_recognition),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ariya_logo_monochrome)
            .setContentTitle(getString(R.string.music_recognition))
            .setContentText(getString(R.string.music_recognition_capture_notification))
            .setSilent(true)
            .setOngoing(true)
            .build()

    companion object {
        private const val CHANNEL_ID = "ariya_audio_capture"
        private const val NOTIFICATION_ID = 0x415243
        private val _isForegroundReady = MutableStateFlow(false)
        val isForegroundReady: StateFlow<Boolean> = _isForegroundReady.asStateFlow()

        fun stop(context: Context) {
            _isForegroundReady.value = false
            runCatching {
                context.stopService(Intent(context, AudioPlaybackCaptureService::class.java))
            }
        }
    }
}
