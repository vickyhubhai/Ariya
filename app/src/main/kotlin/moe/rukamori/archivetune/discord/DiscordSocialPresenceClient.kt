/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.discord

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

object DiscordSocialPresenceClient {
    private const val TAG = "DiscordSocialPresenceClient"
    private const val MAX_SEND_ATTEMPTS = 2

    private val mutex = Mutex()
    private val routeMutex = Mutex()
    private val callbackScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile private var gateway: GatewayClient? = null

    @Volatile private var activeToken: String? = null

    @Volatile private var transportInvalidatedListener: ((String) -> Unit)? = null

    @Volatile private var heartbeatJob: Job? = null
    @Volatile private var lastActivity: DiscordPresenceActivity? = null
    @Volatile private var lastContext: Context? = null
    @Volatile private var lastToken: String = ""

    val isStarted: Boolean
        get() = isConnectionUsable() || DiscordIpcPresenceClient.isConnected

    private fun isConnectionUsable(): Boolean {
        val currentGateway = gateway
        val currentToken = activeToken
        return currentGateway != null &&
            !currentToken.isNullOrBlank() &&
            currentGateway.isReady()
    }

    fun setOnTransportInvalidated(listener: ((String) -> Unit)?) {
        transportInvalidatedListener = listener
    }

    suspend fun updatePresence(
        context: Context? = null,
        accessToken: String,
        activity: DiscordPresenceActivity,
        refreshMode: String = DiscordRpcRefreshMode.EVENT_DRIVEN.key,
        updateIntervalSeconds: Int = DiscordRpcEngine.MIN_UPDATE_INTERVAL_SECONDS,
        force: Boolean = false,
    ): Result<Unit> {
        val result = performSend(context, accessToken.trim(), activity)
        if (result.isSuccess) {
            configureHeartbeat(
                context = context,
                token = accessToken.trim(),
                activity = activity,
                refreshMode = refreshMode,
                updateIntervalSeconds = updateIntervalSeconds,
            )
        }
        return result
    }

    private suspend fun performSend(
        context: Context?,
        token: String,
        activity: DiscordPresenceActivity,
    ): Result<Unit> =
        routeMutex.withLock {
            withContext(Dispatchers.IO) {
                var gatewayError: Throwable? = null
                if (token.isNotBlank()) {
                    val gatewayResult = updateGateway(token, activity)
                    if (gatewayResult.isSuccess) {
                        if (DiscordIpcPresenceClient.isConnected) {
                            runCatching { DiscordIpcPresenceClient.close() }
                            DiscordRpcStatus.connected(DiscordTransportKind.GATEWAY)
                        }
                        return@withContext gatewayResult
                    }
                    gatewayError = gatewayResult.exceptionOrNull()
                    mutex.withLock { tearDownLocked("gateway_failed_fallback") }
                }

                val appContext = context?.applicationContext ?: context
                if (appContext != null) {
                    val ipcResult =
                        runCatching {
                            DiscordIpcPresenceClient.updatePresence(
                                context = appContext,
                                applicationId = activity.applicationId,
                                activity = activity,
                            )
                        }.getOrElse { Result.failure(it) }
                    if (ipcResult.isSuccess) {
                        mutex.withLock { tearDownLocked("ipc_active") }
                        return@withContext ipcResult
                    }
                    val ipcError = ipcResult.exceptionOrNull()
                    Timber.tag(TAG).w(
                        "Discord presence failed via gateway=%s and IPC=%s",
                        gatewayError?.message,
                        ipcError?.message,
                    )
                    return@withContext Result.failure(
                        ipcError ?: gatewayError ?: Exception("Unable to connect to Discord"),
                    )
                }

                Result.failure(
                    gatewayError
                        ?: IllegalArgumentException("Discord access token is missing and IPC context unavailable"),
                )
            }
        }

    private suspend fun updateGateway(
        token: String,
        activity: DiscordPresenceActivity,
    ): Result<Unit> =
        mutex.withLock {
            if (!isConnectionUsable()) {
                DiscordRpcStatus.connecting(DiscordTransportKind.GATEWAY)
            }

            val presenceJson = buildPresencePayload(token, activity)
            var lastError: Throwable? = null

            repeat(MAX_SEND_ATTEMPTS) { attempt ->
                val connectResult = ensureConnected(token, force = attempt > 0)
                if (connectResult.isFailure) {
                    DiscordRpcStatus.error(
                        DiscordTransportKind.GATEWAY,
                        connectResult.exceptionOrNull()?.message,
                    )
                    return@withLock connectResult
                }

                val currentGateway = gateway
                val sent =
                    if (currentGateway != null && currentGateway.isReady()) {
                        currentGateway.sendPresenceUpdate(presenceJson)
                    } else {
                        false
                    }

                if (sent) {
                    DiscordRpcStatus.connected(DiscordTransportKind.GATEWAY)
                    if (attempt > 0) {
                        Timber.tag(TAG).i("updatePresence: sent after reconnect attempt=%d", attempt)
                    }
                    return@withLock Result.success(Unit)
                }

                lastError = Exception("Failed to send presence update (attempt=$attempt)")
                Timber.tag(TAG).w("updatePresence: send failed, reconnecting attempt=%d", attempt)
                tearDownLocked("presence_send_failed_$attempt")
            }

            DiscordRpcStatus.error(
                DiscordTransportKind.GATEWAY,
                lastError?.message,
            )
            Result.failure(lastError ?: Exception("Failed to send presence update"))
        }

