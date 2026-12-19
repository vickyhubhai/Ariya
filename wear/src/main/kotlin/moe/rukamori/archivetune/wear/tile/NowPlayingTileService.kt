package moe.rukamori.archivetune.wear.tile

import android.app.Service
import android.content.Intent
import android.os.IBinder

class NowPlayingTileService : Service() {

    override fun onBind(intent: Intent): IBinder? = null
}
