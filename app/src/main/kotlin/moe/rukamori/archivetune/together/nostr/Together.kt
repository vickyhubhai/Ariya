/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together implementation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.together.nostr

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.media3.common.MediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.PlayerConnection
import timber.log.Timber
import java.util.UUID

/**
 * Listen Together: create or join a room, share its code, and play in step
 * with friends over Nostr relays. The app owns this singleton so the room
 * stays open as you move around the app.
 */
object Together {
    private const val TAG = "AriyaTogether"
    const val KIND = 21420

    val RELAYS = listOf(
        "wss://relay.damus.io",
        "wss://nos.lol",
        "wss://relay.nostr.band",
        "wss://relay.snort.social",
        "wss://nostr.mom",
        "wss://offchain.pub",
        "wss://relay.primal.net",
        "wss://purplepag.es",
    )

    enum class Phase { Connecting, FindingHost, Waiting, Live, LostHost, Ended }

    data class ChatLine(
        val fromId: String,
        val from: String,
        val text: String,
        val at: Long,
        val mine: Boolean,
        val voice: VoiceClip? = null,
    )

    data class VoiceClip(
        val id: String,
        val cfg: ByteArray?,
        val frames: List<ByteArray>,
        val ms: Long,
    ) {
        override fun equals(other: Any?): Boolean = other is VoiceClip && other.id == id
        override fun hashCode(): Int = id.hashCode()
    }

    data class Room(
        val code: RoomCode,
        val hosting: Boolean,
        val phase: Phase,
        val open: Boolean,
        val askToJoin: Boolean = false,
        val speakMode: SpeakMode = SpeakMode.EVERYONE,
        val myId: String = "",
        val members: List<Member>,
        val pending: List<RoomSession.Pending> = emptyList(),
        val hostName: String?,
        val nowPlaying: Track?,
        val playing: Boolean,
        val privateTrack: Boolean,
        val holding: Boolean = false,
        val relays: Int,
        val chat: List<ChatLine>,
        val endedReason: String? = null,
        val talking: Set<String> = emptySet(),
    ) {
        val following: Boolean get() = !hosting && phase != Phase.Ended
        val me: Member? get() = members.firstOrNull { it.id == myId }
        val localCanSpeak: Boolean
            get() = phase == Phase.Live && (
                hosting || (
                    me?.hostMuted != true && when (speakMode) {
                        SpeakMode.HOST_ONLY -> false
                        SpeakMode.EVERYONE -> true
                        SpeakMode.APPROVED_ONLY -> me?.canSpeak == true
                    }
                    )
                )
        val localHostMuted: Boolean get() = !hosting && me?.hostMuted == true
        val localSpeakRequested: Boolean get() = !hosting && speakMode == SpeakMode.APPROVED_ONLY && me?.speakRequested == true && !localCanSpeak
    }

    sealed interface Control {
        data object Play : Control
        data object Pause : Control
        data object PlayPause : Control
        data object Next : Control
        data object Previous : Control
        data class Seek(val positionMs: Long) : Control
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var app: Context? = null
    private var prefs: SharedPreferences? = null
    private var player: ConnectionPlayer? = null
    private var session: RoomSession? = null
    private var sessionJob: Job? = null
    private var voicePlayer: VoicePlayer? = null
    private var recorder: VoiceRecorder? = null
    private var call: VoiceRecorder? = null

    private val _room = MutableStateFlow<Room?>(null)
    val room: StateFlow<Room?> = _room.asStateFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val notices: Flow<String> = _notices.asSharedFlow()

    private val _talkMuted = MutableStateFlow(false)
    val talkMuted: StateFlow<Boolean> = _talkMuted.asStateFlow()

    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording.asStateFlow()

    private val _playingClip = MutableStateFlow<String?>(null)
    val playingClip: StateFlow<String?> = _playingClip.asStateFlow()

    private val _inCall = MutableStateFlow(false)
    val inCall: StateFlow<Boolean> = _inCall.asStateFlow()

