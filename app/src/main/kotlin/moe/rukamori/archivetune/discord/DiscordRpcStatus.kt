/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.discord

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DiscordTransportKind {
    GATEWAY,
    LOCAL_IPC,
}

enum class DiscordConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR,
}

data class DiscordConnectionStatus(
    val state: DiscordConnectionState = DiscordConnectionState.DISCONNECTED,
    val transport: DiscordTransportKind? = null,
    val message: String? = null,
)

object DiscordRpcStatus {
    private val statusState = MutableStateFlow(DiscordConnectionStatus())
    val status: StateFlow<DiscordConnectionStatus> = statusState.asStateFlow()

    fun update(status: DiscordConnectionStatus) {
        statusState.value = status
    }

    fun connecting(transport: DiscordTransportKind) {
        statusState.value =
            DiscordConnectionStatus(
                state = DiscordConnectionState.CONNECTING,
                transport = transport,
            )
    }

    fun connected(transport: DiscordTransportKind) {
        statusState.value =
            DiscordConnectionStatus(
                state = DiscordConnectionState.CONNECTED,
                transport = transport,
            )
    }

    fun error(
        transport: DiscordTransportKind?,
        message: String?,
    ) {
        statusState.value =
            DiscordConnectionStatus(
                state = DiscordConnectionState.ERROR,
                transport = transport,
                message = message,
            )
    }

    fun disconnected() {
        statusState.value = DiscordConnectionStatus()
    }
}
