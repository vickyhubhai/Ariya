/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.discord

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Local Rich Presence path that talks to the installed Discord Android app over AIDL IPC.
 * It works without an OAuth token and is used when no token is available or the Gateway path fails.
 */
object DiscordIpcPresenceClient {
    private const val TAG = "DiscordIpcPresenceClient"
    private const val MIN_RECONNECT_GAP_MS = 4_000L

    private val mutex = Mutex()
    private var transport: DiscordIpcTransport? = null
    private var boundApplicationId: Long = 0L
    private var lastConnectionAttemptAtMs = 0L
    private var lastConnectionFailed = false

    @Volatile private var invalidatedListener: ((String) -> Unit)? = null

    val isConnected: Boolean
        get() = transport?.isOpen == true

    fun isAvailable(context: Context): Boolean =
        runCatching { DiscordIpcTransport.isDiscordInstalled(context.applicationContext ?: context) }
            .getOrDefault(false)

    fun setOnTransportInvalidated(listener: ((String) -> Unit)?) {
        invalidatedListener = listener
    }

    suspend fun updatePresence(
        context: Context,
        applicationId: Long,
        activity: DiscordPresenceActivity,
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (applicationId <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Invalid Discord application ID"))
            }
            var invalidationReason: String? = null
            val result =
                mutex.withLock {
                    val appContext = context.applicationContext ?: context
                    val existing = transport
                    if (existing != null && existing.isOpen && boundApplicationId == applicationId) {
                        if (existing.setActivity(activity)) {
                            DiscordRpcStatus.connected(DiscordTransportKind.LOCAL_IPC)
                    return@withLock Result.success(Unit)
                        }
                        safeCloseLocked("send_failed")
                        invalidationReason = "ipc_send_failed"
                        DiscordRpcStatus.error(DiscordTransportKind.LOCAL_IPC, "Discord IPC send failed")
                    } else if (existing != null) {
                        safeCloseLocked(if (boundApplicationId == applicationId) "transport_closed" else "application_changed")
                    }

                    val now = System.currentTimeMillis()
                    if (lastConnectionFailed && now - lastConnectionAttemptAtMs < MIN_RECONNECT_GAP_MS) {
                        DiscordRpcStatus.error(DiscordTransportKind.LOCAL_IPC, "Discord IPC reconnect cooldown")
                        return@withLock Result.failure(IllegalStateException("Discord IPC reconnect cooldown"))
                    }
                    lastConnectionAttemptAtMs = now
                    DiscordRpcStatus.connecting(DiscordTransportKind.LOCAL_IPC)
                    val connected = DiscordIpcTransport.connectOrNull(appContext, applicationId)
                    if (connected == null) {
                        lastConnectionFailed = true
                        DiscordRpcStatus.error(DiscordTransportKind.LOCAL_IPC, "Discord app not reachable")
                        return@withLock Result.failure(
                            IllegalStateException("Unable to connect to Discord local IPC"),
                        )
                    }
                    transport = connected
                    boundApplicationId = applicationId
                    lastConnectionFailed = false
                    if (connected.setActivity(activity)) {
                        DiscordRpcStatus.connected(DiscordTransportKind.LOCAL_IPC)
                        Result.success(Unit)
                    } else {
                        safeCloseLocked("initial_send_failed")
                        lastConnectionFailed = true
                        DiscordRpcStatus.error(DiscordTransportKind.LOCAL_IPC, "Discord IPC send failed")
                        Result.failure(IllegalStateException("Failed to send Discord IPC activity"))
                    }
                }
            invalidationReason?.let { reason ->
                Timber.tag(TAG).w("Discord IPC transport invalidated: %s", reason)
                runCatching { invalidatedListener?.invoke(reason) }
                    .onFailure { Timber.tag(TAG).w(it, "IPC invalidation listener failed") }
            }
            result
        }

    suspend fun clearPresence(): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val existing = transport ?: return@withLock Result.success(Unit)
                if (!existing.isOpen) {
                    safeCloseLocked("closed_before_clear")
                    return@withLock Result.success(Unit)
                }
                val cleared = existing.clearActivity()
                if (!cleared) {
                    safeCloseLocked("clear_failed")
                    Result.failure(IllegalStateException("Failed to clear Discord IPC activity"))
                } else {
                    Result.success(Unit)
                }
            }
        }

    suspend fun close() =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                safeCloseLocked("close")
                lastConnectionFailed = false
                DiscordRpcStatus.disconnected()
            }
        }

    private fun safeCloseLocked(reason: String) {
        val current = transport
        transport = null
        boundApplicationId = 0L
        if (current != null) {
            Timber.tag(TAG).d("Closing Discord IPC transport reason=%s", reason)
            runCatching { current.close() }
                .onFailure { Timber.tag(TAG).v(it, "Discord IPC close ignored") }
        }
    }
}
