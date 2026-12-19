package moe.rukamori.archivetune.playback

import androidx.media3.common.MimeTypes
import moe.rukamori.archivetune.playback.audio.LosslessCodecPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LosslessCodecPolicyTest {
    @Test
    fun `isUnsafeFlacDecoder detects known broken Samsung Exynos FLAC codecs`() {
        assertTrue(LosslessCodecPolicy.isUnsafeFlacDecoder("c2.sec.flac.decoder"))
        assertTrue(LosslessCodecPolicy.isUnsafeFlacDecoder("OMX.SEC.flac.dec"))
        assertFalse(LosslessCodecPolicy.isUnsafeFlacDecoder("c2.android.flac.decoder"))
        assertFalse(LosslessCodecPolicy.isUnsafeFlacDecoder("c2.sec.aac.decoder"))
    }

    @Test
    fun `filterSafeDecoders removes unsafe Samsung FLAC codecs when safe decoder exists`() {
        val candidates = listOf("c2.sec.flac.decoder", "c2.android.flac.decoder", "OMX.SEC.flac.decoder")
        val safe = LosslessCodecPolicy.filterSafeDecoders(MimeTypes.AUDIO_FLAC, candidates) { it }
        assertEquals(listOf("c2.android.flac.decoder"), safe)
    }

    @Test
    fun `filterSafeDecoders preserves original list when filtering leaves none or non-FLAC`() {
        val onlySamsung = listOf("c2.sec.flac.decoder")
        assertEquals(onlySamsung, LosslessCodecPolicy.filterSafeDecoders(MimeTypes.AUDIO_FLAC, onlySamsung) { it })

        val aacList = listOf("c2.sec.flac.decoder", "c2.android.aac.decoder")
        assertEquals(aacList, LosslessCodecPolicy.filterSafeDecoders(MimeTypes.AUDIO_AAC, aacList) { it })
    }
}
