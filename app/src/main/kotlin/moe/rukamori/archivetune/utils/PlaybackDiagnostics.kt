/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.utils

import android.content.Context
import android.os.Build
import androidx.media3.common.Player
import com.ariya.music.BuildConfig
import moe.rukamori.archivetune.playback.audio.AudioSignalPathState
import moe.rukamori.archivetune.ui.state.PlayerUiState
import java.util.Locale

/**
 * Builds the readable diagnostics text behind the player menu's "Copy log".
 *
 * Deliberately constructed from state snapshots only: no stream URLs, request
 * headers, cookies or tokens are ever included (error messages have URLs
 * stripped), so the result is safe to paste into a bug report.
 */
object PlaybackDiagnostics {

    fun buildCopyLog(
        context: Context,
        state: PlayerUiState,
        signalPath: AudioSignalPathState,
        player: Player?,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Ariya ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) — playback log")
        sb.appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        sb.appendLine()
        sb.appendLine("-- Track --")
        sb.appendLine("id: ${state.trackUrl}")
        sb.appendLine("title: ${state.title}")
        sb.appendLine("artist: ${state.artist}")
        sb.appendLine("duration: ${state.durationMs}ms")
        sb.appendLine()
        sb.appendLine("-- Playback --")
        if (player != null) {
            sb.appendLine("state: ${playbackStateName(player.playbackState)}")
            sb.appendLine("playWhenReady: ${player.playWhenReady}")
            sb.appendLine("position: ${player.currentPosition}ms / ${player.duration.coerceAtLeast(0)}ms")
            sb.appendLine("buffered: ${player.bufferedPercentage}%")
            sb.appendLine("speed: ${player.playbackParameters.speed}")
            sb.appendLine("repeatMode: ${repeatModeName(player.repeatMode)}")
            sb.appendLine("shuffle: ${player.shuffleModeEnabled}")
            sb.appendLine("queue: ${player.mediaItemCount} items, index ${player.currentMediaItemIndex}")
        } else {
            sb.appendLine("(player unavailable)")
        }
        val err = state.playbackError
        if (err != null) {
            sb.appendLine("error: ${err.errorCodeName} — ${scrub(err.message.orEmpty())}")
        }
        sb.appendLine()
        sb.appendLine("-- Signal path --")
        val s = signalPath.source
        val d = signalPath.decoder
        val r = signalPath.resampler
        val dsp = signalPath.dsp
        val o = signalPath.output
        sb.appendLine("source: codec=${s.codec.ifBlank { "?" }} mime=${s.mimeType.ifBlank { "?" }} provider=${s.sourceProvider.ifBlank { "?" }}")
        sb.appendLine("source: ${s.sampleRateHz}Hz ${s.bitsPerSample}-bit x${s.channels}ch, nominal=${s.bitrateBps / 1000}kbps, measured=${s.measuredBitrateKbps ?: s.pcmKbps / 1000}kbps, lossless=${s.isLossless}")
        s.selectionDetail?.let { sb.appendLine("selection: ${scrub(it)}") }
        sb.appendLine("decoder: ${d.decoderName.ifBlank { "?" }} -> ${d.sampleRateHz}Hz/${d.bitDepth}-bit x${d.channels}ch float=${d.isFloat} offload=${d.isOffload}")
        sb.appendLine("resampler: active=${r.isActive} type=${r.resamplerType} ${r.inputSampleRateHz}Hz->${r.outputSampleRateHz}Hz dithered=${r.isDithered} floatOut=${r.isFloatOutput}")
        sb.appendLine("dsp: processors=${dsp.activeProcessors.joinToString { it.name }.ifBlank { "none" }} pcm=${dsp.pcmFormatLabel} bitPerfect=${dsp.isBitPerfect} normalization=${dsp.isNormalizationEnabled} (gain=${dsp.loudnessGainDb}dB)")
        sb.appendLine("dsp: speed=${dsp.speed} pitch=${dsp.pitch} buffer=${dsp.bufferMs}ms/${dsp.bufferFrames}f")
        sb.appendLine("output: ${o.deviceName.ifBlank { "default" }} kind=${o.deviceKind} mode=${o.outputMode} pass=${o.passStatus}")
        sb.appendLine("output: ${o.sampleRateHz}Hz/${o.bitDepth}-bit float=${o.isFloat} bitPerfect=${o.isBitPerfect} encoding=${o.audioTrackEncodingLabel.ifBlank { "?" }} casting=${o.isCasting} ${o.castDeviceName}")
        return sb.toString()
    }

    private fun playbackStateName(state: Int): String = when (state) {
        Player.STATE_IDLE -> "IDLE"
        Player.STATE_BUFFERING -> "BUFFERING"
        Player.STATE_READY -> "READY"
        Player.STATE_ENDED -> "ENDED"
        else -> "UNKNOWN($state)"
    }

    private fun repeatModeName(mode: Int): String = when (mode) {
        Player.REPEAT_MODE_OFF -> "OFF"
        Player.REPEAT_MODE_ONE -> "ONE"
        Player.REPEAT_MODE_ALL -> "ALL"
        else -> "UNKNOWN($mode)"
    }

    private val urlRegex = Regex("""https?://\S+""")
    private val queryRegex = Regex("""\?\S*""")

    internal fun scrub(text: String): String =
        text.replace(urlRegex, "<url>").let { queryRegex.replace(it, "") }
            .trim()
            .take(500)
}
