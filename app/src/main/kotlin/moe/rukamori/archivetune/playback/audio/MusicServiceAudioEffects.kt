/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.audio

import moe.rukamori.archivetune.playback.EqCapabilities
import moe.rukamori.archivetune.playback.EqSettings
import moe.rukamori.archivetune.playback.MusicService
import moe.rukamori.archivetune.playback.PlaybackConstants

import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.audiodsp.FALL
import moe.rukamori.archivetune.audiodsp.ParametricEQ
import moe.rukamori.archivetune.audiodsp.RISE
import moe.rukamori.archivetune.playback.DspEqualizer
import timber.log.Timber
import kotlin.math.abs

internal inline fun <T> readAudioEffectValue(
    operation: String,
    block: () -> T,
): T? = runCatching(block).onFailure { error ->
    Timber.tag("MusicService").w(error, "Audio effect query failed: %s", operation)
}.getOrNull()

internal inline fun <T> MusicService.readAudioEffectValue(
    operation: String,
    block: () -> T,
): T? = moe.rukamori.archivetune.playback.audio.readAudioEffectValue(operation, block)

internal fun MusicService.updateEqCapabilitiesFromEffect() {
    // The DSP equalizer exposes the same ten-band layout on every device, so capabilities
    // are constant rather than read from hardware.
    eqCapabilities.value = DspEqualizer.capabilities()
}

internal fun MusicService.resetUnsupportedAudioEffects() {
    audioPolicyHolder.bassBoostUnsupported = false
    audioPolicyHolder.virtualizerUnsupported = false
    audioPolicyHolder.loudnessEnhancerUnsupported = false
}

internal fun MusicService.releaseAudioEffectInstances() {
    audioEffectsSessionId = null
    runCatching { bassBoost?.enabled = false }
    runCatching { bassBoost?.release() }
    runCatching { virtualizer?.enabled = false }
    runCatching { virtualizer?.release() }
    runCatching { loudnessEnhancer?.enabled = false }
    runCatching { loudnessEnhancer?.release() }
    bassBoost = null
    virtualizer = null
    loudnessEnhancer = null
    audioEffectsReady = false
}

internal fun MusicService.releaseAudioEffects() {
    audioEffectsInitializationJob?.cancel()
    audioEffectsInitializationJob = null
    releaseAudioEffectInstances()
}

internal fun MusicService.ensureAudioEffects(sessionId: Int) {
    if (sessionId <= 0) return
    if (audioEffectsSessionId == sessionId && audioEffectsReady) {
        // Re-apply desired settings without tearing down live effect instances so parameters stay intact.
        applySessionEffectsOnly(desiredEqSettings.value, sessionId)
        return
    }
    audioEffectsInitializationJob?.cancel()
    audioEffectsInitializationJob = null
    if (initializeAudioEffects(sessionId)) return
    audioEffectsInitializationJob = scope.launch {
        repeat(AudioPolicyConstants.AUDIO_EFFECT_INITIALIZATION_MAX_ATTEMPTS - 1) {
            delay(AudioPolicyConstants.AUDIO_EFFECT_INITIALIZATION_RETRY_DELAY_MS)
            if (!isPlayerInitialized() || localPlayer.audioSessionId != sessionId || !shouldKeepAudioEffectSessionOpen()) {
                return@launch
            }
            if (initializeAudioEffects(sessionId)) return@launch
        }
    }
}

internal fun MusicService.initializeAudioEffects(sessionId: Int): Boolean {
    releaseAudioEffectInstances()
    audioEffectsSessionId = sessionId
    updateEqCapabilitiesFromEffect()
    val settings = desiredEqSettings.value
    val ok = applySessionEffectsOnly(settings, sessionId)
    audioEffectsReady = ok
    pushActiveEqProfileToLiveProcessors()
    return ok
}

internal inline fun <T> MusicService.createAudioEffect(
    name: String,
    sessionId: Int,
    onUnsupported: () -> Unit,
    factory: () -> T,
): T? {
    return try {
        factory()
    } catch (e: UnsupportedOperationException) {
        Timber.tag(PlaybackConstants.TAG).w(e, "%s unsupported on this device/route (session %d)", name, sessionId)
        onUnsupported()
        null
    } catch (e: IllegalArgumentException) {
        Timber.tag(PlaybackConstants.TAG).w(e, "%s invalid argument for session %d", name, sessionId)
        null
    } catch (e: RuntimeException) {
        Timber.tag(PlaybackConstants.TAG).w(e, "%s initialization failed transiently for audio session %d", name, sessionId)
        null
    }
}

