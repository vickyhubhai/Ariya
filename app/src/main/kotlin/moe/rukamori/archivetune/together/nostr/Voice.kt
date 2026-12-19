/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together implementation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.together.nostr

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * AAC frames packed for a message: each a two-byte big-endian length, then
 * the frame.
 */
object VoiceFrames {
    fun pack(frames: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        frames.forEach { f ->
            require(f.size <= 0xFFFF)
            out.write(f.size ushr 8)
            out.write(f.size and 0xFF)
            out.write(f)
        }
        return out.toByteArray()
    }

    /** The frames in [data], or null if it isn't a packing of them. */
    fun unpack(data: ByteArray): List<ByteArray>? {
        val frames = mutableListOf<ByteArray>()
        var i = 0
        while (i < data.size) {
            if (i + 2 > data.size) return null
            val n = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            i += 2
            if (n == 0 || i + n > data.size) return null
            frames += data.copyOfRange(i, i + n)
            i += n
        }
        return frames
    }
}

private const val RATE = 16_000
private const val BITRATE = 24_000
private const val MIME = MediaFormat.MIMETYPE_AUDIO_AAC

/** Samples in one AAC-LC frame. */
private const val FRAME_SAMPLES = 1024
private const val TAG = "AriyaVoice"

/** ms of audio in [frames] AAC frames. */
internal fun framesMs(frames: Int): Long = frames * FRAME_SAMPLES * 1000L / RATE

/**
 * Calibrated speech detector for real-time calls: opens after 2 loud frames
 * and stays open for [hangFrames] so pauses between words do not chop sentences.
 */
internal class SpeechGate(private val hangFrames: Int = 18) {
    private var floor = 80.0
    private var loudRun = 0
    private var hang = 0
    var open = false
        private set

    fun next(rms: Double): Boolean {
        val loud = rms > maxOf(floor * 2.2, 120.0)
        floor = when {
            rms < floor -> floor * 0.8 + rms * 0.2
            open -> floor * 0.998 + rms * 0.002
            else -> floor * 0.98 + rms * 0.02
        }.coerceIn(25.0, 4_000.0)
        if (loud) {
            loudRun++
            if (loudRun >= 2) {
                open = true
                hang = hangFrames
            }
        } else {
            loudRun = 0
            if (open && --hang <= 0) open = false
        }
        return open
    }

    companion object {
        fun rms(pcm: ByteArray, bytes: Int): Double {
            var sum = 0.0
            val n = bytes / 2
            if (n == 0) return 0.0
            for (i in 0 until n) {
                val v = ((pcm[2 * i + 1].toInt() shl 8) or (pcm[2 * i].toInt() and 0xFF)).toShort().toDouble()
                sum += v * v
            }
            return kotlin.math.sqrt(sum / n)
        }
    }
}

/**
 * Captures the microphone as AAC-LC, with hardware AcousticEchoCanceler and
 * NoiseSuppressor when available.
 *
 * When [gate] is true (live call), packets are small (~256 ms) for responsive
 * bidirectional conversation and include codec config so any peer joining or
 * receiving out-of-order packets decodes cleanly.
 */
