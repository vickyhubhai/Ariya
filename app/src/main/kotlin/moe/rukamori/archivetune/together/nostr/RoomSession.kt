/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together implementation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.together.nostr

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.playback.queues.ListQueue
import timber.log.Timber
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * The part of the player the room needs. Split from [PlayerConnection] so
 * tests can drive [RoomSession] with a fake player on the JVM.
 */
interface RoomPlayer {
    val currentTrack: Track?
    val upcomingTracks: List<Track>
    val isPlaying: Boolean
    val positionMs: Long
    suspend fun playTrack(track: Track, positionMs: Long = 0L)
    suspend fun playNow()
    suspend fun pauseNow()
    suspend fun seekTo(positionMs: Long)
    suspend fun setRate(rate: Float)
    suspend fun addToQueue(track: Track)
    suspend fun replaceUpcoming(tracks: List<Track>)
    val songChanges: Flow<Track?>
    val isPlayingChanges: Flow<Boolean>
    val queueChanges: Flow<List<Track>>
    val seeks: Flow<Long>
    val playbackErrors: Flow<String>
}

class ConnectionPlayer(
    private val connection: PlayerConnection,
) : RoomPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _songChanges = MutableSharedFlow<Track?>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _isPlayingChanges = MutableSharedFlow<Boolean>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _queueChanges = MutableSharedFlow<List<Track>>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _seeks = MutableSharedFlow<Long>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    private val _playbackErrors = MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _songChanges.tryEmit(mediaItem?.let(Track::of))
            _queueChanges.tryEmit(readUpcomingOnMain())
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlayingChanges.tryEmit(connection.player.playWhenReady && connection.player.playbackState != Player.STATE_ENDED)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            _isPlayingChanges.tryEmit(playWhenReady && connection.player.playbackState != Player.STATE_ENDED)
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            _queueChanges.tryEmit(readUpcomingOnMain())
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                _seeks.tryEmit(newPosition.positionMs.coerceAtLeast(0L))
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _playbackErrors.tryEmit(currentTrack?.title ?: error.localizedMessage ?: "Playback failed")
        }
    }

    init {
        scope.launch {
            connection.player.addListener(listener)
        }
    }

    fun release() {
        // Remove on the player thread before the scope dies; launching the removal would be
        // cancelled with the scope and leave the listener attached to a reused player.
        runCatching { onMain { connection.player.removeListener(listener) } }
        scope.cancel()
    }

    private inline fun <T> onMain(crossinline block: () -> T): T =
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            block()
        } else {
            runBlocking(Dispatchers.Main.immediate) { block() }
        }

    private fun readUpcomingOnMain(): List<Track> {
        val windows = connection.queueWindows.value
        val curIndex = connection.currentWindowIndex.value
        if (windows.isEmpty()) return emptyList()
        return windows.drop((curIndex + 1).coerceAtLeast(0)).mapNotNull { w -> Track.of(w.mediaItem) }
    }

    override val currentTrack: Track?
        get() = connection.mediaMetadata.value?.let(Track::of)
            ?: onMain { connection.player.currentMediaItem?.let(Track::of) }

    override val upcomingTracks: List<Track>
        get() = onMain { readUpcomingOnMain() }

    override val isPlaying: Boolean
        get() = onMain { connection.player.playWhenReady && connection.player.playbackState != Player.STATE_ENDED }

    override val positionMs: Long
        get() = onMain { connection.player.currentPosition.coerceAtLeast(0L) }

    override suspend fun playTrack(track: Track, positionMs: Long) {
        withContext(Dispatchers.Main.immediate) {
            val player = connection.player
            val currentId = player.currentMediaItem?.mediaId
            if (currentId == track.id) {
                player.seekTo(positionMs.coerceAtLeast(0L))
                player.prepare()
                player.playWhenReady = true
            } else {
                connection.service.playQueue(
                    ListQueue(
                        title = null,
                        items = listOf(track.toMediaItem()),
                        startIndex = 0,
                        position = positionMs.coerceAtLeast(0L),
                    ),
                )
            }
        }
    }

    override suspend fun playNow() {
        withContext(Dispatchers.Main.immediate) {
            val player = connection.player
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.playWhenReady = true
        }
    }

    override suspend fun pauseNow() {
        withContext(Dispatchers.Main.immediate) {
            connection.player.playWhenReady = false
        }
    }

    override suspend fun seekTo(positionMs: Long) {
        withContext(Dispatchers.Main.immediate) {
            connection.player.seekTo(positionMs.coerceAtLeast(0L))
        }
    }

    override suspend fun setRate(rate: Float) {
        withContext(Dispatchers.Main.immediate) {
            connection.player.setPlaybackSpeed(rate.coerceIn(0.5f, 2.0f))
        }
    }

    override suspend fun addToQueue(track: Track) {
        withContext(Dispatchers.Main.immediate) {
            connection.service.addToQueue(listOf(track.toMediaItem()))
        }
    }

    override suspend fun replaceUpcoming(tracks: List<Track>) {
        withContext(Dispatchers.Main.immediate) {
            val player = connection.player
            if (player.shuffleModeEnabled) player.shuffleModeEnabled = false
            val cur = player.currentMediaItemIndex
            if (cur >= 0) {
                val count = player.mediaItemCount
                if (cur + 1 < count) {
                    player.removeMediaItems(cur + 1, count)
                }
                if (tracks.isNotEmpty()) {
                    player.addMediaItems(tracks.map { it.toMediaItem() })
                }
            }
        }
    }

    override val songChanges: Flow<Track?> = _songChanges.asSharedFlow()
    override val isPlayingChanges: Flow<Boolean> = _isPlayingChanges.asSharedFlow()
    override val queueChanges: Flow<List<Track>> = _queueChanges.asSharedFlow()
    override val seeks: Flow<Long> = _seeks.asSharedFlow()
    override val playbackErrors: Flow<String> = _playbackErrors.asSharedFlow()
}

