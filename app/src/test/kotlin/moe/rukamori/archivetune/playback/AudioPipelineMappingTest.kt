package moe.rukamori.archivetune.playback

import moe.rukamori.archivetune.playback.audio.AudioSignalPathState
import moe.rukamori.archivetune.ui.player.opentune.formatKhz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AudioPipelineMappingTest {
    @Test
    fun `formatKhz strips trailing dot zero cleanly`() {
        assertEquals("48 kHz", formatKhz(48_000))
        assertEquals("44.1 kHz", formatKhz(44_100))
        assertEquals("96 kHz", formatKhz(96_000))
        assertEquals("192 kHz", formatKhz(192_000))
    }

    @Test
    fun `AudioSignalPathState holds extended OpenTune pipeline telemetry defaults and overrides`() {
        val state = AudioSignalPathState(
            source = AudioSignalPathState.SourceStage(
                codec = "FLAC",
                sampleRateHz = 96_000,
                bitsPerSample = 24,
                channels = 2,
                isLossless = true,
                sourceProvider = "Lossless",
                pcmKbps = 4608L,
            ),
            decoder = AudioSignalPathState.DecoderStage(
                sampleRateHz = 96_000,
                bitDepth = 24,
                isFloat = true,
                channels = 2,
                decoderName = "c2.android.flac.decoder",
                decoderOutputLabel = "Float32",
            ),
            dsp = AudioSignalPathState.DspStage(
                pcmFormatLabel = "Float32",
                speed = 1.0f,
                pitch = 1.0f,
                isNormalizationEnabled = true,
                loudnessGainDb = -3.2f,
                isSystemEffectsOpen = false,
                bufferMs = 120,
                bufferFrames = 5760,
            ),
            output = AudioSignalPathState.OutputDeviceStage(
                deviceName = "USB-C DAC",
                deviceKind = AudioSignalPathState.OutputDeviceKind.USB_DAC,
                outputMode = AudioSignalPathState.OutputPathMode.BIT_PERFECT_MIXER,
                sampleRateHz = 96_000,
                bitDepth = 24,
                isFloat = false,
                isBitPerfect = true,
                audioTrackEncodingLabel = "24-bit PCM",
                mixerSampleRateHz = 48_000,
            ),
        )

        assertEquals("Lossless", state.source.sourceProvider)
        assertEquals(4608L, state.source.pcmKbps)
        assertEquals("c2.android.flac.decoder", state.decoder.decoderName)
        assertEquals(120, state.dsp.bufferMs)
        assertEquals(5760, state.dsp.bufferFrames)
        assertFalse(state.dsp.isSystemEffectsOpen)
        assertEquals(48_000, state.output.mixerSampleRateHz)
    }
}
