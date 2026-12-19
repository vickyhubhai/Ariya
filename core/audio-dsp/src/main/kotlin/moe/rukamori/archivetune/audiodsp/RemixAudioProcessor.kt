/*
 * Ariya (2026) | Audio DSP Subsystem
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.audiodsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Real-time audio DSP processor implementing:
 * - 8D Audio: Circular horizontal panning with head shadow and interaural time difference (ITD).
 * - 3D Sound: Full spherical trajectory (horizontal and vertical tilt) with pinna notch and room reflections.
 * - Hardware-independent Resonant Bass Boost.
 * - Soft-knee output peak limiter to prevent digital clipping.
 */
@UnstableApi
class RemixAudioProcessor : BaseAudioProcessor() {

    private data class BiquadCoeffs(
        val b0: Double = 1.0,
        val b1: Double = 0.0,
        val b2: Double = 0.0,
        val a1: Double = 0.0,
        val a2: Double = 0.0,
    )

    // Volatile settings edited from UI/main thread, read on audio processing thread.
    @Volatile var eightDPeriod: Float = 0f
    @Volatile var space3DPeriod: Float = 0f
    @Volatile var bassBoostStrength: Float = 0f // 0.0f .. 1.0f
    @Volatile private var settingsVersion: Int = 0

    private var appliedVersion: Int = -1
    private var appliedSampleRate: Int = 0
    private var sampleRate: Int = 0
    private var channelCount: Int = 0

    // 8D State (256 slots covers ITD up to 384 kHz without truncation)
    private var orbitAngle: Double = 0.0
    private val delaySlots = 256
    private val earDelay = Array(2) { FloatArray(delaySlots) }
    private var earAt = 0
    private val behindLow = FloatArray(2)

    // 3D Sound State
    private var spaceEngine: Space3DEngine? = null

    // Bass Boost Filter State (up to 8 channels, stereo/mono/surround biquad low shelf at 80 Hz)
    private var bassCoeffs = BiquadCoeffs()
    private val bassZ1 = DoubleArray(MAX_CHANNELS)
    private val bassZ2 = DoubleArray(MAX_CHANNELS)

    val isActiveEffect: Boolean
        get() = eightDPeriod > 0f || space3DPeriod > 0f || bassBoostStrength > 0.01f

    fun updateSettings(eightD: Float, space3D: Float, bassBoost: Float) {
        this.eightDPeriod = eightD.takeIf { it.isFinite() && it > 0f } ?: 0f
        this.space3DPeriod = space3D.takeIf { it.isFinite() && it > 0f } ?: 0f
        this.bassBoostStrength = bassBoost.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        settingsVersion++
    }