class VoiceRecorder(
    context: Context,
    private val maxMs: Long,
    private val gate: Boolean = false,
    private val duck: Boolean = true,
    private val onSpeaking: (Boolean) -> Unit = {},
    private val onError: (String) -> Unit = {},
    private val onPiece: (cfg: ByteArray?, frames: List<ByteArray>, msSoFar: Long, last: Boolean) -> Unit,
) {
    @Volatile private var running = false
    @Volatile var muted = false
    private var worker: Thread? = null
    private val focus = Focus(context)

    val isRecording get() = running

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return false
        val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) {
            onError("Microphone buffer unavailable")
            return false
        }
        val record = createAudioRecord(minBuf * 4) ?: run {
            onError("Could not initialize microphone")
            return false
        }
        val aec = if (AcousticEchoCanceler.isAvailable()) {
            runCatching { AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
        } else {
            null
        }
        val ns = if (NoiseSuppressor.isAvailable()) {
            runCatching { NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true } }.getOrNull()
        } else {
            null
        }
        val codec = runCatching {
            MediaCodec.createEncoderByType(MIME).apply {
                configure(
                    MediaFormat.createAudioFormat(MIME, RATE, 1).apply {
                        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                        setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
                        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, minBuf * 4)
                    },
                    null,
                    null,
                    MediaCodec.CONFIGURE_FLAG_ENCODE,
                )
                start()
            }
        }.getOrNull() ?: run {
            runCatching { aec?.release() }
            runCatching { ns?.release() }
            record.release()
            onError("Voice encoder unavailable")
            return false
        }
        running = true
        if (duck) focus.take()
        try {
            record.startRecording()
        } catch (e: Exception) {
            running = false
            if (duck) focus.drop()
            runCatching { aec?.release() }
            runCatching { ns?.release() }
            runCatching { codec.stop(); codec.release() }
            record.release()
            onError("Microphone could not start")
            Timber.tag(TAG).w(e, "AudioRecord.startRecording failed")
            return false
        }
        worker = thread(name = "voice-record") {
            try {
                encode(record, codec)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Recording failed")
                onError("Voice capture stopped unexpectedly")
            } finally {
                runCatching { record.stop() }
                record.release()
                runCatching { aec?.release() }
                runCatching { ns?.release() }
                runCatching { codec.stop() }
                codec.release()
                if (duck) focus.drop()
                running = false
            }
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(bufferSize: Int): AudioRecord? {
        val sources = listOf(MediaRecorder.AudioSource.VOICE_COMMUNICATION, MediaRecorder.AudioSource.MIC)
        for (source in sources) {
            val rec = runCatching {
                AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize)
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                return rec
            }
            rec?.release()
        }
        return null
    }

    /** Ends the recording; the last piece goes out from the recording thread. */
    fun stop() {
        running = false
    }

    private fun encode(record: AudioRecord, codec: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        val pcm = ByteArray(FRAME_SAMPLES * 2)
        var cfg: ByteArray? = null
        var cfgSent = false
        var pending = mutableListOf<ByteArray>()
        var total = 0
        var samplesIn = 0L
        var eosQueued = false
        var done = false
        // 4 AAC frames (~256ms) for responsive real-time calls; ~1s for saved voice notes.
        val framesPerPiece = if (gate) 4 else (RATE / FRAME_SAMPLES)
        val speech = SpeechGate()
        val voiced = ArrayDeque<Boolean>()
        val preroll = ArrayDeque<ByteArray>()
        var spurt = false
        var spurtFrames = 0
        var micGone = false
        while (!done) {
            if (!eosQueued) {
                val stopNow = !running || micGone || framesMs((samplesIn / FRAME_SAMPLES).toInt()) >= maxMs
                val inIndex = codec.dequeueInputBuffer(10_000)
                if (inIndex >= 0) {
                    val buf = codec.getInputBuffer(inIndex)!!
                    if (stopNow) {
                        codec.queueInputBuffer(
                            inIndex,
                            0,
                            0,
                            samplesIn * 1_000_000 / RATE,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                        )
                        eosQueued = true
                    } else {
                        val n = record.read(pcm, 0, minOf(pcm.size, buf.capacity()))
                        if (n > 0) {
                            buf.clear()
                            buf.put(pcm, 0, n)
                            codec.queueInputBuffer(inIndex, 0, n, samplesIn * 1_000_000 / RATE, 0)
                            samplesIn += n / 2
                            if (gate) voiced.addLast(speech.next(SpeechGate.rms(pcm, n)) && !muted)
                        } else {
                            if (n < 0) micGone = true
                            codec.queueInputBuffer(inIndex, 0, 0, samplesIn * 1_000_000 / RATE, 0)
                        }
                    }
                }
            }
            var outIndex = codec.dequeueOutputBuffer(info, 10_000)
            while (outIndex >= 0) {
                val out = codec.getOutputBuffer(outIndex)!!
                val bytes = ByteArray(info.size).also {
                    out.position(info.offset)
                    out.get(it)
                }
                val isCfg = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                codec.releaseOutputBuffer(outIndex, false)
                val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                if (eos) done = true
                if (gate) {
                    if (isCfg) {
                        cfg = bytes
                    } else if (cfg != null) {
                        val talk = bytes.isNotEmpty() && (voiced.removeFirstOrNull() ?: spurt)
                        if (talk) {
                            if (!spurt) {
                                spurt = true
                                pending = preroll.toMutableList()
                                preroll.clear()
                                spurtFrames = pending.size
                                onSpeaking(true)
                            }
                            pending += bytes
                            spurtFrames++
                        } else if (bytes.isNotEmpty()) {
                            preroll.addLast(bytes)
                            while (preroll.size > 4) preroll.removeFirst()
                        }
                        val end = spurt && (!talk || eos)
                        if (spurt && (pending.size >= framesPerPiece || end)) {
                            // Always attach cfg (2 bytes) to live pieces so out-of-order relays decode safely.
                            onPiece(cfg, pending, framesMs(spurtFrames), end)
                            pending = mutableListOf()
                        }
                        if (end) {
                            spurt = false
                            onSpeaking(false)
                        }
                    }
                    if (eos) break
                    outIndex = codec.dequeueOutputBuffer(info, 0)
                    continue
                }
                when {
                    isCfg -> cfg = bytes
                    bytes.isNotEmpty() -> {
                        pending += bytes
                        total++
                    }
                }
                if ((pending.size >= framesPerPiece || eos) && cfg != null) {
                    onPiece(if (cfgSent) null else cfg, pending, framesMs(total), eos)
                    cfgSent = true
                    pending = mutableListOf()
                }
                if (eos) break
                outIndex = codec.dequeueOutputBuffer(info, 0)
            }
        }
        if (gate && spurt) {
            onSpeaking(false)
        }
        if (!gate && !cfgSent && cfg != null) onPiece(cfg, pending, framesMs(total), true)
    }
}