internal fun MusicService.applyEqSettingsToEffects(settings: EqSettings) {
    // Band shaping runs on the device-independent DSP processor inside each player's audio chain.
    equalizerController.updateProfile(settings)
    pushActiveEqProfileToLiveProcessors()
    reconcileAudioOffload()

    val sessionId = audioEffectsSessionId
        ?: openedAudioSessionId
        ?: runCatching { localPlayer.audioSessionId }.getOrNull()?.takeIf { it > 0 && shouldKeepAudioEffectSessionOpen() }
    if (sessionId != null && sessionId > 0) {
        applySessionEffectsOnly(settings, sessionId)
    }
}

private fun MusicService.applySessionEffectsOnly(settings: EqSettings, sessionId: Int): Boolean {
    if (sessionId <= 0) return false
    var allRequiredReady = true

    // 1. BassBoost (lazily created when enabled, released when disabled)
    if (settings.bassBoostEnabled && !audioPolicyHolder.bassBoostUnsupported) {
        val strength = settings.bassBoostStrength.coerceIn(0, 1000).toShort()
        val applied = applyOrRecreateBassBoost(sessionId, strength)
        if (!applied && !audioPolicyHolder.bassBoostUnsupported) allRequiredReady = false
    } else {
        runCatching { bassBoost?.enabled = false }
        runCatching { bassBoost?.release() }
        bassBoost = null
    }

    // 2. Virtualizer (lazily created when enabled, released when disabled)
    if (settings.virtualizerEnabled && !audioPolicyHolder.virtualizerUnsupported) {
        val strength = settings.virtualizerStrength.coerceIn(0, 1000).toShort()
        val applied = applyOrRecreateVirtualizer(sessionId, strength)
        if (!applied && !audioPolicyHolder.virtualizerUnsupported) allRequiredReady = false
    } else {
        runCatching { virtualizer?.enabled = false }
        runCatching { virtualizer?.release() }
        virtualizer = null
    }

    // 3. LoudnessEnhancer (lazily created when enabled, released when disabled)
    if (settings.outputGainEnabled && !audioPolicyHolder.loudnessEnhancerUnsupported) {
        val gainMb = settings.outputGainMb.coerceIn(-1500, 1500)
        val applied = applyOrRecreateLoudnessEnhancer(sessionId, gainMb)
        if (!applied && !audioPolicyHolder.loudnessEnhancerUnsupported) allRequiredReady = false
    } else {
        runCatching { loudnessEnhancer?.enabled = false }
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
    }

    return allRequiredReady
}

private fun MusicService.applyOrRecreateBassBoost(sessionId: Int, strength: Short): Boolean {
    repeat(2) { attempt ->
        val bb = bassBoost ?: createAudioEffect(
            name = "BassBoost",
            sessionId = sessionId,
            onUnsupported = { audioPolicyHolder.bassBoostUnsupported = true },
        ) {
            BassBoost(0, sessionId)
        }?.also { bassBoost = it } ?: return false

        val ok = runCatching {
            bb.setStrength(strength)
            val status = bb.setEnabled(true)
            if (status != AudioEffect.SUCCESS) {
                throw IllegalStateException("BassBoost.setEnabled(true) returned $status")
            }
            true
        }.onFailure { err ->
            Timber.tag(PlaybackConstants.TAG).w(err, "BassBoost apply failed (attempt=%d, session=%d)", attempt, sessionId)
            runCatching { bb.release() }
            bassBoost = null
        }.getOrDefault(false)

        if (ok) return true
    }
    return false
}

private fun MusicService.applyOrRecreateVirtualizer(sessionId: Int, strength: Short): Boolean {
    repeat(2) { attempt ->
        val v = virtualizer ?: createAudioEffect(
            name = "Virtualizer",
            sessionId = sessionId,
            onUnsupported = { audioPolicyHolder.virtualizerUnsupported = true },
        ) {
            Virtualizer(0, sessionId)
        }?.also { virtualizer = it } ?: return false

        val ok = runCatching {
            v.setStrength(strength)
            val status = v.setEnabled(true)
            if (status != AudioEffect.SUCCESS) {
                throw IllegalStateException("Virtualizer.setEnabled(true) returned $status")
            }
            true
        }.onFailure { err ->
            Timber.tag(PlaybackConstants.TAG).w(err, "Virtualizer apply failed (attempt=%d, session=%d)", attempt, sessionId)
            runCatching { v.release() }
            virtualizer = null
        }.getOrDefault(false)

        if (ok) return true
    }
    return false
}

