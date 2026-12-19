package moe.rukamori.archivetune.wear

import android.app.Application
import android.content.Context
import moe.rukamori.archivetune.wear.sync.WearSyncManager

class WearApp : Application() {

    override fun onCreate() {
        super.onCreate()
        WearSyncManager.get(this).start()
    }
}
