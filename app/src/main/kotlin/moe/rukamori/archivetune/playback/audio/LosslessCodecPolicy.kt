/*
 * Ariya (2026) | by Vicky
 * OpenTune (GPL-3.0) audio codec policy adaptation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.audio

import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import java.util.Locale

@UnstableApi
object LosslessCodecPolicy {
    fun isUnsafeFlacDecoder(name: String): Boolean {
        val normalized = name.lowercase(Locale.ROOT)
        return normalized == "c2.sec.flac.decoder" ||
            (normalized.startsWith("omx.sec.") && normalized.contains("flac"))
    }

    fun <T> filterSafeDecoders(
        mimeType: String,
        decoders: List<T>,
        nameOf: (T) -> String,
    ): List<T> {
        if (!mimeType.equals(MimeTypes.AUDIO_FLAC, ignoreCase = true) || decoders.isEmpty()) {
            return decoders
        }
        val filtered = decoders.filterNot { isUnsafeFlacDecoder(nameOf(it)) }
        return if (filtered.isNotEmpty()) filtered else decoders
    }

    fun wrapMediaCodecSelector(delegate: MediaCodecSelector): MediaCodecSelector =
        MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
            val raw = delegate.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
            filterSafeDecoders(mimeType, raw, MediaCodecInfo::name)
        }
}