    private val _callMuted = MutableStateFlow(false)
    val callMuted: StateFlow<Boolean> = _callMuted.asStateFlow()

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private val _picksPlayNow = MutableStateFlow(false)
    val picksPlayNow: StateFlow<Boolean> = _picksPlayNow.asStateFlow()

    val savedName: String
        get() = prefs?.getString("name", null).orEmpty()

    fun init(context: Context) {
        if (prefs != null) return
        val appCtx = context.applicationContext
        app = appCtx
        prefs = appCtx.getSharedPreferences("together", Context.MODE_PRIVATE).also { p ->
            _picksPlayNow.value = p.getBoolean("picks_play_now", false)
            _talkMuted.value = p.getBoolean("talk_muted", false)
        }
        voicePlayer = VoicePlayer(appCtx).apply {
            setLocalTalkMuted(_talkMuted.value)
            onPlaying = { _playingClip.value = it }
        }
    }

    fun attach(connection: PlayerConnection) {
        if (player != null) {
            player?.release()
        }
        player = ConnectionPlayer(connection)
    }

    fun detach() {
        player?.release()
        player = null
        leave()
    }

    fun create(name: String, allowGuestsControl: Boolean = true): RoomCode? {
        val p = player ?: run {
            _notices.tryEmit("Player isn't ready yet")
            return null
        }
        val clean = name.trim().ifBlank { Build.MODEL ?: "Host" }
        prefs?.edit()?.putString("name", clean)?.apply()
        closeCurrent()

        val code = RoomCode.generate()
        val pool = RelayPool(RELAYS, RelayPool.roomFilter(code.tag))
        val open = prefs?.getBoolean("open", allowGuestsControl) ?: allowGuestsControl
        val ask = prefs?.getBoolean("ask", false) ?: false
        val speakMode = SpeakMode.parse(prefs?.getString("speak_mode", SpeakMode.EVERYONE.name))
        val newSession = RoomSession(
            code = code,
            hosting = true,
            myName = clean,
            player = p,
            transport = pool,
            talkSink = sink,
        )
        session = newSession
        observeSession(newSession)
        newSession.startHost(allowGuestsControl = open, requireApproval = ask, initialSpeakMode = speakMode)
        Timber.tag(TAG).i("Created Ariya Together room ${code.pretty}")
        return code
    }

    fun join(code: RoomCode, name: String): Boolean {
        val p = player ?: run {
            _notices.tryEmit("Player isn't ready yet")
            return false
        }
        val clean = name.trim().ifBlank { Build.MODEL ?: "Guest" }
        prefs?.edit()?.putString("name", clean)?.apply()
        closeCurrent()

        val pool = RelayPool(RELAYS, RelayPool.roomFilter(code.tag))
        val newSession = RoomSession(
            code = code,
            hosting = false,
            myName = clean,
            player = p,
            transport = pool,
            talkSink = sink,
        )
        session = newSession
        observeSession(newSession)
        newSession.startGuest()
        Timber.tag(TAG).i("Joining Ariya Together room ${code.pretty}")
        return true
    }

    fun leave() {
        endCall()
        stopVoice()
        voicePlayer?.stop()
        session?.leave()
        sessionJob?.cancel()
        sessionJob = null
        session = null
        _room.value = null
    }

    fun setOpen(open: Boolean) {
        prefs?.edit()?.putBoolean("open", open)?.apply()
        session?.setOpen(open)
    }

    fun setAskToJoin(ask: Boolean) {
        prefs?.edit()?.putBoolean("ask", ask)?.apply()
        session?.setAskToJoin(ask)
    }

    fun setSpeakMode(mode: SpeakMode) {
        prefs?.edit()?.putString("speak_mode", mode.name)?.apply()
        session?.setSpeakMode(mode)
    }

    fun approveSpeaker(guestId: String) {
        session?.approveSpeaker(guestId)
    }

    fun rejectSpeaker(guestId: String) {
        session?.rejectSpeaker(guestId)
    }