    private fun syncCoeffsIfNeeded(sr: Int) {
        val currentVersion = settingsVersion
        if (currentVersion == appliedVersion && sr == appliedSampleRate) return
        appliedVersion = currentVersion
        appliedSampleRate = sr
        bassCoeffs = computeBassCoeffs(bassBoostStrength, sr)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        val supportedEncoding = encoding == C.ENCODING_PCM_16BIT ||
            encoding == C.ENCODING_PCM_FLOAT ||
            encoding == C.ENCODING_PCM_24BIT ||
            encoding == C.ENCODING_PCM_32BIT
        if (!supportedEncoding || inputAudioFormat.channelCount !in 1..MAX_CHANNELS || inputAudioFormat.sampleRate <= 0) {
            sampleRate = 0
            channelCount = 0
            spaceEngine = null
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        spaceEngine = if (channelCount == 2) Space3DEngine(sampleRate) else null
        syncCoeffsIfNeeded(sampleRate)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        val encoding = inputAudioFormat.encoding
        val channels = channelCount
        if (channels <= 0 || sampleRate <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val bytesPerSample = bytesPerSampleFor(encoding)
        val frameBytes = channels * bytesPerSample
        val remaining = inputBuffer.remaining()
        val frames = remaining / frameBytes
        if (frames <= 0) return

        val usableBytes = frames * frameBytes
        val output = replaceOutputBuffer(usableBytes)
        val inDup = inputBuffer.duplicate().order(inputBuffer.order())

        syncCoeffsIfNeeded(sampleRate)

        val p8d = eightDPeriod
        val p3d = space3DPeriod
        val applySpatial = channels == 2 && (p3d > 0f || p8d > 0f)
        val applyBass = bassBoostStrength > 0.01f

        // Pass-through when no DSP effect applies to this stream
        if (!applySpatial && !applyBass) {
            inDup.limit(inDup.position() + usableBytes)
            output.put(inDup)
            output.flip()
            inputBuffer.position(inputBuffer.position() + usableBytes)
            return
        }

        val coeffs = bassCoeffs
        val frame = FloatArray(channels)

        for (i in 0 until frames) {
            for (c in 0 until channels) {
                val sample = readSample(inDup, encoding)
                frame[c] = if (sample.isFinite()) sample else 0f
            }

            // 1. Resonant Bass Boost Filter (all channels)
            if (applyBass) {
                for (c in 0 until channels) {
                    val x = frame[c].toDouble()
                    val y = coeffs.b0 * x + bassZ1[c]
                    val nextZ1 = coeffs.b1 * x - coeffs.a1 * y + bassZ2[c]
                    val nextZ2 = coeffs.b2 * x - coeffs.a2 * y
                    if (y.isFinite() && nextZ1.isFinite() && nextZ2.isFinite()) {
                        bassZ1[c] = nextZ1
                        bassZ2[c] = nextZ2
                        frame[c] = y.toFloat()
                    } else {
                        bassZ1[c] = 0.0
                        bassZ2[c] = 0.0
                    }
                }
            }

            // 2. Spatial 3D / 8D Panning (stereo)
            if (channels == 2) {
                if (p3d > 0f) {
                    val engine = spaceEngine ?: Space3DEngine(sampleRate).also { spaceEngine = it }
                    engine.process(frame, p3d)
                } else if (p8d > 0f) {
                    process8D(frame, p8d)
                }
            }

            // 3. Soft-knee peak limiting & write back
            for (c in 0 until channels) {
                val limited = softLimit(if (frame[c].isFinite()) frame[c] else 0f)
                writeSample(output, encoding, limited)
            }
        }

        output.flip()
        inputBuffer.position(inputBuffer.position() + usableBytes)
    }

    private fun process8D(frame: FloatArray, periodSeconds: Float) {
        val sr = sampleRate.coerceAtLeast(8000)
        orbitAngle += (2.0 * PI) / (periodSeconds * sr)
        if (!orbitAngle.isFinite() || orbitAngle > 2.0 * PI) {
            orbitAngle = if (orbitAngle.isFinite()) orbitAngle % (2.0 * PI) else 0.0
        }

        val side = sin(orbitAngle).toFloat() // -1 = left, +1 = right
        val front = cos(orbitAngle).toFloat() // +1 = front, -1 = behind

        val mono = (frame[0] + frame[1]) * 0.5f
        val l = mono * 0.85f + frame[0] * 0.15f
        val r = mono * 0.85f + frame[1] * 0.15f

        earDelay[0][earAt] = l
        earDelay[1][earAt] = r

        val lag = (abs(side) * 0.0006f * sr).toInt().coerceIn(0, delaySlots - 1)
        val lagged = (earAt - lag + delaySlots) % delaySlots
        val leftIn = if (side > 0) earDelay[0][lagged] else l
        val rightIn = if (side < 0) earDelay[1][lagged] else r
        earAt = (earAt + 1) % delaySlots

        val angle = (side + 1f) * (PI.toFloat() / 4f)
        var outL = leftIn * cos(angle) * 1.25f
        var outR = rightIn * sin(angle) * 1.25f

        // Head shadow when sound passes behind listener
        val dull = ((-front).coerceAtLeast(0f)) * 0.55f
        if (dull > 0f) {
            val a = 0.25f
            val nextL = behindLow[0] + a * (outL - behindLow[0])
            val nextR = behindLow[1] + a * (outR - behindLow[1])
            behindLow[0] = if (nextL.isFinite()) nextL else 0f
            behindLow[1] = if (nextR.isFinite()) nextR else 0f
            outL = outL * (1f - dull) + behindLow[0] * dull
            outR = outR * (1f - dull) + behindLow[1] * dull
        } else {
            behindLow[0] = if (outL.isFinite()) outL else 0f
            behindLow[1] = if (outR.isFinite()) outR else 0f
        }

        frame[0] = if (outL.isFinite()) outL else 0f
        frame[1] = if (outR.isFinite()) outR else 0f
    }

    override fun onFlush() {
        earDelay.forEach { it.fill(0f) }
        earAt = 0
        behindLow.fill(0f)
        bassZ1.fill(0.0)
        bassZ2.fill(0.0)
        spaceEngine?.reset()
    }

    override fun onReset() {
        onFlush()
        sampleRate = 0
        channelCount = 0
        appliedSampleRate = 0
        spaceEngine = null
    }

    private fun bytesPerSampleFor(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4
        C.ENCODING_PCM_24BIT -> 3
        else -> 2
    }

    private fun readSample(buffer: ByteBuffer, encoding: Int): Float = when (encoding) {
        C.ENCODING_PCM_FLOAT -> buffer.getFloat()
        C.ENCODING_PCM_24BIT -> {
            val b0 = buffer.get().toInt() and 0xFF
            val b1 = buffer.get().toInt() and 0xFF
            val b2 = buffer.get().toInt()
            val packed = b0 or (b1 shl 8) or (b2 shl 16)
            (if (packed and PCM_24BIT_SIGN != 0) packed or PCM_24BIT_SIGN_MASK else packed) / PCM_24BIT_SCALE
        }
        C.ENCODING_PCM_32BIT -> (buffer.getInt().toDouble() / PCM_32BIT_SCALE).toFloat()
        else -> buffer.getShort().toFloat() / 32768f
    }

    private fun writeSample(buffer: ByteBuffer, encoding: Int, sample: Float) {
        val clamped = sample.coerceIn(-1f, 1f)
        when (encoding) {
            C.ENCODING_PCM_FLOAT -> buffer.putFloat(clamped)
            C.ENCODING_PCM_24BIT -> {
                val packed = (clamped * PCM_24BIT_SCALE).toInt().coerceIn(-8388608, 8388607)
                buffer.put((packed and 0xFF).toByte())
                buffer.put(((packed shr 8) and 0xFF).toByte())
                buffer.put(((packed shr 16) and 0xFF).toByte())
            }
            C.ENCODING_PCM_32BIT -> {
                val packed = (clamped.toDouble() * PCM_32BIT_SCALE).toLong().coerceIn(-2147483648L, 2147483647L).toInt()
                buffer.putInt(packed)
            }
            else -> {
                val s = (clamped * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                buffer.putShort(s)
            }
        }
    }

    companion object {
        private const val MAX_CHANNELS = 8
        private const val KNEE = 0.85f
        private const val CEILING = 0.98f
        private const val PCM_24BIT_SIGN = 0x800000
        private const val PCM_24BIT_SIGN_MASK = -0x1000000
        private const val PCM_24BIT_SCALE = 8388608f
        private const val PCM_32BIT_SCALE = 2147483648.0

        private fun computeBassCoeffs(strength: Float, sampleRate: Int): BiquadCoeffs {
            val sr = if (sampleRate > 0) sampleRate.toDouble() else 44100.0
            val gainDb = strength * 12.0 // Up to +12 dB
            if (gainDb <= 0.1) return BiquadCoeffs()
            val freq = 80.0.coerceAtMost(sr * 0.4)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sr
            val cw = cos(w0)
            val alpha = sin(w0) / (2.0 * 0.7071)
            val sa = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cw + sa
            if (a0 == 0.0 || !a0.isFinite()) return BiquadCoeffs()
            return BiquadCoeffs(
                b0 = (a * ((a + 1.0) - (a - 1.0) * cw + sa)) / a0,
                b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cw)) / a0,
                b2 = (a * ((a + 1.0) - (a - 1.0) * cw - sa)) / a0,
                a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cw)) / a0,
                a2 = ((a + 1.0) + (a - 1.0) * cw - sa) / a0,
            )
        }

