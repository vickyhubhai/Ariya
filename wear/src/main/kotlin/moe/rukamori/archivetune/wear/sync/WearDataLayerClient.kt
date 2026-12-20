package moe.rukamori.archivetune.wear.sync

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WearDataLayerClient(context: Context) {
    private val appContext = context.applicationContext
    private val nodeClient = Wearable.getNodeClient(appContext)
    private val capabilityClient = Wearable.getCapabilityClient(appContext)
    private val messageClient = Wearable.getMessageClient(appContext)

    suspend fun refreshConnection(): Boolean = withContext(Dispatchers.IO) {
        WearPlaybackRepository.updateConnection(WearConnectionState.CONNECTING)
        try {
            val capabilityInfo = Tasks.await(
                capabilityClient.getCapability(
                    WearProtocol.CAPABILITY_PHONE_PLAYER,
                    CapabilityClient.FILTER_REACHABLE,
                ),
            )
            val targetNode = capabilityInfo.nodes.firstOrNull { it.isNearby }
                ?: capabilityInfo.nodes.firstOrNull()
                ?: Tasks.await(nodeClient.connectedNodes).firstOrNull()

            if (targetNode != null) {
                WearPlaybackRepository.updateConnection(
                    WearConnectionState.CONNECTED,
                    targetNode.displayName,
                )
                true
            } else {
                WearPlaybackRepository.updateConnection(WearConnectionState.DISCONNECTED)
                WearPlaybackRepository.setError("Phone not connected")
                false
            }
        } catch (err: Exception) {
            WearPlaybackRepository.updateConnection(WearConnectionState.DISCONNECTED)
            WearPlaybackRepository.setError(err.message ?: "Unable to reach phone")
            false
        }
    }

    suspend fun sendCommand(command: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val capabilityInfo = Tasks.await(
                capabilityClient.getCapability(
                    WearProtocol.CAPABILITY_PHONE_PLAYER,
                    CapabilityClient.FILTER_REACHABLE,
                ),
            )
            val targetNode = capabilityInfo.nodes.firstOrNull { it.isNearby }
                ?: capabilityInfo.nodes.firstOrNull()
                ?: Tasks.await(nodeClient.connectedNodes).firstOrNull()

            if (targetNode == null) {
                WearPlaybackRepository.updateConnection(WearConnectionState.DISCONNECTED)
                WearPlaybackRepository.setError("No paired phone reachable")
                return@withContext false
            }

            Tasks.await(
                messageClient.sendMessage(
                    targetNode.id,
                    WearProtocol.PATH_PLAYBACK_COMMAND,
                    command.toByteArray(Charsets.UTF_8),
                ),
            )
            WearPlaybackRepository.updateConnection(
                WearConnectionState.CONNECTED,
                targetNode.displayName,
            )
            true
        } catch (err: Exception) {
            WearPlaybackRepository.updateConnection(WearConnectionState.DISCONNECTED)
            WearPlaybackRepository.setError(err.message ?: "Command failed")
            false
        }
    }
}
