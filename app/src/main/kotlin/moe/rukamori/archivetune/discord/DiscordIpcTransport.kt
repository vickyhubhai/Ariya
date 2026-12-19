/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.discord

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.Process
import com.ariya.music.BuildConfig
import com.discord.socialsdk.rpc.IDiscordRpcCallback
import com.discord.socialsdk.rpc.IDiscordRpcConnection
import com.discord.socialsdk.rpc.IDiscordRpcService
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.Closeable
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * Native Android AIDL IPC transport talking directly to the installed Discord client's bound
 * `IDiscordRpcService`. Requires no user token when the Discord app is installed and signed in.
 */
internal class DiscordIpcTransport private constructor(
    private val context: Context,
    private val connection: ServiceConnection,
    private val rpcConnection: IDiscordRpcConnection,
    private val applicationId: Long,
) : Closeable {

    private val open = AtomicBoolean(true)
    private val nonceCounter = AtomicInteger(1)

    val isOpen: Boolean
        get() = open.get() && runCatching { rpcConnection.asBinder().isBinderAlive }.getOrDefault(false)

    fun setActivity(activity: DiscordPresenceActivity): Boolean {
        if (!isOpen) return false
        val activityJson = JSONObject().apply {
            activity.name?.takeIf { it.isNotBlank() }?.let { put("name", it) }
            put("type", activity.type.nativeValue)
            activity.details?.takeIf { it.isNotBlank() }?.let { put("details", it) }
            activity.state?.takeIf { it.isNotBlank() }?.let { put("state", it) }
            put("application_id", applicationId.toString())

            val timestamps = JSONObject().apply {
                activity.timestamps.startEpochSeconds?.let { put("start", it) }
                activity.timestamps.endEpochSeconds?.let { put("end", it) }
            }
            if (timestamps.length() > 0) put("timestamps", timestamps)

            val assets = JSONObject().apply {
                activity.assets.largeImage?.takeIf { it.isNotBlank() }?.let { put("large_image", it) }
                activity.assets.largeText?.takeIf { it.isNotBlank() }?.let { put("large_text", it) }
                activity.assets.smallImage?.takeIf { it.isNotBlank() }?.let { put("small_image", it) }
                activity.assets.smallText?.takeIf { it.isNotBlank() }?.let { put("small_text", it) }
            }
            if (assets.length() > 0) put("assets", assets)

            if (activity.buttons.isNotEmpty()) {
                val buttons = JSONArray()
                activity.buttons.take(2).forEach { button ->
                    buttons.put(
                        JSONObject().apply {
                            put("label", button.label)
                            put("url", button.url)
                        },
                    )
                }
                put("buttons", buttons)
            }
            put("instance", true)
        }
        val frame =
            JSONObject().apply {
                put("cmd", "SET_ACTIVITY")
                put(
                    "args",
                    JSONObject().apply {
                        put("pid", Process.myPid())
                        put("activity", activityJson)
                    },
                )
                put("nonce", "ariya-${nonceCounter.getAndIncrement()}-${UUID.randomUUID()}")
            }.toString()
        return sendFrame(frame)
    }

    fun clearActivity(): Boolean {
        if (!isOpen) return false
        val frame =
            JSONObject().apply {
                put("cmd", "SET_ACTIVITY")
                put(
                    "args",
                    JSONObject().apply {
                        put("pid", Process.myPid())
                        put("activity", JSONObject.NULL)
                    },
                )
                put("nonce", "ariya-${nonceCounter.getAndIncrement()}-${UUID.randomUUID()}")
            }.toString()
        return sendFrame(frame)
    }

    private fun sendFrame(frame: String): Boolean =
        runCatching {
            rpcConnection.sendFrame(frame)
            true
        }.getOrElse { error ->
            Timber.tag(TAG).w(error, "IPC sendFrame failed")
            open.set(false)
            false
        }

    override fun close() {
        if (!open.getAndSet(false)) return
        runCatching { rpcConnection.disconnect() }
            .onFailure { Timber.tag(TAG).v(it, "Discord IPC rpc disconnect ignored") }
        runCatching { context.unbindService(connection) }
            .onFailure { Timber.tag(TAG).v(it, "Discord IPC unbind ignored") }
    }

    companion object {
        private const val TAG = "DiscordIpcTransport"
        private const val RPC_ACTION = "com.discord.socialsdk.rpc.IDiscordRpcService"
        private const val RPC_VERSION = "1"
        private const val CONNECT_TIMEOUT_MS = 3_000L
        private val DISCORD_PACKAGES =
            listOf(
                "com.discord",
                "com.discord.canary",
                "com.discord.ptb",
                "com.discord.debug",
            )

        fun isDiscordInstalled(context: Context): Boolean =
            DISCORD_PACKAGES.any { pkg ->
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getPackageInfo(pkg, 0)
                    }
                    true
                }.getOrDefault(false)
            }

        private fun exportedRpcComponent(
            pm: PackageManager,
            pkg: String,
        ): ComponentName? {
            val services =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)).services
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, PackageManager.GET_SERVICES).services
                } ?: return null
            for (info in services) {
                if (!info.exported) continue
                val name = info.name.orEmpty()
                if (name.contains("rpc", ignoreCase = true)) {
                    return ComponentName(pkg, name)
                }
            }
            return null
        }

        private fun resolveRpcComponent(
            pm: PackageManager,
            pkg: String,
        ): ComponentName? {
            val intent = Intent(RPC_ACTION).setPackage(pkg)
            val queried =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentServices(
                        intent,
                        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentServices(intent, PackageManager.MATCH_ALL)
                }
            queried.firstOrNull()?.serviceInfo?.let {
                return ComponentName(it.packageName, it.name)
            }
            val resolved =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.resolveService(
                        intent,
                        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.resolveService(intent, PackageManager.MATCH_ALL)
                }
            return resolved?.serviceInfo?.let { ComponentName(it.packageName, it.name) }
        }

        private fun findRpcComponent(context: Context): ComponentName? {
            val pm = context.packageManager
            for (pkg in DISCORD_PACKAGES) {
                runCatching { exportedRpcComponent(pm, pkg) }.getOrNull()?.let { return it }
                runCatching { resolveRpcComponent(pm, pkg) }.getOrNull()?.let { return it }
            }
            return null
        }

        suspend fun connectOrNull(
            context: Context,
            applicationId: Long = BuildConfig.DISCORD_APPLICATION_ID_LONG,
            timeoutMs: Long = CONNECT_TIMEOUT_MS,
        ): DiscordIpcTransport? {
            if (applicationId <= 0L) return null
            val appContext = context.applicationContext ?: context
            val component =
                runCatching { findRpcComponent(appContext) }.getOrNull()
                    ?: run {
                        Timber.tag(TAG).w("Discord RPC service not found (Discord missing or queries blocked)")
                        return null
                    }
            val intent = Intent(RPC_ACTION).setComponent(component)

            val bound =
                withTimeoutOrNull(timeoutMs) {
                    suspendCancellableCoroutine { continuation ->
                        val resumed = AtomicBoolean(false)
                        fun safeResume(binder: IBinder?, connection: ServiceConnection?) {
                            if (resumed.compareAndSet(false, true) && continuation.isActive) {
                                continuation.resume(binder to connection)
                            }
                        }

                        val connection =
                            object : ServiceConnection {
                                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                                    if (service == null) {
                                        Timber.tag(TAG).w("Discord RPC connected with null binder")
                                        safeResume(null, this)
                                        return
                                    }
                                    safeResume(service, this)
                                }

                                override fun onServiceDisconnected(name: ComponentName?) {
                                    Timber.tag(TAG).d("Discord RPC service disconnected")
                                }

                                override fun onBindingDied(name: ComponentName?) {
                                    Timber.tag(TAG).w("Discord RPC binding died")
                                    safeResume(null, this)
                                }

                                override fun onNullBinding(name: ComponentName?) {
                                    Timber.tag(TAG).w("Discord RPC returned null binding")
                                    safeResume(null, this)
                                }
                            }

                        val ok =
                            runCatching {
                                appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE)
                            }.onFailure {
                                Timber.tag(TAG).w(it, "Discord RPC bindService threw for %s", component)
                            }.getOrDefault(false)
                        if (!ok) {
                            Timber.tag(TAG).w("Discord RPC bindService returned false for %s", component)
                            safeResume(null, null)
                            return@suspendCancellableCoroutine
                        }
                        continuation.invokeOnCancellation {
                            runCatching { appContext.unbindService(connection) }
                        }
                    }
                }
            val binder = bound?.first
            val connection = bound?.second
            if (binder == null || connection == null) {
                if (connection != null) runCatching { appContext.unbindService(connection) }
                Timber.tag(TAG).w("Discord RPC bind failed or timed out for %s", component)
                return null
            }

            val rpcService = IDiscordRpcService.Stub.asInterface(binder)
            val callback =
                object : IDiscordRpcCallback.Stub() {
                    override fun onFrame(frame: String?) = Unit

                    override fun onClose(code: Int, message: String?) {
                        Timber.tag(TAG).d("Discord RPC closed code=%d message=%s", code, message)
                    }
                }
            val rpcConnection =
                runCatching {
                    rpcService.connect(applicationId, RPC_VERSION, callback)
                }.onFailure {
                    Timber.tag(TAG).w(it, "Discord RPC connect() failed for appId=%d", applicationId)
                }.getOrNull()
            if (rpcConnection == null) {
                runCatching { appContext.unbindService(connection) }
                return null
            }
            Timber.tag(TAG).d("Connected Discord AIDL IPC to %s (appId=%d)", component, applicationId)
            return DiscordIpcTransport(appContext, connection, rpcConnection, applicationId)
        }
    }
}