/** What the session needs from a relay pool; [Nostr] uses this in production, tests use an in-memory one. */
// Uses RoomTransport from Nostr.kt

private const val TAG = "RoomSession"

/** Behind or ahead by less than this, we adjust playback speed slightly instead of seeking. */
internal const val DRIFT_MS = 400L

/** Close enough to be considered in step; drop back to 1.0x. */
internal const val IN_STEP_MS = 25L

private const val BIG_DRIFT_MS = 1_500L

/** How often the host shares its state while playing, even if nothing changed. */
private const val TICK_MS = 5_000L

/** Guests say "I'm still here" on this rhythm. */
private const val HEARTBEAT_MS = 20_000L

/** A guest is dropped from the list if we haven't heard from it in this long. */
private const val MEMBER_STALE_MS = 60_000L

/** Host silent for this long -> warn the user, keep listening for it to come back. */
private const val HOST_LOST_MS = 18_000L
private const val QUEUE_CAP = 50
private const val VOICE_CAP = 40
private const val CHAT_CAP = 200
private const val MAX_PAST_SKEW_S = 300L
private const val MAX_FUTURE_SKEW_S = 900L

/**
 * How far ahead of the target position a guest lands when it has to seek,
 * to cover what the player loses pausing to fetch the new position.
 */
private const val SEEK_AHEAD_MS = 350L

/** Where incoming voice ends up: live talk to play now, or a note for the chat. */
interface TalkSink {
    /** A piece [seq] of live talk from [from]. [cfg] carries AAC CSD-0 when available. */
    fun talk(from: String, clipId: String, seq: Int, cfg: ByteArray?, frames: List<ByteArray>, last: Boolean)

    /** A finished voice note from [from], to keep in the chat. */
    fun note(from: String, fromName: String, clipId: String, cfg: ByteArray, frames: List<ByteArray>, ms: Long, whenMs: Long)
}

/**
 * One Listen Together session — either the host or a guest.
 *
 * The host runs on one player and publishes [Msg.State] to Nostr every time
 * playback changes (and every few seconds while playing). Guests estimate the
 * host clock once with Ping/Pong, then compare their own position to where the
 * host should be right now and either gently nudge playback speed (<= 1.5s out)
 * or seek (> 1.5s out).
 *
 * A room's [code] opens only the lobby: knocking ([Msg.Hello]) and being told
 * to wait ([Msg.Pending]) or turned away ([Msg.Deny]). Everything else — state,
 * chat, requests — goes under a random [RoomKey] that the host makes and wraps
 * for each guest when it lets them in ([Msg.Admit]). Kick someone and the host
 * rotates that key for everyone else, so the person removed sees nothing further.
 *
 * Nothing talks to the UI directly: state is exposed through [snapshot], chat
 * through [chat], and one-off events ("Sarah joined") through [notices].
 */