private fun MusicService.applyOrRecreateLoudnessEnhancer(sessionId: Int, gainMb: Int): Boolean {
    repeat(2) { attempt ->
        val le = loudnessEnhancer ?: createAudioEffect(
            name = "LoudnessEnhancer",
            sessionId = sessionId,
            onUnsupported = { audioPolicyHolder.loudnessEnhancerUnsupported = true },
        ) {
            LoudnessEnhancer(sessionId)
        }?.also { loudnessEnhancer = it } ?: return false

        val ok = runCatching {
            le.setTargetGain(gainMb)
            val status = le.setEnabled(true)
            if (status != AudioEffect.SUCCESS) {
                throw IllegalStateException("LoudnessEnhancer.setEnabled(true) returned $status")
            }
            true
        }.onFailure { err ->
            Timber.tag(PlaybackConstants.TAG).w(err, "LoudnessEnhancer apply failed (attempt=%d, session=%d)", attempt, sessionId)
            runCatching { le.release() }
            loudnessEnhancer = null
        }.getOrDefault(false)

        if (ok) return true
    }
    return false
}

/**
 * Installs the parametric correction the listener picked for their headphone, or clears it.
 *
 * Only the shaping bands move: bass boost, virtualizer and output gain are session effects the
 * correction has nothing to say about, and switching a headphone profile must not quietly reset
 * them.
 */
internal fun MusicService.applyAutoEqProfileToEffects(profile: ParametricEQ?) {
    equalizerController.updateParametricProfile(profile)
    pushActiveEqProfileToLiveProcessors()
    reconcileAudioOffload()
}

/**
 * Hands the controller's current answer to every live player's processor. Both entry points above
 * go through here, so the graphic sliders and the parametric correction cannot both be right about
 * what the chain is running.
 */
internal fun MusicService.pushActiveEqProfileToLiveProcessors() {
    val active = equalizerController.activeProfile()
    for (processor in eqProcessorByPlayer.values) {
        equalizerController.applyTo(processor, active)
    }
}

internal fun MusicService.shouldKeepAudioEffectSessionOpen(): Boolean {
    if (!isPlayerInitialized()) return false
    val playbackState = localPlayer.playbackState
    return playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY
}

internal fun MusicService.reconcileAudioEffectSession() {
    if (!shouldKeepAudioEffectSessionOpen()) {
        closeAudioEffectSession()
        return
    }
    val sessionId = localPlayer.audioSessionId
    if (sessionId > 0) rebindAudioEffectSession(sessionId)
    if (!isCrossfading && !crossfadeHandoffInProgress && !crossmixDirector.isTransitioning) {
        RemixEffectController.reapply(forceReverbRecreate = false)
    }
}

internal fun MusicService.openAudioEffectSession() {
    if (isAudioEffectSessionOpened) return
    val sessionId = localPlayer.audioSessionId
    if (sessionId <= 0) return
    isAudioEffectSessionOpened = true
    audioPolicyHolder.audioEffectSessionOpenFlow.value = true
    openedAudioSessionId = sessionId
    ensureAudioEffects(sessionId)
    sendOpenAudioEffectSessionBroadcast(sessionId)
    if (!isCrossfading && !crossfadeHandoffInProgress && !crossmixDirector.isTransitioning) {
        RemixEffectController.reapply(forceReverbRecreate = false)
    }
}

internal fun MusicService.closeAudioEffectSession() {
    if (!isAudioEffectSessionOpened) return
    isAudioEffectSessionOpened = false
    audioPolicyHolder.audioEffectSessionOpenFlow.value = false
    val sessionId = openedAudioSessionId ?: runCatching { localPlayer.audioSessionId }.getOrNull()
    openedAudioSessionId = null
    releaseAudioEffects()
    if (sessionId == null || sessionId <= 0) return
    sendCloseAudioEffectSessionBroadcast(sessionId)
}

internal fun MusicService.rebindAudioEffectSession(newSessionId: Int) {
    if (newSessionId <= 0 || !shouldKeepAudioEffectSessionOpen()) return
    val oldSessionId = openedAudioSessionId
    if (!isAudioEffectSessionOpened) {
        openAudioEffectSession()
        return
    }
    if (oldSessionId == newSessionId) {
        ensureAudioEffects(newSessionId)
        return
    }
    if (oldSessionId != null && oldSessionId > 0) sendCloseAudioEffectSessionBroadcast(oldSessionId)
    resetUnsupportedAudioEffects()
    openedAudioSessionId = newSessionId
    ensureAudioEffects(newSessionId)
    sendOpenAudioEffectSessionBroadcast(newSessionId)
}