/**
 * Plays AAC voice clips: live talk as pieces arrive ([talk]), each clip on its
 * own mixer track with ordered jitter reassembly so several people talking at
 * once are heard together cleanly, and saved chat voice notes ([play]) sequentially.
 */
class VoicePlayer(context: Context) {
    private class Job(
        val id: String,
        @Volatile var cfg: ByteArray?,
        val pieces: LinkedBlockingQueue<List<ByteArray>> = LinkedBlockingQueue(),
        val reorder: TreeMap<Int, List<ByteArray>> = TreeMap(),
        var nextSeq: Int = 0,
        var lastSeq: Int? = null,
        var workerStarted: Boolean = false,
        @Volatile var ended: Boolean = false,
        @Volatile var stopped: Boolean = false,
    )

    private val focus = Focus(context)
    private val noteJobs = LinkedBlockingQueue<Job>()
    private val byId = ConcurrentHashMap<String, Job>()
    private val talkById = ConcurrentHashMap<String, Job>()
    @Volatile private var currentNote: Job? = null
    @Volatile var playing: String? = null
        private set
    @Volatile var talkMuted: Boolean = false
        private set

    /** Called with the chat note clip now playing, or null when quiet again. */
    var onPlaying: (String?) -> Unit = {}

    init {
        thread(name = "voice-play", isDaemon = true) {
            while (true) {
                val job = noteJobs.take()
                if (job.stopped || job.cfg == null) {
                    byId.remove(job.id)
                    continue
                }
                currentNote = job
                playing = job.id
                onPlaying(job.id)
                runCatching { decode(job) }.onFailure { Timber.tag(TAG).w(it, "Playback failed") }
                byId.remove(job.id)
                currentNote = null
                if (noteJobs.isEmpty()) {
                    playing = null
                    onPlaying(null)
                }
            }
        }
    }

    /** Mutes or unmutes incoming live talk locally without touching outgoing microphone capture. */
    fun setLocalTalkMuted(muted: Boolean) {
        talkMuted = muted
        if (muted) {
            stopLiveTalk()
        }
    }

    /** Stops only active incoming live talk streams (used by Hear Live Talk toggle). */
    fun stopLiveTalk() {
        talkById.values.forEach { it.stopped = true }
        talkById.clear()
    }

    /**
     * Enqueues a live voice chunk [seq] for clip [id], buffering brief out-of-order
     * relay deliveries before decoding.
     */
    fun talk(id: String, seq: Int, cfg: ByteArray?, frames: List<ByteArray>, done: Boolean) {
        if (talkMuted) return
        val job = talkById.getOrPut(id) { Job(id = id, cfg = cfg) }
        synchronized(job) {
            if (job.stopped) return
            if (cfg != null && job.cfg == null) job.cfg = cfg
            if (done) job.lastSeq = seq
            if (seq >= job.nextSeq) {
                job.reorder[seq] = frames
            }
            if (job.cfg != null) {
                flushOrderedLocked(job)
                if (!job.workerStarted && job.cfg != null) {
                    job.workerStarted = true
                    thread(name = "voice-talk", isDaemon = true) {
                        runCatching { decode(job) }.onFailure { Timber.tag(TAG).w(it, "Talk playback failed") }
                        talkById.remove(job.id, job)
                    }
                }
            }
        }
    }

