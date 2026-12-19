/*
 * Ariya (2026) | AudioDecoderPolicy unit tests
 */

package moe.rukamori.archivetune.playback.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioDecoderPolicyTest {

    @Test
    fun `shouldRequestFloat prefers 32-bit float only when source exceeds 16-bit or lossless depth unknown`() {
        val pcm16 = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setPcmEncoding(C.ENCODING_PCM_16BIT)
            .build()
        val pcm24 = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_RAW)
            .setPcmEncoding(C.ENCODING_PCM_24BIT)
            .build()
        val opus = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_OPUS)
            .build()
        val unknownFlac = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_FLAC)
            .build()

        assertFalse(AudioDecoderPolicy.shouldRequestFloat(pcm16))
        assertTrue(AudioDecoderPolicy.shouldRequestFloat(pcm24))
        assertFalse(AudioDecoderPolicy.shouldRequestFloat(opus))
        assertTrue(AudioDecoderPolicy.shouldRequestFloat(unknownFlac))
        assertFalse(AudioDecoderPolicy.shouldRequestFloatForMediaCodec(unknownFlac))
        assertTrue(AudioDecoderPolicy.shouldRequestFloatForMediaCodec(pcm24))
    }

    @Test
    fun `selectDecodersByName prefers AOSP software decoders and drops buggy OEM codecs for FLAC and ALAC`() {
        val mixed = listOf("c2.sec.flac.decoder", "c2.android.flac.decoder", "c2.mtk.flac.decoder")
        assertEquals(
            listOf("c2.android.flac.decoder"),
            AudioDecoderPolicy.selectDecodersByName(MimeTypes.AUDIO_FLAC, mixed, hasFfmpegFallback = true) { it },
        )

        val vendorOnly = listOf("c2.sec.alac.decoder", "c2.dolby.alac.decoder")
        assertEquals(
            emptyList<String>(),
            AudioDecoderPolicy.selectDecodersByName(MimeTypes.AUDIO_ALAC, vendorOnly, hasFfmpegFallback = true) { it },
        )
        assertEquals(
            listOf("c2.dolby.alac.decoder"),
            AudioDecoderPolicy.selectDecodersByName(MimeTypes.AUDIO_ALAC, vendorOnly, hasFfmpegFallback = false) { it },
        )

        assertEquals(
            mixed,
            AudioDecoderPolicy.selectDecodersByName(MimeTypes.AUDIO_AAC, mixed, hasFfmpegFallback = true) { it },
        )
    }
}