internal fun MusicService.sendOpenAudioEffectSessionBroadcast(sessionId: Int) {
    sendBroadcast(
        android.content.Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        },
    )
}

internal fun MusicService.sendCloseAudioEffectSessionBroadcast(sessionId: Int) {
    sendBroadcast(
        android.content.Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
        },
    )
}

internal fun MusicService.currentEffectivePlayerVolume(): Float = calculateEffectivePlayerVolume(playerVolume.value, normalizeFactor.value, audioFocusVolumeFactor.value)

internal fun MusicService.currentEffectivePlayerVolumeForMediaId(mediaId: String): Float {
    val targetNormalizeFactor = if (audioNormalizationEnabled) audioNormalizationFactorCache[mediaId] ?: 1f else 1f
    return calculateEffectivePlayerVolume(playerVolume.value, targetNormalizeFactor, audioFocusVolumeFactor.value)
}

internal fun MusicService.updateEffectiveVolume(finalVolume: Float) {
    if (!isPlayerInitialized() || !shouldRampEffectiveVolume(finalVolume)) {
        applyEffectiveVolumeImmediately(finalVolume)
        return
    }
    val startVolume = player.volume.takeIf { it.isFinite() }?.coerceIn(0f, maxSafeGainFactor) ?: finalVolume
    val targetVolume = finalVolume.coerceIn(0f, maxSafeGainFactor)
    if (abs(targetVolume - startVolume) <= AudioPolicyConstants.EFFECTIVE_VOLUME_RAMP_MIN_DELTA) {
        applyEffectiveVolumeImmediately(targetVolume)
        return
    }
    effectiveVolumeRampJob?.cancel()
    effectiveVolumeRampJob = scope.launch {
        val durationMs = if (targetVolume > startVolume) AudioPolicyConstants.EFFECTIVE_VOLUME_RAMP_UP_MS else AudioPolicyConstants.EFFECTIVE_VOLUME_RAMP_DOWN_MS
        val startedAtMs = android.os.SystemClock.elapsedRealtime()
        while (isActive) {
            val elapsedMs = android.os.SystemClock.elapsedRealtime() - startedAtMs
            val progress = (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val easedProgress = progress * progress * (3f - (2f * progress))
            val interpolatedVolume = startVolume + ((targetVolume - startVolume) * easedProgress)
            renderEffectiveVolume(interpolatedVolume)
            if (progress >= 1f) break
            delay(AudioPolicyConstants.EFFECTIVE_VOLUME_RAMP_FRAME_MS)
        }
        renderEffectiveVolume(targetVolume)
        effectiveVolumeRampJob = null
    }
}

internal fun MusicService.shouldRampEffectiveVolume(finalVolume: Float): Boolean {
    if (isCrossfading || crossfadeHandoffInProgress) return false
    if (!shouldKeepPlaybackAudible()) return false
    if (!finalVolume.isFinite()) return false
    if (player.volume <= AudioPolicyConstants.STUCK_MUTED_VOLUME_EPSILON) return false
    return true
}

internal fun MusicService.applyEffectiveVolumeImmediately(finalVolume: Float = currentEffectivePlayerVolume()) {
    effectiveVolumeRampJob?.cancel()
    effectiveVolumeRampJob = null
    renderEffectiveVolume(finalVolume)
}

internal fun MusicService.renderEffectiveVolume(finalVolume: Float = currentEffectivePlayerVolume()) {
    crossfadeBaseVolume = finalVolume
    val incomingPlayer = secondaryCrossfadePlayer
    if (isCrossfading && incomingPlayer != null) {
        val incomingBaseVolume = secondaryCrossfadeTarget?.let { currentEffectivePlayerVolumeForMediaId(it.mediaId) } ?: finalVolume
        crossfadeIncomingBaseVolume = incomingBaseVolume
        applyCrossfadeVolumes(crossfadeProgress, finalVolume, incomingBaseVolume, localPlayer, incomingPlayer)
        return
    }
    if (isPlayerInitialized()) player.volume = finalVolume
    incomingPlayer?.volume = 0f
}

internal fun MusicService.applyCrossfadeVolumes(progress: Float, outgoingBaseVolume: Float, incomingBaseVolume: Float, outgoingPlayer: ExoPlayer, incomingPlayer: ExoPlayer) {
    outgoingPlayer.volume = (outgoingBaseVolume * FALL(progress)).coerceIn(0f, maxSafeGainFactor)
    incomingPlayer.volume = (incomingBaseVolume * RISE(progress)).coerceIn(0f, maxSafeGainFactor)
}