    fun revokeSpeaker(guestId: String) {
        session?.revokeSpeaker(guestId)
    }

    fun setGuestMuted(guestId: String, muted: Boolean) {
        session?.setGuestMuted(guestId, muted)
    }

    fun requestToSpeak() {
        session?.requestToSpeak()
    }

    fun cancelSpeakRequest() {
        session?.cancelSpeakRequest()
    }

    fun approve(guestId: String) {
        session?.approve(guestId)
    }

    fun reject(guestId: String) {
        session?.reject(guestId)
    }

    fun remove(guestId: String) {
        session?.remove(guestId)
    }

    fun setPicksPlayNow(now: Boolean) {
        _picksPlayNow.value = now
        prefs?.edit()?.putBoolean("picks_play_now", now)?.apply()
    }

    fun setTalkMuted(muted: Boolean) {
        _talkMuted.value = muted
        prefs?.edit()?.putBoolean("talk_muted", muted)?.apply()
        // Only mutes incoming live audio locally; outgoing mic & host broadcast stay untouched.
        voicePlayer?.setLocalTalkMuted(muted)
    }

    fun say(text: String) {
        session?.say(text)
    }

    fun suggest(song: Song): Boolean = suggestTrack(Track.of(song))
    fun suggest(metadata: MediaMetadata): Boolean = suggestTrack(Track.of(metadata))
    fun suggest(item: MediaItem): Boolean = suggestTrack(Track.of(item))

    private fun suggestTrack(track: Track?): Boolean {
        val r = _room.value ?: return false
        val s = session ?: return false
        if (r.hosting || r.phase == Phase.Ended) return false
        if (track == null) {
            _notices.tryEmit("Local files can't be added in a room")
            return true
        }
        s.suggest(track, now = _picksPlayNow.value)
        return true
    }

    fun intercept(control: Control): Boolean {
        val r = _room.value ?: return false
        val s = session ?: return false
        if (r.hosting || r.phase == Phase.Ended) return false
        return s.intercept(control)
    }

    fun startVoice(live: Boolean): Boolean {
        val ctx = app ?: return false
        val s = session ?: return false
        if (_room.value?.phase != Phase.Live) return false
        if (live && !s.localCanSpeak()) {
            _notices.tryEmit(
                when {
                    _room.value?.localHostMuted == true -> "The host muted your microphone"
                    _room.value?.speakMode == SpeakMode.HOST_ONLY -> "Only the host can speak right now"
                    else -> "Request permission from the host to speak"
                },
            )
            return false
        }
        if (recorder != null) return false
        val clipId = UUID.randomUUID().toString()
        var clipSeq = 0
        val maxMs = if (live) 30_000L else 15_000L
        val rec = VoiceRecorder(
            context = ctx,
            maxMs = maxMs,
            gate = false,
            duck = true,
            onError = { err ->
                _notices.tryEmit(err)
                _recording.value = false
            },
            onPiece = { cfg, frames, msSoFar, last ->
                s.sendVoice(clipId, clipSeq++, cfg, frames, msSoFar, last, live = live)
                if (last) _recording.value = false
            },
        )
        if (!rec.start()) return false
        recorder = rec
        _recording.value = true
        return true
    }

    fun stopVoice() {
        recorder?.stop()
        recorder = null
        _recording.value = false
    }

