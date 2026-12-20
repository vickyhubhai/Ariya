package moe.rukamori.archivetune.wear.complication

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import kotlinx.serialization.json.Json
import moe.rukamori.archivetune.wear.sync.WearPlaybackState
import moe.rukamori.archivetune.wear.sync.WearPrefs

class NowPlayingComplicationService : Service() {
    private val tag = "NowPlayingComplicationService"
    private val json = Json { ignoreUnknownKeys = true }

    override fun onCreate() {
        super.onCreate()
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(tag, "Complication service started")
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}
