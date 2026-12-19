package moe.rukamori.archivetune.wear.complication

import android.app.Service
import android.content.Intent
import android.os.IBinder

class NowPlayingComplicationService : Service() {

    override fun onBind(intent: Intent): IBinder? = null
}
