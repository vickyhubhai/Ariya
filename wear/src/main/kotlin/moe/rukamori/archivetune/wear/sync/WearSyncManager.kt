package moe.rukamori.archivetune.wear.sync

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.google.android.gms.wearable.PutDataRequest

const val WEAR_CAPABILITY = "ariya_wear_now_playing"
const val DATA_PATH_PLAYBACK = "/playback"
const val MESSAGE_PATH_CONTROL = "/control"

enum class WearControlAction {
    PLAY_PAUSE, NEXT, PREVIOUS
}

@Serializable
data class WearCommand(
    val action: String,
    val timestampMs: Long = System.currentTimeMillis()
)

class WearSyncManager private constructor(context: Context) {
    private val context = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    private val _playbackState = MutableStateFlow(WearPlaybackState())
    val playbackState: StateFlow<WearPlaybackState> = _playbackState.asStateFlow()

    private var scope: CoroutineScope? = null
    private var dataClient: DataClient? = null
    private var messageClient: MessageClient? = null
    private var capabilityClient: CapabilityClient? = null
    private var connectedNodeId: String? = null
    private var syncJob: Job? = null
    private lateinit var dataListener: DataClient.OnDataChangedListener
    private lateinit var capabilityListener: CapabilityClient.OnCapabilityChangedListener

    fun start() {
        if (scope != null) return
        val job = Job()
        scope = CoroutineScope(Dispatchers.Main.immediate + job)
        syncJob = job
        dataClient = Wearable.getDataClient(context)
        messageClient = Wearable.getMessageClient(context)
        capabilityClient = Wearable.getCapabilityClient(context)

        dataListener = object : DataClient.OnDataChangedListener {
            override fun onDataChanged(dataEvents: DataEventBuffer) {
                for (event in dataEvents) {
                    if (event.type == DataEvent.TYPE_DELETED) continue
                    val dataItem = event.dataItem
                    if (dataItem.uri.path == DATA_PATH_PLAYBACK) {
                        val dataMap = DataMapItem.fromDataItem(dataItem).dataMap
                        val jsonStr = dataMap.getString("playback_json") ?: continue
                        try {
                            val state = json.decodeFromString<WearPlaybackState>(jsonStr)
                            _playbackState.value = state.copy(connectionStatus = "connected")
                        } catch (e: Exception) {
                            // ignore malformed data
                        }
                    }
                }
                dataEvents.release()
            }
        }

        capabilityListener = object : CapabilityClient.OnCapabilityChangedListener {
            override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
                updateConnectedNodes(capabilityInfo.nodes)
            }
        }

        dataClient?.addListener(dataListener)
        capabilityClient?.addListener(capabilityListener, WEAR_CAPABILITY)

        capabilityClient?.getCapability(WEAR_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
            ?.addOnSuccessListener { info -> updateConnectedNodes(info.nodes) }
    }

    fun stop() {
        dataClient?.removeListener(dataListener)
        capabilityClient?.removeListener(capabilityListener)
        syncJob?.cancel()
        scope = null
        syncJob = null
    }

    private fun updateConnectedNodes(nodes: Set<Node>) {
        connectedNodeId = nodes.firstOrNull()?.id
    }

    fun sendPlaybackState(state: WearPlaybackState) {
        scope?.launch {
            val nodes = connectedNodeId?.let { setOf(it) } ?: emptySet()
            if (nodes.isEmpty()) return@launch
            val putDataRequest = PutDataMapRequest.create(DATA_PATH_PLAYBACK)
            val dataMap = putDataRequest.dataMap
            dataMap.putString("playback_json", json.encodeToString(state))
            dataMap.putLong("timestamp", System.currentTimeMillis())
            try {
                Tasks.await(dataClient!!.putDataItem(putDataRequest.asPutDataRequest()))
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    fun sendControlCommand(action: WearControlAction) {
        scope?.launch {
            val nodeId = connectedNodeId ?: return@launch
            val cmd = WearCommand(action.name)
            val payload = json.encodeToString(cmd).toByteArray()
            try {
                Tasks.await(messageClient!!.sendMessage(nodeId, MESSAGE_PATH_CONTROL, payload))
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    companion object {
        @Volatile private var instance: WearSyncManager? = null

        fun get(context: Context): WearSyncManager {
            return instance ?: synchronized(this) {
                instance ?: WearSyncManager(context).also { instance = it }
            }
        }
    }
}