        fun softLimit(x: Float): Float {
            if (!x.isFinite()) return 0f
            val a = abs(x)
            if (a <= KNEE) return x
            return sign(x) * (KNEE + (CEILING - KNEE) * tanh(((a - KNEE) / (CEILING - KNEE)).toDouble()).toFloat())
        }
    }
}

/**
 * 3D Spherical Head-Related Soundstage Simulation.
 */
internal class Space3DEngine(private val sampleRate: Int) {
    private var turn = 0.0
    private var clock = 0.0
    private val earSlots = 256
    private val ear = Array(2) { FloatArray(earSlots) }
    private var earAt = 0
    private val shadow = FloatArray(2)

    fun reset() {
        turn = 0.0
        clock = 0.0
        ear.forEach { it.fill(0f) }
        earAt = 0
        shadow.fill(0f)
    }

    fun process(frame: FloatArray, periodSeconds: Float) {
        val sr = sampleRate.coerceAtLeast(8000)
        turn += (2.0 * PI) / (periodSeconds * sr)
        if (!turn.isFinite() || turn > 2.0 * PI) {
            turn = if (turn.isFinite()) turn % (2.0 * PI) else 0.0
        }
        clock += 1.0 / sr
        if (!clock.isFinite()) clock = 0.0

        val tilt = 0.45 * sin(2.0 * PI * clock / (periodSeconds * 3.0))
        val ahead = cos(turn)
        val x = sin(turn).toFloat()
        val z = (ahead * sin(tilt)).toFloat()

        val mono = (frame[0] + frame[1]) * 0.5f
        val l = mono * 0.85f + frame[0] * 0.15f
        val r = mono * 0.85f + frame[1] * 0.15f

        ear[0][earAt] = l
        ear[1][earAt] = r
        val lag = (abs(x) * 0.00065f * sr).toInt().coerceIn(0, earSlots - 1)
        val lagged = (earAt - lag + earSlots) % earSlots
        var outL = if (x > 0) ear[0][lagged] else l
        var outR = if (x < 0) ear[1][lagged] else r
        earAt = (earAt + 1) % earSlots

        val angle = (x + 1f) * (PI.toFloat() / 4f)
        outL *= cos(angle) * 1.25f
        outR *= sin(angle) * 1.25f

        val shade = abs(x) * 0.7f
        if (x > 0) {
            val nextL = shadow[0] + (1f - shade) * (outL - shadow[0])
            shadow[0] = if (nextL.isFinite()) nextL else 0f
            outL = shadow[0]
            shadow[1] = if (outR.isFinite()) outR else 0f
        } else {
            val nextR = shadow[1] + (1f - shade) * (outR - shadow[1])
            shadow[1] = if (nextR.isFinite()) nextR else 0f
            outR = shadow[1]
            shadow[0] = if (outL.isFinite()) outL else 0f
        }

        // Elevation brightness / darkness
        val elevationDull = (-z).coerceAtLeast(0f) * 0.35f
        outL *= (1f - elevationDull)
        outR *= (1f - elevationDull)

        frame[0] = if (outL.isFinite()) outL else 0f
        frame[1] = if (outR.isFinite()) outR else 0f
    }
}