class RoomSession(
    val code: RoomCode,
    val hosting: Boolean,
    val myName: String,
    private val player: RoomPlayer,
    private val transport: RoomTransport,
    private val talkSink: TalkSink? = null,
    private val now: () -> Long = System::currentTimeMillis,
    private val nowS: () -> Long = { now() / 1000 },
    private val keyPair: Pair<ByteArray, ByteArray> = Schnorr.generateKeyPair(),
) {
    private val priv = keyPair.first
    val myId: String = keyPair.second.toHex()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val seen = ConcurrentHashMap.newKeySet<String>()
    private val seq = AtomicLong(0)

    /** A guest waiting at the door for the host to approve. */
    data class Pending(val id: String, val name: String)

    data class Snapshot(
        val phase: Together.Phase = Together.Phase.Connecting,
        val open: Boolean = false,
        val askToJoin: Boolean = false,
        val speakMode: SpeakMode = SpeakMode.EVERYONE,
        val myId: String = "",
        val members: List<Member> = emptyList(),
        val pending: List<Pending> = emptyList(),
        val hostName: String? = null,
        val nowPlaying: Track? = null,
        val playing: Boolean = false,
        val privateTrack: Boolean = false,
        /** Everyone is paused because someone in the room hit a dead end (e.g. a song their region blocks). */
        val holding: Boolean = false,
        val relays: Int = 0,
        val endedReason: String? = null,
    )

    private val _snapshot = MutableStateFlow(Snapshot(myId = myId))
    val snapshot: StateFlow<Snapshot> = _snapshot.asStateFlow()

    private val _chat = MutableStateFlow<List<Together.ChatLine>>(emptyList())
    val chat: StateFlow<List<Together.ChatLine>> = _chat.asStateFlow()

    /** IDs of members whose live talk is arriving right now. */
    private val _talking = MutableStateFlow<Set<String>>(emptySet())
    val talking: StateFlow<Set<String>> = _talking.asStateFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val notices: Flow<String> = _notices.asSharedFlow()

    private val sessionStartedAtS = nowS()

    // Host state
    private data class Guest(
        val id: String,
        val name: String,
        var lastSeenMs: Long,
        var blockedOn: String? = null,
        var approvedSpeaker: Boolean = false,
        var muted: Boolean = false,
        var hostMuted: Boolean = false,
        var speakRequested: Boolean = false,
    )

    private val guests = ConcurrentHashMap<String, Guest>()
    private val waiting = ConcurrentHashMap<String, Pending>()
    private val removed = ConcurrentHashMap.newKeySet<String>()

    /** Holds a live note or spurt in flight. */
    private class IncomingVoice(
        val from: String,
        val fromName: String,
        val live: Boolean,
        @Volatile var cfg: ByteArray?,
        val pieces: MutableMap<Int, List<ByteArray>> = mutableMapOf(),
        var lastSeq: Int? = null,
        var ms: Long = 0,
        @Volatile var updatedAt: Long = System.currentTimeMillis(),
    )

    private val voices = ConcurrentHashMap<String, IncomingVoice>()
    private var open = false
    private var askToJoin = false
    private var speakMode = SpeakMode.EVERYONE
    private var hostSelfMuted = false
    private var roomKey: RoomKey? = if (hosting) RoomKey.random(code.tag) else null
    private var keyEpoch = 0
    private var lastStateSentAt = 0L

    /** Songs guests put on; removed as they move past the queue, so we know who to credit when one starts. */
    private val suggestedBy = mutableListOf<Pair<String, String>>()
    private var lastCredited: String? = null

    // Guest state
    private var hostId: String? = null
    private var hostPub: ByteArray? = null
    private var hostName: String? = null
    private var hostSeq = -1L
    private var offsetMs = 0L
    private var offsetSet = false
    private var lastPingSentAt = 0L
    private var lastHostMsgAt = 0L
    private var lastState: Msg.State? = null
    private var lastFollowedId: String? = null
    private val followMutex = Mutex()
    private var nudged = false
    private var lastSeekAt = 0L

    /** The track we already told the host we couldn't play, so we don't repeat it every few seconds. */
    private var blockedSentFor: String? = null

    /** The host says the room is on pause while someone is stuck; clear once playback resumes. */
    private var holdFor: String? = null
    private var lastRate: Float = 1f

    /** Events arriving out of order around a knock or a key change sit here until the room key catches up. */
    private val stashed = mutableListOf<Pair<NostrEvent, Int>>()
    private var lastFollow: Job? = null

    fun startHost(
        allowGuestsControl: Boolean,
        requireApproval: Boolean = false,
        initialSpeakMode: SpeakMode = SpeakMode.EVERYONE,
    ) {
        open = allowGuestsControl
        askToJoin = requireApproval
        speakMode = initialSpeakMode
        _snapshot.value = Snapshot(
            phase = Together.Phase.Live,
            open = open,
            askToJoin = askToJoin,
            speakMode = speakMode,
            myId = myId,
            members = buildMembers(),
            hostName = myName,
            nowPlaying = player.currentTrack,
            playing = player.isPlaying,
            privateTrack = player.currentTrack == null && (player.isPlaying || player.positionMs > 0),
        )
        startCommon()
        watchHostPlayer()
        send(Msg.Here(myName))
        scope.launch {
            while (isActive) {
                delay(TICK_MS)
                dropStaleMembers()
                sweepStaleVoices()
                if (player.isPlaying || now() - lastStateSentAt > 15_000) pushState()
            }
        }
    }

    fun startGuest() {
        _snapshot.value = Snapshot(phase = Together.Phase.FindingHost, myId = myId)
        startCommon()
        watchGuestPlayer()
        scope.launch {
            send(Msg.Hello(myName))
            delay(2_000)
            if (hostId == null) send(Msg.Hello(myName))
            while (isActive) {
                delay(HEARTBEAT_MS)
                sweepStaleVoices()
                val phase = _snapshot.value.phase
                if (phase == Together.Phase.Waiting || phase == Together.Phase.FindingHost) send(Msg.Hello(myName))
                else if (phase != Together.Phase.Ended) send(Msg.Here(myName))
                if (hostId != null && now() - lastHostMsgAt > HOST_LOST_MS && phase == Together.Phase.Live) {
                    update { it.copy(phase = Together.Phase.LostHost) }
                }
            }
        }
        scope.launch {
            delay(15_000)
            if (hostId == null && _snapshot.value.phase != Together.Phase.Ended) {
                end("No room with that code right now")
            }
        }
    }

    fun setOpen(allow: Boolean) {
        if (!hosting) return
        open = allow
        update { it.copy(open = allow) }
        pushState()
    }

    fun setAskToJoin(ask: Boolean) {
        if (!hosting) return
        askToJoin = ask
        update { it.copy(askToJoin = ask) }
    }

    fun setSpeakMode(mode: SpeakMode) {
        if (!hosting) return
        speakMode = mode
        if (mode != SpeakMode.APPROVED_ONLY) {
            guests.values.forEach { it.speakRequested = false }
        }
        update { it.copy(speakMode = mode, members = buildMembers()) }
        pushState()
    }

    fun approveSpeaker(guestId: String) {
        if (!hosting) return
        val g = guests[guestId] ?: return
        g.approvedSpeaker = true
        g.speakRequested = false
        g.hostMuted = false
        updateMembers()
        pushState()
        _notices.tryEmit("${g.name} can now speak")
    }

    fun rejectSpeaker(guestId: String) {
        if (!hosting) return
        val g = guests[guestId] ?: return
        g.speakRequested = false
        updateMembers()
        pushState()
    }

    fun revokeSpeaker(guestId: String) {
        if (!hosting) return
        val g = guests[guestId] ?: return
        g.approvedSpeaker = false
        g.speakRequested = false
        updateMembers()
        pushState()
        _notices.tryEmit("${g.name} is now listening only")
    }

    fun setGuestMuted(guestId: String, muted: Boolean) {
        if (!hosting || guestId == myId) return
        val g = guests[guestId] ?: return
        g.hostMuted = muted
        updateMembers()
        pushState()
        _notices.tryEmit(if (muted) "Muted ${g.name}" else "Unmuted ${g.name}")
    }

    fun setLocalMicMuted(muted: Boolean) {
        if (hosting) {
            if (hostSelfMuted != muted) {
                hostSelfMuted = muted
                updateMembers()
                pushState()
            }
        } else if (roomKey != null) {
            send(Msg.Ask("mic_mute", pos = if (muted) 1L else 0L))
        }
    }

    fun requestToSpeak() {
        if (hosting || roomKey == null) return
        if (localCanSpeak()) return
        send(Msg.Ask("speak_request"))
        _notices.tryEmit("Speaking request sent to ${hostName ?: "the host"}")
    }

    fun cancelSpeakRequest() {
        if (hosting || roomKey == null) return
        send(Msg.Ask("speak_cancel"))
    }

    fun localCanSpeak(): Boolean {
        val snap = _snapshot.value
        if (snap.phase != Together.Phase.Live) return false
        if (hosting) return true
        val me = snap.members.firstOrNull { it.id == myId }
        val allowedByMode = when (snap.speakMode) {
            SpeakMode.HOST_ONLY -> false
            SpeakMode.EVERYONE -> true
            SpeakMode.APPROVED_ONLY -> me?.canSpeak == true
        }
        return allowedByMode && me?.hostMuted != true
    }

    private fun isAllowedToSpeak(senderId: String): Boolean {
        if (senderId == myId) return localCanSpeak()
        val snap = _snapshot.value
        if (hosting) {
            val g = guests[senderId] ?: return false
            if (g.hostMuted) return false
            return when (speakMode) {
                SpeakMode.HOST_ONLY -> false
                SpeakMode.EVERYONE -> true
                SpeakMode.APPROVED_ONLY -> g.approvedSpeaker
            }
        }
        if (senderId == hostId) return true
        if (snap.speakMode == SpeakMode.HOST_ONLY) return false
        val m = snap.members.firstOrNull { it.id == senderId } ?: return false
        if (m.hostMuted) return false
        return when (snap.speakMode) {
            SpeakMode.HOST_ONLY -> false
            SpeakMode.EVERYONE -> true
            SpeakMode.APPROVED_ONLY -> m.canSpeak
        }
    }

    /** Host only: let a knocking guest into the room and hand them the room key. */
    fun approve(guestId: String) {
        if (!hosting) return
        val p = waiting.remove(guestId) ?: return
        removed.remove(guestId)
        admit(p.id, p.name)
    }

    fun reject(guestId: String) {
        if (!hosting) return
        waiting.remove(guestId) ?: return
        send(Msg.Deny(guestId, removed = false, host = myName))
        updateMembers()
    }

    /** Host only: drop [guestId] and deal a fresh key to everyone else so [guestId] can read no more. */
    fun remove(guestId: String) {
        if (!hosting || guestId == myId) return
        val gone = guests.remove(guestId) ?: return
        removed.add(guestId)
        waiting.remove(guestId)
        send(Msg.Deny(guestId, removed = true, host = myName))
        rotateKey()
        updateMembers()
        pushState()
        _notices.tryEmit("${gone.name} removed")
    }

    fun say(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!hosting && roomKey == null) return
        send(Msg.Chat(clean))
        appendChat(Together.ChatLine(myId, myName, clean, now(), mine = true))
    }

    /** Sends one piece of a voice clip (live talk or a note) into the room. */
    fun sendVoice(id: String, seq: Int, cfg: ByteArray?, frames: List<ByteArray>, ms: Long, last: Boolean, live: Boolean) {
        if (!hosting && roomKey == null) return
        if (live && !localCanSpeak()) return
        val packed = Base64.getEncoder().encodeToString(VoiceFrames.pack(frames))
        val cfgStr = cfg?.let { Base64.getEncoder().encodeToString(it) }
        send(Msg.Voice(id = id, seq = seq, data = packed, last = last, live = live, cfg = cfgStr, ms = ms))
        if (!live && last) {
            appendChat(
                Together.ChatLine(
                    fromId = myId,
                    from = myName,
                    text = "",
                    at = now(),
                    mine = true,
                    voice = Together.VoiceClip(id, cfg, frames, ms),
                ),
            )
        }
    }

    fun suggest(track: Track, now: Boolean = false) {
        if (hosting) {
            scope.launch { player.addToQueue(track) }
            return
        }
        send(Msg.Ask(if (now) "play" else "add", track = track))
        _notices.tryEmit(if (now) "Putting ${track.title} on…" else "Added ${track.title} to the room queue")
    }

    /**
     * Called when the user taps play/pause/next/prev/seek in the UI.
     * Host runs locally; guests either forward to host (if open) or ask the host.
     */
    fun intercept(control: Together.Control): Boolean {
        if (hosting) return false
        if (!_snapshot.value.open) {
            _notices.tryEmit("Playback is controlled by ${hostName ?: "the host"}")
            return true
        }
        when (control) {
            Together.Control.Play -> send(Msg.Ask("play"))
            Together.Control.Pause -> send(Msg.Ask("pause"))
            Together.Control.PlayPause -> send(Msg.Ask(if (player.isPlaying) "pause" else "play"))
            Together.Control.Next -> send(Msg.Ask("next"))
            Together.Control.Previous -> send(Msg.Ask("previous"))
            is Together.Control.Seek -> send(Msg.Ask("seek", control.positionMs))
        }
        return true
    }

    fun leave() {
        val ending = hosting
        runCatching {
            send(if (ending) Msg.End else Msg.Bye)
        }
        scope.launch {
            runCatching { player.setRate(1f) }
            delay(150)
            closeSession(if (ending) "You ended the room" else "You left the room")
        }
    }

    private fun startCommon() {
        transport.start()
        scope.launch {
            transport.connected.collect { n -> update { it.copy(relays = n) } }
        }
        scope.launch {
            transport.events.collect { onEvent(it) }
        }
    }

    private fun watchHostPlayer() {
        scope.launch {
            player.songChanges.collect {
                holdFor = null
                guests.values.forEach { g -> g.blockedOn = null }
                update { s ->
                    s.copy(
                        nowPlaying = it,
                        privateTrack = it == null && (player.isPlaying || player.positionMs > 0),
                        holding = false,
                    )
                }
                pushState()
                creditSuggestion(it)
            }
        }
        scope.launch {
            player.isPlayingChanges.collect {
                if (holdFor == null && it) guests.values.forEach { g -> g.blockedOn = null }
                update { s -> s.copy(playing = it, holding = if (it) false else holdFor != null) }
                pushState()
            }
        }
        scope.launch { player.queueChanges.collect { pushState() } }
        scope.launch { player.seeks.collect { pushState() } }
    }

    /** A guest notices its player couldn't play the room's current song and tells the host. */
    private fun watchGuestPlayer() {
        scope.launch {
            player.playbackErrors.collect { failedTitle ->
                val cur = lastState?.track
                val curId = cur?.id ?: return@collect
                if (curId == blockedSentFor) return@collect
                blockedSentFor = curId
                send(Msg.Ask("blocked", track = cur))
                _notices.tryEmit("Couldn't play ${failedTitle.ifBlank { cur.title }} — letting the room know")
            }
        }
    }

    private fun pushState() {
        if (!hosting || _snapshot.value.phase == Together.Phase.Ended) return
        val cur = player.currentTrack
        val playing = player.isPlaying
        val pos = player.positionMs
        val privateTrack = cur == null && (playing || pos > 0)
        val next = player.upcomingTracks.take(QUEUE_CAP)
        val allMembers = buildMembers()
        val state = Msg.State(
            seq = seq.incrementAndGet(),
            host = myName,
            track = cur,
            private = privateTrack,
            playing = playing,
            pos = pos,
            at = now(),
            next = next,
            members = allMembers,
            open = open,
            speakMode = speakMode.name,
        )
        lastStateSentAt = now()
        send(state)
        update { s ->
            s.copy(
                nowPlaying = cur,
                playing = playing,
                privateTrack = privateTrack,
                holding = holdFor != null,
                speakMode = speakMode,
                members = allMembers,
            )
        }
    }

    private fun onEvent(event: NostrEvent) {
        if (!seen.add(event.id)) return
        if (event.pubkey == myId) return
        if (event.kind != Together.KIND) return
        if (event.createdAt < sessionStartedAtS - MAX_PAST_SKEW_S || event.createdAt > nowS() + MAX_FUTURE_SKEW_S) return
        if (event.tagValue("t") != code.tag) return
        if (!event.verify()) {
            Timber.tag(TAG).w("Dropped event with invalid signature from ${event.pubkey.take(8)}")
            return
        }
        val plain = openMessage(event)
        if (plain == null) {
            if (!hosting && hostId == null && event.tagValue("k") != null) {
                stashEvent(event)
            }
            return
        }
        val msg = Msg.decode(plain) ?: return
        handleMessage(event, msg)
    }

    /** Unseals [event]: lobby messages travel under [code], in-room messages under [roomKey]. */
    private fun openMessage(event: NostrEvent): String? {
        val kTag = event.tagValue("k")
        if (kTag == null) {
            val plain = code.open(event.content) ?: return null
            val m = Msg.decode(plain) ?: return null
            return if (Msg.inLobby(m)) plain else null
        }
        val key = roomKey ?: return null
        val epoch = kTag.toIntOrNull()
        if (epoch != null && epoch != keyEpoch && epoch != keyEpoch - 1) return null
        return key.open(event.content)
    }

    private fun stashEvent(event: NostrEvent) {
        synchronized(stashed) {
            stashed += event to 0
            while (stashed.size > 40) stashed.removeAt(0)
        }
    }

    private fun drainStashed() {
        val pending = synchronized(stashed) {
            val copy = stashed.toList()
            stashed.clear()
            copy
        }
        pending.forEach { (e, _) ->
            val plain = openMessage(e) ?: return@forEach
            val msg = Msg.decode(plain) ?: return@forEach
            handleMessage(e, msg)
        }
    }

    private fun handleMessage(event: NostrEvent, msg: Msg) {
        if (hosting) onHostMessage(event, msg) else onGuestMessage(event, msg)
    }

    private fun onHostMessage(event: NostrEvent, msg: Msg) {
        val from = event.pubkey
        if (from in removed && msg !is Msg.Hello && msg !is Msg.Bye) return
        val g = guests[from]
        if (g != null) g.lastSeenMs = now()
        when (msg) {
            is Msg.Hello -> {
                if (from in removed) {
                    send(Msg.Deny(from, removed = true, host = myName))
                    return
                }
                if (guests.containsKey(from)) {
                    admit(from, msg.name)
                    return
                }
                if (askToJoin) {
                    val p = Pending(from, msg.name.ifBlank { "Friend" })
                    waiting[from] = p
                    send(Msg.Pending(from, myName))
                    updateMembers()
                    _notices.tryEmit("${p.name} wants to join")
                } else {
                    admit(from, msg.name)
                }
            }
            is Msg.Here -> {
                if (g == null) return
                if (g.name != msg.name && msg.name.isNotBlank()) {
                    guests[from] = g.copy(name = msg.name)
                    updateMembers()
                }
            }
            is Msg.Bye -> {
                waiting.remove(from)
                val gone = guests.remove(from) ?: return
                updateMembers()
                pushState()
                _notices.tryEmit("${gone.name} left")
            }
            is Msg.Ping -> if (g != null) send(Msg.Pong(msg.c, now(), from))
            is Msg.Chat -> if (g != null) appendChat(Together.ChatLine(from, g.name, msg.text, event.createdAt * 1000, mine = false))
            is Msg.Voice -> if (g != null) onVoice(from, g.name, msg, event.createdAt * 1000)
            is Msg.Ask -> if (g != null) onHostAsk(g, msg)
            else -> Unit
        }
    }

    private fun admit(guestId: String, name: String) {
        val cleanName = name.ifBlank { "Friend" }
        val existing = guests[guestId]
        val fresh = existing == null
        guests[guestId] = existing?.copy(name = cleanName, lastSeenMs = now()) ?: Guest(guestId, cleanName, now())
        val rk = roomKey ?: return
        val theirPub = runCatching { guestId.hexToBytes() }.getOrNull() ?: return
        val wrapped = rk.wrapFor(priv, theirPub) ?: return
        send(Msg.Admit(guestId, wrapped, keyEpoch, myName))
        updateMembers()
        pushState()
        if (fresh) _notices.tryEmit("$cleanName joined")
    }

    private fun rotateKey() {
        val newKey = RoomKey.random(code.tag)
        keyEpoch++
        roomKey = newKey
        guests.keys.forEach { gid ->
            val theirPub = runCatching { gid.hexToBytes() }.getOrNull() ?: return@forEach
            val wrapped = newKey.wrapFor(priv, theirPub) ?: return@forEach
            send(Msg.Admit(gid, wrapped, keyEpoch, myName))
        }
    }

    private fun onHostAsk(guest: Guest, ask: Msg.Ask) {
        when (ask.action) {
            "speak_request" -> {
                if (speakMode == SpeakMode.APPROVED_ONLY && !guest.approvedSpeaker && !guest.speakRequested) {
                    guest.speakRequested = true
                    updateMembers()
                    pushState()
                    _notices.tryEmit("${guest.name} asked to speak")
                }
                return
            }
            "speak_cancel" -> {
                if (guest.speakRequested) {
                    guest.speakRequested = false
                    updateMembers()
                    pushState()
                }
                return
            }
            "mic_mute" -> {
                val muted = ask.pos != 0L
                if (guest.muted != muted) {
                    guest.muted = muted
                    updateMembers()
                    pushState()
                }
                return
            }
            "add", "play" -> {
                val track = ask.track
                if (track != null) {
                    val existing = synchronized(suggestedBy) {
                        suggestedBy.removeAll { it.first == track.id }
                        suggestedBy.add(track.id to guest.name)
                    }
                    scope.launch {
                        if (ask.action == "play") {
                            player.playTrack(track, 0L)
                        } else {
                            player.addToQueue(track)
                        }
                    }
                    _notices.tryEmit("${guest.name} ${if (ask.action == "play") "put on" else "queued"} ${track.title}")
                    return
                }
            }
            "blocked" -> {
                val cur = player.currentTrack ?: return
                if (ask.track?.id != cur.id) return
                guest.blockedOn = cur.id
                holdFor = guest.name
                scope.launch { player.pauseNow() }
                update { it.copy(holding = true, playing = false) }
                pushState()
                _notices.tryEmit("Paused for ${guest.name} (${cur.title} unavailable)")
                return
            }
        }
        if (!open) return
        scope.launch {
            when (ask.action) {
                "play" -> player.playNow()
                "pause" -> player.pauseNow()
                "seek" -> player.seekTo(ask.pos)
                "next" -> {
                    val next = player.upcomingTracks.firstOrNull()
                    if (next != null) {
                        val rest = player.upcomingTracks.drop(1)
                        player.playTrack(next, 0L)
                        player.replaceUpcoming(rest)
                    }
                }
                "previous" -> player.seekTo(0L)
            }
        }
    }

    private fun creditSuggestion(track: Track?) {
        val id = track?.id ?: return
        val who = synchronized(suggestedBy) {
            val idx = suggestedBy.indexOfFirst { it.first == id }
            if (idx >= 0) suggestedBy.removeAt(idx).second else null
        }
        if (who != null && lastCredited != id) {
            lastCredited = id
            _notices.tryEmit("Picked by $who")
        }
    }

    private fun onGuestMessage(event: NostrEvent, msg: Msg) {
        val from = event.pubkey
        if (hostId != null && from != hostId && msg is Msg.State) return
        when (msg) {
            is Msg.Pending -> {
                if (msg.to != myId) return
                if (hostId == null) {
                    hostId = from
                    hostPub = runCatching { from.hexToBytes() }.getOrNull()
                }
                hostName = msg.host.ifBlank { hostName }
                lastHostMsgAt = now()
                update { it.copy(phase = Together.Phase.Waiting, hostName = hostName) }
            }
            is Msg.Admit -> {
                if (msg.to != myId) return
                val hPub = runCatching { from.hexToBytes() }.getOrNull() ?: return
                val unwrapped = RoomKey.unwrap(msg.key, priv, hPub, code.tag) ?: return
                hostId = from
                hostPub = hPub
                hostName = msg.host.ifBlank { hostName }
                roomKey = unwrapped
                keyEpoch = msg.epoch
                lastHostMsgAt = now()
                update {
                    it.copy(
                        phase = Together.Phase.Live,
                        hostName = hostName,
                    )
                }
                pingHost()
                drainStashed()
            }
            is Msg.Deny -> {
                if (msg.to != myId) return
                if (hostId != null && from != hostId) return
                val reason = if (msg.removed) {
                    "${msg.host.ifBlank { hostName ?: "The host" }} removed you from the room"
                } else {
                    "${msg.host.ifBlank { hostName ?: "The host" }} didn't let you in"
                }
                closeSession(reason)
            }
            is Msg.Here -> {
                if (from == hostId) {
                    lastHostMsgAt = now()
                    if (!offsetSet) pingHost()
                }
            }
            is Msg.Pong -> {
                if (msg.to != myId || from != hostId) return
                lastHostMsgAt = now()
                offsetMs = clockOffset(msg.c, msg.h, now())
                offsetSet = true
                lastState?.let(::startFollow)
            }
            is Msg.State -> {
                if (hostId != null && from != hostId) return
                if (msg.seq <= hostSeq) return
                hostSeq = msg.seq
                lastHostMsgAt = now()
                hostName = msg.host.ifBlank { hostName }
                lastState = msg
                val holding = !msg.playing && msg.track != null && holdFor != null
                val parsedSpeakMode = SpeakMode.parse(msg.speakMode)
                update {
                    it.copy(
                        phase = Together.Phase.Live,
                        open = msg.open,
                        speakMode = parsedSpeakMode,
                        members = msg.members,
                        hostName = hostName,
                        nowPlaying = msg.track,
                        playing = msg.playing,
                        privateTrack = msg.private,
                        holding = holding,
                    )
                }
                if (msg.playing) holdFor = null
                startFollow(msg)
                if (!offsetSet && now() - lastPingSentAt > 4_000) pingHost()
            }
            is Msg.Chat -> {
                val sender = _snapshot.value.members.firstOrNull { it.id == from }?.name ?: hostName ?: "Member"
                appendChat(Together.ChatLine(from, sender, msg.text, event.createdAt * 1000, mine = false))
            }
            is Msg.Voice -> {
                val sender = _snapshot.value.members.firstOrNull { it.id == from }?.name ?: hostName ?: "Member"
                onVoice(from, sender, msg, event.createdAt * 1000)
            }
            is Msg.End -> {
                if (from == hostId || hostId == null) {
                    closeSession("${hostName ?: "The host"} ended the room")
                }
            }
            else -> Unit
        }
    }

    private fun pingHost() {
        lastPingSentAt = now()
        send(Msg.Ping(lastPingSentAt))
    }

    private fun startFollow(state: Msg.State) {
        lastFollow?.cancel()
        lastFollow = scope.launch { follow(state) }
    }

    /** Keeps the guest's playback lined up with [state]. */
    private suspend fun follow(state: Msg.State) {
        // Wait for a cancelled predecessor to release the lock instead of dropping the newest
        // state when it arrives while the old follower is still applying.
        followMutex.withLock {
            val track = state.track
            if (track == null) {
                if (player.isPlaying) {
                    setRateIfChanged(1f)
                    player.pauseNow()
                }
                lastFollowedId = null
                return
            }

            val cur = player.currentTrack
            val targetPos = targetPosition(state, now(), offsetMs)
            if (cur?.id != track.id) {
                blockedSentFor = null
                lastFollowedId = track.id
                setRateIfChanged(1f)
                nudged = false
                val seekTo = targetPos + if (targetPos > 2_000L && state.playing) SEEK_AHEAD_MS else 0L
                player.playTrack(track, seekTo)
                if (!state.playing) player.pauseNow()
                if (state.next.isNotEmpty()) player.replaceUpcoming(state.next)
                lastSeekAt = now()
                return
            }

            // Same track: update upcoming queue if needed
            if (player.upcomingTracks.map { it.id } != state.next.map { it.id }) {
                player.replaceUpcoming(state.next)
            }

            if (state.playing) {
                if (!player.isPlaying) {
                    setRateIfChanged(1f)
                    player.playNow()
                }
                val drift = targetPos - player.positionMs // positive = we are behind host
                when {
                    abs(drift) >= BIG_DRIFT_MS && now() - lastSeekAt > 2_500 -> {
                        setRateIfChanged(1f)
                        nudged = false
                        player.seekTo((targetPos + SEEK_AHEAD_MS).coerceAtLeast(0L))
                        lastSeekAt = now()
                    }
                    abs(drift) >= DRIFT_MS -> {
                        nudged = true
                        setRateIfChanged(if (drift > 0) 1.05f else 0.95f)
                    }
                    nudged && abs(drift) <= IN_STEP_MS -> {
                        nudged = false
                        setRateIfChanged(1f)
                    }
                }
            } else {
                setRateIfChanged(1f)
                nudged = false
                if (player.isPlaying) player.pauseNow()
                if (abs(player.positionMs - state.pos) > DRIFT_MS && now() - lastSeekAt > 1_500) {
                    player.seekTo(state.pos.coerceAtLeast(0L))
                    lastSeekAt = now()
                }
            }
        }
    }

    private suspend fun setRateIfChanged(rate: Float) {
        if (abs(lastRate - rate) > 0.005f) {
            lastRate = rate
            player.setRate(rate)
        }
    }

    private fun onVoice(from: String, fromName: String, msg: Msg.Voice, whenMs: Long) {
        val raw = runCatching { Base64.getDecoder().decode(msg.data) }.getOrNull() ?: return
        val frames = VoiceFrames.unpack(raw) ?: return
        val cfg = msg.cfg?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
        if (msg.live) {
            if (!isAllowedToSpeak(from)) return
            val sink = talkSink ?: return
            val voice = voices.getOrPut(msg.id) {
                IncomingVoice(from, fromName, live = true, cfg = cfg)
            }
            if (cfg != null && voice.cfg == null) {
                voice.cfg = cfg
            }
            voice.updatedAt = now()
            val effectiveCfg = cfg ?: voice.cfg
            sink.talk(from, msg.id, msg.seq, effectiveCfg, frames, msg.last)
            if (msg.last) {
                voices.remove(msg.id)
            }
            _talking.value = voices.values.filter { it.live }.map { it.from }.toSet()
            return
        }
        val voice = voices.getOrPut(msg.id) {
            IncomingVoice(from, fromName, live = false, cfg = cfg)
        }
        if (cfg != null && voice.cfg == null) {
            voice.cfg = cfg
        }
        voice.updatedAt = now()
        voice.pieces[msg.seq] = frames
        voice.ms = maxOf(voice.ms, msg.ms)
        if (msg.last) voice.lastSeq = msg.seq
        val last = voice.lastSeq ?: return
        val vCfg = voice.cfg ?: return
        if ((0..last).all { it in voice.pieces }) {
            voices.remove(msg.id)
            val allFrames = (0..last).flatMap { voice.pieces[it].orEmpty() }
            val line = Together.ChatLine(
                fromId = from,
                from = fromName,
                text = "",
                at = whenMs,
                mine = false,
                voice = Together.VoiceClip(msg.id, vCfg, allFrames, voice.ms),
            )
            appendChat(line)
            talkSink?.note(from, fromName, msg.id, vCfg, allFrames, voice.ms, whenMs)
        }
    }

    private fun sweepStaleVoices() {
        val cutoff = now() - 8_000L
        var removedLive = false
        val it = voices.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (e.value.live && e.value.updatedAt < cutoff) {
                it.remove()
                removedLive = true
            }
        }
        if (removedLive) {
            _talking.value = voices.values.filter { it.live }.map { it.from }.toSet()
        }
    }

    private fun appendChat(line: Together.ChatLine) {
        _chat.value = (_chat.value + line).takeLast(CHAT_CAP)
    }

    private fun dropStaleMembers() {
        val cutoff = now() - MEMBER_STALE_MS
        val stale = guests.values.filter { it.lastSeenMs < cutoff }
        if (stale.isEmpty()) return
        stale.forEach {
            guests.remove(it.id)
            _notices.tryEmit("${it.name} timed out")
        }
        updateMembers()
        pushState()
    }

    private fun buildMembers(): List<Member> = buildList {
        add(
            Member(
                id = myId,
                name = myName,
                host = true,
                canSpeak = true,
                muted = hostSelfMuted,
                hostMuted = false,
                speakRequested = false,
            ),
        )
        addAll(
            guests.values
                .sortedBy { it.name }
                .map { g ->
                    val canSpeak = when (speakMode) {
                        SpeakMode.HOST_ONLY -> false
                        SpeakMode.EVERYONE -> true
                        SpeakMode.APPROVED_ONLY -> g.approvedSpeaker
                    }
                    Member(
                        id = g.id,
                        name = g.name,
                        host = false,
                        canSpeak = canSpeak,
                        muted = g.muted,
                        hostMuted = g.hostMuted,
                        speakRequested = g.speakRequested && speakMode == SpeakMode.APPROVED_ONLY && !g.approvedSpeaker,
                    )
                },
        )
    }

    private fun updateMembers() {
        val all = buildMembers()
        val wait = waiting.values.sortedBy { it.name }
        update { it.copy(members = all, pending = wait, speakMode = speakMode) }
    }

    private fun send(msg: Msg) {
        val plain = Msg.encode(msg)
        val inLobby = Msg.inLobby(msg)
        val key = roomKey
        val sealed = if (inLobby || key == null) {
            code.seal(plain)
        } else {
            key.seal(plain)
        }
        val tags = buildList {
            add(listOf("t", code.tag))
            if (!inLobby && key != null) add(listOf("k", keyEpoch.toString()))
        }
        val event = NostrEvent.signed(priv, Together.KIND, tags, sealed, nowS())
        transport.publish(event)
    }

    private fun end(reason: String) {
        update { it.copy(phase = Together.Phase.Ended, endedReason = reason) }
    }

    private fun closeSession(reason: String) {
        if (_snapshot.value.phase == Together.Phase.Ended) return
        end(reason)
        transport.close()
        scope.cancel()
    }

    private inline fun update(block: (Snapshot) -> Snapshot) {
        _snapshot.value = block(_snapshot.value)
    }
}
