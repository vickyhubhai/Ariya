/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.recognize

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.shazamkit.Shazam
import moe.rukamori.archivetune.shazamkit.ShazamSignatureGenerator
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.sqrt

data class RecognizedSong(
    val title: String,
    val artist: String,
    val album: String? = null,
    val coverUrl: String? = null,
    val shazamUrl: String? = null,
    val foundAt: Long = System.currentTimeMillis(),
)

object Recognizer {
    private const val RATE = 16_000
    private val ASK_AT = intArrayOf(4, 7, 10, 13)

    sealed interface State {
        data object Idle : State
        data class Listening(val level: Float, val seconds: Float) : State
        data class Found(val song: RecognizedSong) : State
        data object NotFound : State
        data class Failed(val reason: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    private val _history = MutableStateFlow<List<RecognizedSong>>(emptyList())
    val history: StateFlow<List<RecognizedSong>> = _history.asStateFlow()
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("ariya_recognized", Context.MODE_PRIVATE)
        prefs = p
        _history.value = runCatching { fromJson(p.getString("history", null)) }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun start(context: Context) {
        init(context)
        if (job?.isActive == true) return
        _state.value = State.Listening(0f, 0f)
        job = scope.launch {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val record = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(min, RATE),
                )
            }.getOrNull()

            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
                record?.release()
                _state.value = State.Failed("Unable to initialize microphone")
                return@launch
            }

            val generator = ShazamSignatureGenerator()
            val buffer = ShortArray(RATE / 10)
            var asked = 0
            var lookup: kotlinx.coroutines.Deferred<RecognizedSong?>? = null

            try {
                record.startRecording()
                var totalSamples = 0L

                while (isActive) {
                    val n = record.read(buffer, 0, buffer.size)
                    if (n < 0) throw java.io.IOException("Microphone reading stopped (error $n)")
                    if (n == 0) continue

                    // Feed samples into signature generator
                    generator.feedPcm16Mono(if (n == buffer.size) buffer else buffer.copyOf(n))
                    totalSamples += n

                    var sum = 0.0
                    for (i in 0 until n) sum += buffer[i] * buffer[i].toDouble()
                    val level = (sqrt(sum / n) / 6000.0).toFloat().coerceIn(0f, 1f)
                    val seconds = totalSamples.toFloat() / RATE
                    _state.value = State.Listening(level, seconds)

                    lookup?.takeIf { it.isCompleted }?.let { done ->
                        val found = runCatching { done.await() }.getOrNull()
                        if (found != null) {
                            rememberSong(found)
                            _state.value = State.Found(found)
                            return@launch
                        }
                        lookup = null
                    }

                    if (lookup == null && asked < ASK_AT.size && seconds >= ASK_AT[asked]) {
                        asked++
                        val sig = generator.nextSignatureOrNull()
                        if (sig != null) {
                            val durationMs = sig.sampleDurationMs
                            lookup = async(Dispatchers.IO) {
                                val result = Shazam.recognize(sig.uri, durationMs).getOrNull()
                                if (result != null) {
                                    RecognizedSong(
                                        title = result.title,
                                        artist = result.artist,
                                        album = result.album,
                                        coverUrl = result.coverArtHqUrl ?: result.coverArtUrl,
                                        shazamUrl = result.shazamUrl,
                                    )
                                } else null
                            }
                        }
                    }

                    if (asked == ASK_AT.size && lookup == null) break
                }

                val last = lookup?.let { runCatching { it.await() }.getOrNull() }
                if (last != null) {
                    rememberSong(last)
                    _state.value = State.Found(last)
                } else {
                    _state.value = State.NotFound
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = State.Failed("Audio capture failed: ${e.message}")
            } finally {
                runCatching { record.stop() }
                record.release()
            }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = State.Idle
    }

    fun reset() {
        if (job?.isActive != true) _state.value = State.Idle
    }

    fun forget(song: RecognizedSong) {
        _history.value = _history.value.filterNot { it.foundAt == song.foundAt }
        save()
    }

    private fun rememberSong(song: RecognizedSong) {
        _history.value = (listOf(song) + _history.value.filterNot { it.title == song.title && it.artist == song.artist }).take(30)
        save()
    }

    private fun save() {
        prefs?.edit()?.putString("history", toJson(_history.value))?.apply()
    }

    private fun toJson(list: List<RecognizedSong>): String = JSONArray().apply {
        list.forEach { s ->
            put(JSONObject().put("title", s.title).put("artist", s.artist).put("album", s.album).put("cover", s.coverUrl).put("url", s.shazamUrl).put("at", s.foundAt))
        }
    }.toString()

    private fun fromJson(text: String?): List<RecognizedSong> {
        val array = JSONArray(text ?: return emptyList())
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            RecognizedSong(
                title = o.optString("title"),
                artist = o.optString("artist"),
                album = o.optString("album").takeIf { it.isNotBlank() && it != "null" },
                coverUrl = o.optString("cover").takeIf { it.isNotBlank() && it != "null" },
                shazamUrl = o.optString("url").takeIf { it.isNotBlank() && it != "null" },
                foundAt = o.optLong("at"),
            )
        }
    }
}