    fun startCall(): Boolean {
        val ctx = app ?: return false
        val s = session ?: return false
        if (_room.value?.phase != Phase.Live) {
            _notices.tryEmit("Room isn't live yet")
            return false
        }
        if (!s.localCanSpeak()) {
            _notices.tryEmit(
                when {
                    _room.value?.localHostMuted == true -> "The host muted your microphone"
                    _room.value?.speakMode == SpeakMode.HOST_ONLY -> "Only the host can speak right now"
                    else -> "Request permission from the host to speak"
                },
            )
            return false
        }
        if (call != null) return true
        val spurtLock = Any()
        var clipId = UUID.randomUUID().toString()
        var clipSeq = 0
        val rec = VoiceRecorder(
            context = ctx,
            maxMs = Long.MAX_VALUE,
            gate = true,
            duck = false,
            onSpeaking = { speakingNow ->
                _speaking.value = speakingNow
                if (!speakingNow) {
                    synchronized(spurtLock) {
                        clipId = UUID.randomUUID().toString()
                        clipSeq = 0
                    }
                }
            },
            onError = { err ->
                _notices.tryEmit(err)
                endCall()
            },
            onPiece = { cfg, frames, msSoFar, last ->
                val (idForPiece, seqForPiece) = synchronized(spurtLock) {
                    clipId to clipSeq++
                }
                s.sendVoice(idForPiece, seqForPiece, cfg, frames, msSoFar, last, live = true)
            },
        ).apply { muted = _callMuted.value }
        if (!rec.start()) return false
        call = rec
        _inCall.value = true
        s.setLocalMicMuted(_callMuted.value)
        return true
    }

    fun setCallMuted(muted: Boolean) {
        _callMuted.value = muted
        call?.muted = muted
        if (muted) _speaking.value = false
        session?.setLocalMicMuted(muted)
    }

    fun endCall() {
        call?.stop()
        call = null
        _inCall.value = false
        _callMuted.value = false
        _speaking.value = false
        session?.setLocalMicMuted(false)
    }

    fun playClip(clip: VoiceClip) {
        val cfg = clip.cfg ?: return
        if (clip.frames.isEmpty()) return
        voicePlayer?.play(clip.id, cfg, clip.frames)
    }

    private fun closeCurrent() {
        endCall()
        stopVoice()
        voicePlayer?.stop()
        session?.leave()
        sessionJob?.cancel()
        sessionJob = null
        session = null
    }

    private fun observeSession(s: RoomSession) {
        sessionJob?.cancel()
        sessionJob = scope.launch {
            launch {
                combine(s.snapshot, s.chat, s.talking) { snap, chat, talk ->
                    Room(
                        code = s.code,
                        hosting = s.hosting,
                        phase = snap.phase,
                        open = snap.open,
                        askToJoin = snap.askToJoin,
                        speakMode = snap.speakMode,
                        myId = snap.myId,
                        members = snap.members,
                        pending = snap.pending,
                        hostName = snap.hostName,
                        nowPlaying = snap.nowPlaying,
                        playing = snap.playing,
                        privateTrack = snap.privateTrack,
                        holding = snap.holding,
                        relays = snap.relays,
                        chat = chat,
                        endedReason = snap.endedReason,
                        talking = talk,
                    )
                }.collect { roomSnapshot ->
                    _room.value = roomSnapshot
                    // Enforce permission changes / host mute immediately on outgoing audio capture.
                    if (!s.hosting && roomSnapshot.phase == Phase.Live && !roomSnapshot.localCanSpeak) {
                        if (_inCall.value || _recording.value) {
                            endCall()
                            stopVoice()
                            _notices.tryEmit(
                                when {
                                    roomSnapshot.localHostMuted -> "The host muted your microphone"
                                    roomSnapshot.speakMode == SpeakMode.HOST_ONLY -> "Only the host can speak now"
                                    else -> "Speaking permission was removed"
                                },
                            )
                        }
                    }
                }
            }
            launch {
                s.notices.collect { _notices.tryEmit(it) }
            }
        }
    }

    private val sink = object : TalkSink {
        override fun talk(from: String, clipId: String, seq: Int, cfg: ByteArray?, frames: List<ByteArray>, last: Boolean) {
            if (_talkMuted.value) return
            voicePlayer?.talk(clipId, seq, cfg, frames, last)
        }

        override fun note(
            from: String,
            fromName: String,
            clipId: String,
            cfg: ByteArray,
            frames: List<ByteArray>,
            ms: Long,
            whenMs: Long,
        ) {
            // Saved in RoomSession.chat already
        }
    }
}
