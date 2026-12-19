/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.haptics

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.HapticGenerator
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.playback.audio.PlaybackDiagnostics
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class MusicHapticsController @Inject constructor(
    @ApplicationContext private val context: Context,
) : HapticPulseListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    @Volatile private var hapticThreadStarted = false
    @Volatile private var hapticThread: HandlerThread? = null
    private val hapticHandler: Handler by lazy {
        val thread = HandlerThread("Ariya-MusicHaptics", Thread.NORM_PRIORITY).apply { start() }
        hapticThread = thread
        hapticThreadStarted = true
        Handler(thread.looper)
    }
    @Volatile private var vibratorMayBeActive = false

    private val allTaps: MutableSet<MusicHapticsAnalyzer> =
        Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<MusicHapticsAnalyzer, Boolean>()),
        )
    private val tapsByPlayer: MutableMap<Player, List<MusicHapticsAnalyzer>> =
        Collections.synchronizedMap(WeakHashMap())
    @Volatile private var activeTaps: List<MusicHapticsAnalyzer> = emptyList()
    @Volatile private var dspActive: Boolean = false
    private var boundPlayer: WeakReference<Player>? = null

    private val pulseToken = Any()
    @Volatile private var lastPulseUptimeMs = 0L
    @Volatile private var lastPulseWasKick = false

    private var hapticGenerator: HapticGenerator? = null
    private var currentAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var isPlayerPlaying: Boolean = false
    private var isUsbExclusiveActive: Boolean = false
    private var isCastingOrAuto: Boolean = false
    private var sessionStabilizeJob: Job? = null
    private var lastEngineStateLogged: String? = null
    @Volatile private var appVolume: Float = 1f

    private val _config = MutableStateFlow(MusicHapticsConfig())
    val config: StateFlow<MusicHapticsConfig> = _config.asStateFlow()

    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            scope.launch { reconcileEngineState() }
        }
    }

    init {
        runCatching {
            ContextCompat.registerReceiver(
                context,
                powerSaveReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
    }

    private val hasAmplitudeControl: Boolean by lazy {
        runCatching { vibrator?.hasAmplitudeControl() == true }.getOrDefault(false)
    }

    fun isDeviceHapticsCapable(): Boolean = vibrator?.hasVibrator() == true

    fun isHardwareHapticGeneratorAvailable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { HapticGenerator.isAvailable() }.getOrDefault(false)

    fun createAnalyzer(): MusicHapticsAnalyzer =
        MusicHapticsAnalyzer(this).also { tap ->
            tap.dropReporter = { reason, leadMs, ceilingMs ->
                PlaybackDiagnostics.event(
                    "Haptics",
                    "dropped a pulse: $reason (lead ${leadMs}ms, window ${ceilingMs}ms)",
                )
            }
            allTaps.add(tap)
        }

    fun registerPlayerTaps(player: Player, taps: List<MusicHapticsAnalyzer>) {
        tapsByPlayer[player] = taps.toList()
        if (boundPlayer?.get() === player) {
            activeTaps = taps.toList()
            reconcileEngineState()
        }
    }

    fun onPositionDiscontinuity() {
        clearPendingPulses()
    }

    fun updateConfig(newConfig: MusicHapticsConfig) {
        _config.value = newConfig
        reconcileEngineState()
    }

    fun setUsbExclusiveModeActive(active: Boolean) {
        if (isUsbExclusiveActive != active) {
            isUsbExclusiveActive = active
            reconcileEngineState()
        }
    }

    fun setCastingOrAutoActive(active: Boolean) {
        if (isCastingOrAuto != active) {
            isCastingOrAuto = active
            reconcileEngineState()
        }
    }

    fun bindToPlayer(player: Player) {
        boundPlayer = WeakReference(player)
        activeTaps = tapsByPlayer[player].orEmpty()
        clearPendingPulses()
        currentAudioSessionId = (player as? ExoPlayer)?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
        isPlayerPlaying = player.isPlaying
        reconcileEngineState()
    }

    fun onAudioSessionIdChanged(newSessionId: Int) {
        if (currentAudioSessionId == newSessionId) return
        currentAudioSessionId = newSessionId
        releaseHardwareGenerator()
        sessionStabilizeJob?.cancel()
        sessionStabilizeJob = scope.launch {
            delay(120L)
            reconcileEngineState()
        }
    }

    fun setAppVolume(volume: Float) {
        if (appVolume == volume) return
        appVolume = volume
        reconcileEngineState()
    }

    fun onIsPlayingChanged(isPlaying: Boolean) {
        isPlayerPlaying = isPlaying
        reconcileEngineState()
    }

    private fun blockedReason(): String? {
        val cfg = _config.value
        if (!cfg.enabled) return "the setting is off"
        if (!isDeviceHapticsCapable()) return "this device reports no vibrator"
        if (!isPlayerPlaying) return "playback is not running"
        if (appVolume <= 0f) return "the app volume is muted"
        if (isUsbExclusiveActive) return "USB exclusive output owns the audio"
        if (isCastingOrAuto) return "casting or Android Auto"
        if (cfg.pauseOnBatterySaver && powerManager?.isPowerSaveMode == true) return "battery saver"
        return null
    }

    private fun logEngineState(active: Boolean, reason: String) {
        val line = if (active) "engine on: $reason" else "engine off: $reason"
        if (line == lastEngineStateLogged) return
        lastEngineStateLogged = line
        PlaybackDiagnostics.event("Haptics", line)
    }

    private fun shouldUseHardwareGenerator(): Boolean {
        val cfg = _config.value
        if (!isHardwareHapticGeneratorAvailable()) return false
        if (currentAudioSessionId == C.AUDIO_SESSION_ID_UNSET || currentAudioSessionId <= 0) return false
        return when (cfg.engineMode) {
            MusicHapticsEngineMode.HARDWARE_NATIVE -> true
            MusicHapticsEngineMode.DSP_PRECISION -> false
            MusicHapticsEngineMode.AUTO -> false
        }
    }

    private fun setDspActive(active: Boolean) {
        dspActive = active
        val live = activeTaps
        synchronized(allTaps) {
            allTaps.forEach { tap -> tap.isAnalysisActive = active && live.contains(tap) }
        }
        if (!active) clearPendingPulses()
    }

    private fun clearPendingPulses() {
        if (hapticThreadStarted) {
            hapticHandler.removeCallbacksAndMessages(pulseToken)
        }
    }

    @Synchronized
    private fun reconcileEngineState() {
        val blocked = blockedReason()
        val active = blocked == null
        if (!active) {
            logEngineState(false, blocked.orEmpty())
            setDspActive(false)
            disableHardwareGenerator()
            if (vibratorMayBeActive && hapticThreadStarted) {
                vibratorMayBeActive = false
                hapticHandler.post { runCatching { vibrator?.cancel() } }
            }
            return
        }

        if (shouldUseHardwareGenerator()) {
            logEngineState(true, "Android native haptic generator")
            setDspActive(false)
            enableHardwareGenerator(currentAudioSessionId)
        } else {
            logEngineState(true, "precision DSP")
            disableHardwareGenerator()
            setDspActive(true)
        }
    }

    private fun enableHardwareGenerator(sessionId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        try {
            if (hapticGenerator == null) {
                hapticGenerator = HapticGenerator.create(sessionId)
            }
            hapticGenerator?.enabled = true
        } catch (_: Throwable) {
            releaseHardwareGenerator()
            setDspActive(true)
        }
    }

    private fun disableHardwareGenerator() {
        try {
            hapticGenerator?.enabled = false
        } catch (_: Throwable) {
        }
    }

    private fun releaseHardwareGenerator() {
        try {
            hapticGenerator?.enabled = false
            hapticGenerator?.release()
        } catch (_: Throwable) {
        } finally {
            hapticGenerator = null
        }
    }

    override fun onAnalysisFlushed() {
        clearPendingPulses()
    }

    override fun onHapticPulse(
        bassEnergy: Float,
        vocalEnergy: Float,
        isKick: Boolean,
        isSharpTransient: Boolean,
        leadTimeMs: Long,
    ) {
        if (!dspActive) return
        val cfg = _config.value

        val rawDrive: Float = when (cfg.mode) {
            MusicHapticsMode.BASS_AND_BEATS -> if (isKick) bassEnergy else return
            MusicHapticsMode.VOCALS_ONLY -> if (isKick) return else vocalEnergy
            MusicHapticsMode.WHOLE_SONG -> if (isKick) bassEnergy else vocalEnergy * 0.85f
        }
        if (rawDrive < 0.08f) return

        val fireAt = SystemClock.uptimeMillis() + (leadTimeMs - actuatorLatencyMs).coerceAtLeast(0L)
        hapticHandler.postAtTime({
            if (!dspActive) return@postAtTime
            val now = SystemClock.uptimeMillis()
            val preempts = isKick && !lastPulseWasKick
            if (!preempts && now - lastPulseUptimeMs < MIN_PULSE_SPACING_MS) return@postAtTime
            lastPulseUptimeMs = now
            lastPulseWasKick = isKick
            dispatchVibrationPulse(
                drive = rawDrive,
                isBassDominant = isKick,
                isSharpTransient = isSharpTransient,
                intensity = cfg.intensity,
            )
        }, pulseToken, fireAt)
    }

    fun triggerPreviewPulse(intensity: MusicHapticsIntensity = _config.value.intensity) {
        hapticHandler.post {
            dispatchVibrationPulse(
                drive = 0.85f,
                isBassDominant = true,
                isSharpTransient = true,
                intensity = intensity,
            )
        }
    }

    private fun dispatchVibrationPulse(
        drive: Float,
        isBassDominant: Boolean,
        isSharpTransient: Boolean,
        intensity: MusicHapticsIntensity,
    ) {
        val vib = vibrator ?: return
        vibratorMayBeActive = true
        try {
            if (hasAmplitudeControl) {
                val strength = (drive * intensity.amplitudeScale).coerceIn(0f, 1f)
                val peak = (motorFloorAmplitude + (255 - motorFloorAmplitude) * strength)
                    .roundToInt().coerceIn(motorFloorAmplitude, 255)
                val stretch = if (isLikelyErm) 1.6f else 1f
                fun ms(v: Long) = (v * stretch).toLong()
                val effect = when {
                    isBassDominant && isSharpTransient -> VibrationEffect.createWaveform(
                        longArrayOf(ms(40), ms(24)),
                        intArrayOf(peak, (peak * 0.35f).toInt().coerceAtLeast(1)),
                        -1,
                    )
                    isBassDominant -> VibrationEffect.createWaveform(
                        longArrayOf(ms(30), ms(14)),
                        intArrayOf((peak * 0.9f).toInt().coerceAtLeast(1), (peak * 0.5f).toInt().coerceAtLeast(1)),
                        -1,
                    )
                    else -> VibrationEffect.createOneShot(
                        ms(28),
                        (peak * 0.75f).toInt().coerceAtLeast(motorFloorAmplitude),
                    )
                }
                vib.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val strength = drive * intensity.amplitudeScale
                if (strength < 0.18f) return
                val effectId = when {
                    isBassDominant && (isSharpTransient || strength > 0.6f) -> VibrationEffect.EFFECT_HEAVY_CLICK
                    else -> VibrationEffect.EFFECT_CLICK
                }
                vib.vibrate(VibrationEffect.createPredefined(effectId))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(if (isBassDominant) 45L else 20L)
            }
        } catch (_: Throwable) {
        }
    }

    private val motorFloorAmplitude: Int by lazy {
        val mfg = Build.MANUFACTURER.lowercase()
        when {
            isLikelyErm -> 70
            mfg.contains("xiaomi") || mfg.contains("redmi") || mfg.contains("poco") -> 70
            mfg.contains("samsung") -> 50
            else -> 45
        }
    }

    private val actuatorLatencyMs: Long by lazy { if (isLikelyErm) 50L else 30L }

    private val isLikelyErm: Boolean by lazy {
        val mfg = Build.MANUFACTURER.lowercase()
        val model = Build.MODEL.lowercase()
        mfg.contains("motorola") || mfg.contains("infinix") || mfg.contains("tecno") ||
            mfg.contains("nokia") || mfg.contains("itel") ||
            (mfg.contains("samsung") && (model.startsWith("sm-a") || model.startsWith("sm-m")))
    }

    fun release() {
        sessionStabilizeJob?.cancel()
        setDspActive(false)
        releaseHardwareGenerator()
        if (vibratorMayBeActive && hapticThreadStarted) {
            vibratorMayBeActive = false
            hapticHandler.post { runCatching { vibrator?.cancel() } }
        }
        runCatching { context.unregisterReceiver(powerSaveReceiver) }
        if (hapticThreadStarted) {
            hapticThread?.quitSafely()
        }
    }

    private companion object {
        const val MIN_PULSE_SPACING_MS = 90L
    }
}