    private fun flushOrderedLocked(job: Job) {
        while (true) {
            val next = job.reorder.remove(job.nextSeq) ?: break
            job.pieces.put(next)
            if (job.lastSeq == job.nextSeq) {
                job.ended = true
            }
            job.nextSeq++
        }
        // If a relay dropped an intermediate packet while newer ones arrived, advance after small gap.
        val firstKey = job.reorder.firstKeyOrNull()
        if (firstKey != null && firstKey > job.nextSeq && job.reorder.size >= 2) {
            job.nextSeq = firstKey
            flushOrderedLocked(job)
        }
    }

    private fun TreeMap<Int, List<ByteArray>>.firstKeyOrNull(): Int? =
        if (isEmpty()) null else firstKey()

    /** Plays or stops a whole saved voice note from chat. */
    fun play(id: String, cfg: ByteArray, frames: List<ByteArray>) {
        if (playing == id) {
            currentNote?.stopped = true
            return
        }
        val job = Job(id = id, cfg = cfg).apply {
            pieces.put(frames)
            ended = true
        }
        byId[id] = job
        noteJobs.put(job)
    }

    fun stop() {
        noteJobs.clear()
        byId.values.forEach { it.stopped = true }
        byId.clear()
        currentNote?.stopped = true
        stopLiveTalk()
    }

    private fun decode(job: Job) {
        val csd = job.cfg ?: return
        focus.take()
        var codec: MediaCodec? = null
        var track: AudioTrack? = null
        try {
            val format = MediaFormat.createAudioFormat(MIME, RATE, 1).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(csd))
            }
            codec = MediaCodec.createDecoderByType(MIME).apply {
                configure(format, null, null, 0)
                start()
            }
            val minTrackBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minTrackBuf * 2, RATE / 5 * 2))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track.play()

            val info = MediaCodec.BufferInfo()
            var pts = 0L
            val frames = ArrayDeque<ByteArray>()
            var inputDone = false
            var waitedMs = 0L

            while (!job.stopped) {
                if (frames.isEmpty() && !inputDone) {
                    val piece = job.pieces.poll(40, TimeUnit.MILLISECONDS)
                    if (piece != null) {
                        frames.addAll(piece)
                        waitedMs = 0
                    } else {
                        waitedMs += 40
                        synchronized(job) {
                            if (job.reorder.isNotEmpty() && waitedMs >= 240) {
                                val nextAvailable = job.reorder.firstKey()
                                if (nextAvailable > job.nextSeq) {
                                    job.nextSeq = nextAvailable
                                    flushOrderedLocked(job)
                                }
                            }
                        }
                        if ((job.ended && job.pieces.isEmpty()) || waitedMs > 3_500) {
                            inputDone = true
                        }
                    }
                }
                if (frames.isNotEmpty() || inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        if (frames.isEmpty()) {
                            codec.queueInputBuffer(inIndex, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            val f = frames.removeFirst()
                            codec.getInputBuffer(inIndex)!!.apply {
                                clear()
                                put(f)
                            }
                            codec.queueInputBuffer(inIndex, 0, f.size, pts, 0)
                            pts += FRAME_SAMPLES * 1_000_000L / RATE
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex >= 0) {
                    val out = codec.getOutputBuffer(outIndex)!!
                    val pcm = ByteArray(info.size).also {
                        out.position(info.offset)
                        out.get(it)
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (pcm.isNotEmpty() && !job.stopped) {
                        track.write(pcm, 0, pcm.size)
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            runCatching { track?.stop() }
            runCatching { track?.release() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            focus.drop()
        }
    }
}

/**
 * Ducks other audio (the music) while a voice records or plays. Counted, so
 * the music comes back cleanly when the last active voice track finishes.
 */
private class Focus(context: Context) {
    private val am = context.getSystemService(AudioManager::class.java)
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .build()
    private var users = 0

    @Synchronized fun take() {
        if (users++ == 0) am?.requestAudioFocus(request)
    }

    @Synchronized fun drop() {
        if (users == 0) return
        if (--users == 0) am?.abandonAudioFocusRequest(request)
    }
}
