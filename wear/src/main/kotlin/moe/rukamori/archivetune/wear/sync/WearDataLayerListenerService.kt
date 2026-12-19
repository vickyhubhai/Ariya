package moe.rukamori.archivetune.wear.sync

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.wear.client.WearClient
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt
import android.content.Context
import android.content.Intent as AndroidIntent
import androidx.localbroadcastmanager.content.LocalBroadcastManager

class WearDataLayerListenerService : Service(),
    CapabilityClient.OnCapabilityChangedListener,
    DataClient.OnDataChangedListener,
    MessageClient.OnMessageReceivedListener {

    private val tag = "WearDataLayerService"
    private lateinit var dataClient: DataClient
    private lateinit var messageClient: MessageClient
    private lateinit var capabilityClient: CapabilityClient
    private lateinit var localBroadcastManager: LocalBroadcastManager
    private lateinit var scope: CoroutineScope
    private var connectedNodeId: String? = null
    private val json = Json { ignoreUnknownKeys = true }

    override fun onCreate() {
        super.onCreate()
        localBroadcastManager = LocalBroadcastManager.getInstance(this)
        dataClient = Wearable.getDataClient(this)
        messageClient = Wearable.getMessageClient(this)
        capabilityClient = Wearable.getCapabilityClient(this)
        scope = CoroutineScope(Dispatchers.Main.immediate + Job())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        dataClient.addListener(this)
        messageClient.addListener(this)
        capabilityClient.addListener(this, "ariya_wear_now_playing")
        capabilityClient.getCapability("ariya_wear_now_playing", CapabilityClient.FILTER_REACHABLE)
            .addOnSuccessListener { info ->
                connectedNodeId = info.nodes.firstOrNull()?.id
                Log.d(tag, "Connected node: $connectedNodeId")
            }
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onDestroy() {
        dataClient.removeListener(this)
        messageClient.removeListener(this)
        capabilityClient.removeListener(this)
        scope.job.cancel()
        super.onDestroy()
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_DELETED) continue
            val dataItem = event.dataItem
            if (dataItem.uri.path == "/playback") {
                val dataMap = DataMapItem(dataItem).dataMap
                val jsonStr = dataMap.getString("playback_json") ?: continue
                try {
                    val state = json.decodeFromString<WearPlaybackState>(jsonStr)
                    WearPrefs.get(this@WearDataLayerListenerService).savePlaybackState(state)
                    broadcastPlaybackState(state)
                } catch (e: Exception) {
                    Log.e(tag, "Failed to parse playback state", e)
                }
            }
        }
        dataEvents.release()
    }

    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        connectedNodeId = capabilityInfo.nodes.firstOrNull()?.id
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path != "/control") return
        val jsonStr = String(messageEvent.data, charset("UTF-8"))
        try {
            val command = json.decodeFromString<WearCommand>(jsonStr)
            broadcastCommand(command)
        } catch (e: Exception) {
            Log.e(tag, "Failed to parse command", e)
        }
    }

    private fun broadcastPlaybackState(state: WearPlaybackState) {
        val intent = AndroidIntent("moe.rukamori.archivetune.wear.PLAYBACK_STATE")
        intent.putExtra("playback_json", json.encodeToString(state))
        localBroadcastManager.sendBroadcast(intent)
    }

    private fun broadcastCommand(command: WearCommand) {
        val intent = AndroidIntent("moe.rukamori.archivetune.wear.CONTROL_COMMAND")
        intent.putExtra("action", command.action)
        localBroadcastManager.sendBroadcast(intent)
    }

    fun sendControlCommand(action: WearControlAction) {
        scope.launch {
            val nodeId = connectedNodeId ?: return@launch
            val cmd = WearCommand(action.name)
            val payload = json.encodeToString(cmd).toByteArray()
            try {
                Tasks.await(messageClient.sendMessage(nodeId, "/control", payload))
            } catch (e: Exception) {
                Log.e(tag, "Failed to send command", e)
            }
        }
    }
}