    private fun configureHeartbeat(
        context: Context?,
        token: String,
        activity: DiscordPresenceActivity,
        refreshMode: String,
        updateIntervalSeconds: Int,
    ) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        lastActivity = activity
        lastContext = context?.applicationContext ?: context
        lastToken = token
        if (DiscordRpcRefreshMode.fromKey(refreshMode) != DiscordRpcRefreshMode.INTERVAL) return
        val intervalMs = DiscordRpcEngine.resolveUpdateIntervalSeconds(updateIntervalSeconds.toString()) * 1000L
        heartbeatJob =
            callbackScope.launch {
                while (isActive) {
                    delay(intervalMs)
                    val currentActivity = lastActivity ?: break
                    if (lastActivity !== currentActivity) continue
                    val result =
                        performSend(
                            context = lastContext,
                            token = lastToken,
                            activity = currentActivity,
                        )
                    if (result.isFailure) {
                        Timber.tag(TAG).w(
                            result.exceptionOrNull(),
                            "periodic presence refresh failed; will retry next interval",
                        )
                    }
                }
            }
    }

    private fun cancelHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        lastActivity = null
        lastContext = null
    }

    suspend fun clearPresence(accessToken: String? = null): Result<Unit> =
        routeMutex.withLock {
            cancelHeartbeat()
            withContext(Dispatchers.IO) {
                val token = accessToken?.trim().orEmpty()
                val gatewayToken = token.ifBlank { activeToken.orEmpty() }
                val gatewayResult =
                    if (gateway != null || gatewayToken.isNotBlank()) {
                        clearGateway(gatewayToken)
                    } else {
                        Result.success(Unit)
                    }
                val ipcResult =
                    runCatching { DiscordIpcPresenceClient.clearPresence() }
                        .getOrElse { Result.failure(it) }
                if (gatewayResult.isSuccess || ipcResult.isSuccess) {
                    DiscordRpcStatus.disconnected()
                    Result.success(Unit)
                } else {
                    Result.failure(
                        gatewayResult.exceptionOrNull()
                            ?: ipcResult.exceptionOrNull()
                            ?: Exception("Failed to clear presence"),
                    )
                }
            }
        }

    private suspend fun clearGateway(token: String): Result<Unit> =
        mutex.withLock {
            val empty =
                JSONObject().apply {
                    put("activities", JSONArray())
                    put("afk", false)
                    put("since", JSONObject.NULL)
                    put("status", "online")
                }

            if (token.isBlank()) {
                tearDownLocked("clear_without_token")
                return@withLock Result.success(Unit)
            }

            var lastError: Throwable? = null
            repeat(MAX_SEND_ATTEMPTS) { attempt ->
                val currentGateway = gateway
                if (currentGateway == null || !currentGateway.isReady()) {
                    val connectResult =
                        ensureConnected(token, force = currentGateway != null || attempt > 0)
                    if (connectResult.isFailure) return@withLock connectResult
                }

                val activeGateway = gateway
                val sent =
                    if (activeGateway != null && activeGateway.isReady()) {
                        activeGateway.sendPresenceUpdate(empty)
                    } else {
                        false
                    }

                if (sent) return@withLock Result.success(Unit)

                lastError = Exception("Failed to clear presence (attempt=$attempt)")
                Timber.tag(TAG).w("clearPresence: send failed, reconnecting attempt=%d", attempt)
                tearDownLocked("clear_send_failed_$attempt")
                if (token.isBlank()) return@withLock Result.failure(lastError!!)
            }

            Result.failure(lastError ?: Exception("Failed to clear presence"))
        }

    suspend fun close(): Result<Unit> =
        routeMutex.withLock {
            cancelHeartbeat()
            withContext(Dispatchers.IO) {
                mutex.withLock { tearDownLocked("close") }
                runCatching { DiscordIpcPresenceClient.close() }
                DiscordAssetRegistrar.clearCache()
                DiscordRpcStatus.disconnected()
                Result.success(Unit)
            }
        }

    private suspend fun ensureConnected(
        token: String,
        force: Boolean = false,
    ): Result<Unit> {
        val currentGateway = gateway
        val currentToken = activeToken
        if (!force && currentToken == token && currentGateway != null && currentGateway.isReady()) {
            return Result.success(Unit)
        }

        if (currentGateway != null) {
            Timber.tag(TAG).d(
                "ensureConnected: reconnecting force=%s tokenMatch=%s ready=%s",
                force,
                currentToken == token,
                currentGateway.isReady(),
            )
        }

        tearDownLocked(if (force) "ensure_force" else "ensure_reconnect")

        val newGateway = GatewayClient()
        attachCallbacks(newGateway)

        return try {
            newGateway.connect(token)
            if (!newGateway.isReady()) {
                throw IllegalStateException(
                    "Gateway connected but not ready (isConnected=${newGateway.isConnected()}, isReady=${newGateway.isReady()})",
                )
            }

            gateway = newGateway
            activeToken = token
            Timber.tag(TAG).i("ensureConnected: connected")
            Result.success(Unit)
        } catch (e: CancellationException) {
            cleanNewGateway(newGateway)
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "ensureConnected failed")
            cleanNewGateway(newGateway)
            Result.failure(e)
        }
    }

    private fun attachCallbacks(newGateway: GatewayClient) {
        newGateway.onClose = { info ->
            Timber.tag(TAG).w(
                "gateway closed code=%d reason=%s resumable=%s",
                info.code,
                info.reason,
                info.resumable,
            )
            invalidateGatewayAsync(newGateway, "gateway_closed_${info.code}")
        }
        newGateway.onError = { error ->
            Timber.tag(TAG).w(error, "gateway error")
        }
        newGateway.onReady = {
            Timber.tag(TAG).d("gateway ready")
        }
    }

    private fun invalidateGatewayAsync(
        expectedGateway: GatewayClient,
        reason: String,
    ) {
        callbackScope.launch {
            var invalidated = false
            mutex.withLock {
                if (gateway === expectedGateway) {
                    tearDownLocked(reason)
                    invalidated = true
                }
            }
            if (invalidated) {
                DiscordRpcStatus.disconnected()
                notifyTransportInvalidated(reason)
            }
        }
    }

    private fun notifyTransportInvalidated(reason: String) {
        runCatching { transportInvalidatedListener?.invoke(reason) }
            .onFailure { error ->
                Timber.tag(TAG).w(error, "transport invalidation listener failed")
            }
    }

    private fun cleanNewGateway(newGateway: GatewayClient) {
        newGateway.onClose = null
        newGateway.onError = null
        newGateway.onReady = null
        newGateway.onDebug = null
        runCatching { newGateway.disconnect() }
    }

    // must be called with mutex held
    private fun tearDownLocked(reason: String) {
        val currentGateway = gateway
        if (currentGateway != null) {
            Timber.tag(TAG).d("tearDownLocked: %s", reason)
            currentGateway.onClose = null
            currentGateway.onError = null
            currentGateway.onReady = null
            currentGateway.onDebug = null
            runCatching { currentGateway.disconnect() }
        }
        gateway = null
        activeToken = null
    }

    private suspend fun buildPresencePayload(
        token: String,
        activity: DiscordPresenceActivity,
    ): JSONObject {
        val (resolvedLarge, resolvedSmall) =
            DiscordAssetRegistrar.resolveImages(
                accessToken = token,
                largeImage = activity.assets.largeImage,
                smallImage = activity.assets.smallImage,
                applicationId = activity.applicationId,
            )

        val activityJson = JSONObject()

        activityJson.put("name", activity.name ?: "Ariya")
        activityJson.put("type", activity.type.nativeValue)

        activity.details?.let { activityJson.put("details", it) }
        activity.state?.let { activityJson.put("state", it) }

        activityJson.put("application_id", activity.applicationId)

        val timestamps = JSONObject()
        activity.timestamps.startEpochSeconds?.let {
            timestamps.put("start", it * 1000L)
        }
        activity.timestamps.endEpochSeconds?.let {
            timestamps.put("end", it * 1000L)
        }
        if (timestamps.length() > 0) {
            activityJson.put("timestamps", timestamps)
        }

        val assets = JSONObject()
        resolvedLarge?.let { assets.put("large_image", it) }
        activity.assets.largeText?.let { assets.put("large_text", it) }
        resolvedSmall?.let { assets.put("small_image", it) }
        activity.assets.smallText?.let { assets.put("small_text", it) }
        if (assets.length() > 0) {
            activityJson.put("assets", assets)
        }

        if (activity.buttons.isNotEmpty()) {
            val buttonsArray = JSONArray()
            val metadataUrls = JSONArray()
            for (button in activity.buttons.take(2)) {
                buttonsArray.put(button.label)
                metadataUrls.put(button.url)
            }
            activityJson.put("buttons", buttonsArray)
            val metadata = JSONObject()
            metadata.put("button_urls", metadataUrls)
            activityJson.put("metadata", metadata)
        }

        activityJson.put(
            "platform",
            DiscordActivityPlatform.wireValueFromBit(activity.supportedPlatforms),
        )

        val activities = JSONArray()
        activities.put(activityJson)

        val payload = JSONObject()
        payload.put("activities", activities)
        payload.put("afk", false)
        payload.put("since", JSONObject.NULL)
        payload.put(
            "status",
            when (activity.onlineStatus) {
                DiscordOnlineStatus.Idle -> "idle"
                DiscordOnlineStatus.Dnd -> "dnd"
                else -> "online"
            },
        )

        return payload
    }
}
