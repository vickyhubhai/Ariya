/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together tests
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.together.nostr

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

class RoomSessionTest {
    private val trackA = Track("aaaaaaaaaaa", "Song A", "Artist A", length = "3:30")
    private val trackB = Track("bbbbbbbbbbb", "Song B", "Artist B", length = "4:00")

    private class Hub {
        val eventsFlow = MutableSharedFlow<NostrEvent>(extraBufferCapacity = 256)
        fun transport() = object : RoomTransport {
            override val events: SharedFlow<NostrEvent> = eventsFlow
            override val connected: StateFlow<Int> = MutableStateFlow(2)
            override fun start() = Unit
            override fun publish(event: NostrEvent): Boolean = eventsFlow.tryEmit(event)
            override fun close() = Unit
        }
    }

    private class FakeTalkSink : TalkSink {
        data class TalkPacket(val from: String, val clipId: String, val seq: Int, val cfg: ByteArray?)
        val livePackets = CopyOnWriteArrayList<TalkPacket>()
        override fun talk(from: String, clipId: String, seq: Int, cfg: ByteArray?, frames: List<ByteArray>, last: Boolean) {
            livePackets.add(TalkPacket(from, clipId, seq, cfg))
        }
        override fun note(from: String, fromName: String, clipId: String, cfg: ByteArray, frames: List<ByteArray>, ms: Long, whenMs: Long) = Unit
    }

    private class FakePlayer : RoomPlayer {
        override var currentTrack: Track? = null
        override var upcomingTracks: List<Track> = emptyList()
        override var isPlaying: Boolean = false
        override var positionMs: Long = 0L
        var lastRate: Float = 1f
        val seeksList = CopyOnWriteArrayList<Long>()
        val addedTracks = CopyOnWriteArrayList<Track>()

        private val _songChanges = MutableSharedFlow<Track?>(extraBufferCapacity = 16)
        private val _isPlayingChanges = MutableSharedFlow<Boolean>(extraBufferCapacity = 16)
        private val _queueChanges = MutableSharedFlow<List<Track>>(extraBufferCapacity = 16)
        private val _seeks = MutableSharedFlow<Long>(extraBufferCapacity = 16)
        private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)

        override val songChanges: Flow<Track?> = _songChanges.asSharedFlow()
        override val isPlayingChanges: Flow<Boolean> = _isPlayingChanges.asSharedFlow()
        override val queueChanges: Flow<List<Track>> = _queueChanges.asSharedFlow()
        override val seeks: Flow<Long> = _seeks.asSharedFlow()
        override val playbackErrors: Flow<String> = _errors.asSharedFlow()

        override suspend fun playTrack(track: Track, positionMs: Long) {
            currentTrack = track
            this.positionMs = positionMs
            isPlaying = true
            _songChanges.tryEmit(track)
            _isPlayingChanges.tryEmit(true)
        }

        override suspend fun playNow() {
            isPlaying = true
            _isPlayingChanges.tryEmit(true)
        }

        override suspend fun pauseNow() {
            isPlaying = false
            _isPlayingChanges.tryEmit(false)
        }

        override suspend fun seekTo(positionMs: Long) {
            this.positionMs = positionMs
            seeksList.add(positionMs)
            _seeks.tryEmit(positionMs)
        }

        override suspend fun setRate(rate: Float) {
            lastRate = rate
        }

        override suspend fun addToQueue(track: Track) {
            addedTracks.add(track)
            upcomingTracks = upcomingTracks + track
            _queueChanges.tryEmit(upcomingTracks)
        }

        override suspend fun replaceUpcoming(tracks: List<Track>) {
            upcomingTracks = tracks
            _queueChanges.tryEmit(tracks)
        }
    }

    private suspend fun awaitUntil(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(25)
        }
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    @Test
    fun openRoomAdmitsGuestSyncsPlaybackAndChat() = runBlocking {
        val code = RoomCode.generate()
        val hub = Hub()
        val clock = AtomicLong(1_700_000_000_000L)
        val hostPlayer = FakePlayer().apply {
            currentTrack = trackA
            isPlaying = true
            positionMs = 12_000L
        }
        val guestPlayer = FakePlayer()

        val host = RoomSession(code, hosting = true, myName = "Alice", player = hostPlayer, transport = hub.transport(), now = clock::get)
        val guest = RoomSession(code, hosting = false, myName = "Bob", player = guestPlayer, transport = hub.transport(), now = clock::get)

        host.startHost(allowGuestsControl = true, requireApproval = false)
        guest.startGuest()

        awaitUntil {
            guest.snapshot.value.phase == Together.Phase.Live &&
                guestPlayer.currentTrack?.id == trackA.id &&
                host.snapshot.value.members.size == 2
        }

        guest.say("hey alice!")
        awaitUntil { host.chat.value.any { it.text == "hey alice!" && it.from == "Bob" } }

        host.say("welcome bob!")
        awaitUntil { guest.chat.value.any { it.text == "welcome bob!" && it.from == "Alice" } }

        host.leave()
        awaitUntil { guest.snapshot.value.phase == Together.Phase.Ended }
    }

    @Test
    fun approvalAndRemovalRotateKey() = runBlocking {
        val code = RoomCode.generate()
        val hub = Hub()
        val clock = AtomicLong(1_700_000_000_000L)
        val hostPlayer = FakePlayer().apply { currentTrack = trackA }
        val guestPlayer = FakePlayer()

        val host = RoomSession(code, hosting = true, myName = "Host", player = hostPlayer, transport = hub.transport(), now = clock::get)
        val guest = RoomSession(code, hosting = false, myName = "Eve", player = guestPlayer, transport = hub.transport(), now = clock::get)

        host.startHost(allowGuestsControl = false, requireApproval = true)
        guest.startGuest()

        awaitUntil {
            host.snapshot.value.pending.any { it.id == guest.myId } &&
                guest.snapshot.value.phase == Together.Phase.Waiting
        }

        host.approve(guest.myId)
        awaitUntil { guest.snapshot.value.phase == Together.Phase.Live }

        assertTrue(guest.intercept(Together.Control.PlayPause))

        host.remove(guest.myId)
        awaitUntil { guest.snapshot.value.phase == Together.Phase.Ended }
        assertTrue(guest.snapshot.value.endedReason?.contains("removed") == true)
        host.leave()
    }

    @Test
    fun twoWayVoiceAndBackendSpeakPermissionsEnforced() = runBlocking {
        val code = RoomCode.generate()
        val hub = Hub()
        val clock = AtomicLong(1_700_000_000_000L)
        val hostSink = FakeTalkSink()
        val g1Sink = FakeTalkSink()
        val g2Sink = FakeTalkSink()

        val host = RoomSession(code, hosting = true, myName = "Host", player = FakePlayer(), transport = hub.transport(), talkSink = hostSink, now = clock::get)
        val g1 = RoomSession(code, hosting = false, myName = "Speaker1", player = FakePlayer(), transport = hub.transport(), talkSink = g1Sink, now = clock::get)
        val g2 = RoomSession(code, hosting = false, myName = "Listener2", player = FakePlayer(), transport = hub.transport(), talkSink = g2Sink, now = clock::get)

        host.startHost(allowGuestsControl = true, requireApproval = false, initialSpeakMode = SpeakMode.HOST_ONLY)
        g1.startGuest()
        g2.startGuest()
        awaitUntil {
            g1.snapshot.value.phase == Together.Phase.Live &&
                g2.snapshot.value.phase == Together.Phase.Live &&
                g1.snapshot.value.speakMode == SpeakMode.HOST_ONLY &&
                g2.snapshot.value.speakMode == SpeakMode.HOST_ONLY
        }

        // Test 4: HOST_ONLY blocks guests at backend & allows host + text chat
        assertFalse(g1.localCanSpeak())
        g1.sendVoice("blocked-1", seq = 0, cfg = byteArrayOf(0x14, 0x08), frames = listOf(byteArrayOf(1, 2)), ms = 200L, last = true, live = true)
        host.sendVoice("host-1", seq = 0, cfg = byteArrayOf(0x14, 0x08), frames = listOf(byteArrayOf(3, 4)), ms = 200L, last = true, live = true)
        awaitUntil { g1Sink.livePackets.any { it.clipId == "host-1" } && g2Sink.livePackets.any { it.clipId == "host-1" } }
        assertTrue(hostSink.livePackets.none { it.clipId == "blocked-1" })
        assertTrue(g2Sink.livePackets.none { it.clipId == "blocked-1" })

        // Guest text chat works even in HOST_ONLY
        g1.say("text still works!")
        awaitUntil { host.chat.value.any { it.text == "text still works!" } }

        // Non-host cannot change speakMode
        g1.setSpeakMode(SpeakMode.EVERYONE)
        assertEquals(SpeakMode.HOST_ONLY, host.snapshot.value.speakMode)

        // Test 6 & 7: APPROVED_ONLY request -> approve -> bidirectional voice -> revoke
        host.setSpeakMode(SpeakMode.APPROVED_ONLY)
        awaitUntil { g1.snapshot.value.speakMode == SpeakMode.APPROVED_ONLY }
        g1.requestToSpeak()
        awaitUntil { host.snapshot.value.members.firstOrNull { it.id == g1.myId }?.speakRequested == true }

        host.approveSpeaker(g1.myId)
        awaitUntil { g1.localCanSpeak() }
        assertFalse(g2.localCanSpeak())

        // Guest 1 now reaches both Host and Guest 2; Guest 2 remains blocked
        g1.sendVoice("g1-live", seq = 0, cfg = byteArrayOf(0x14, 0x08), frames = listOf(byteArrayOf(5, 6)), ms = 200L, last = true, live = true)
        g2.sendVoice("g2-blocked", seq = 0, cfg = byteArrayOf(0x14, 0x08), frames = listOf(byteArrayOf(7, 8)), ms = 200L, last = true, live = true)
        awaitUntil { hostSink.livePackets.any { it.clipId == "g1-live" } && g2Sink.livePackets.any { it.clipId == "g1-live" } }
        assertTrue(hostSink.livePackets.none { it.clipId == "g2-blocked" })

        // Revoking immediately blocks Guest 1
        host.revokeSpeaker(g1.myId)
        awaitUntil { !g1.localCanSpeak() }
        g1.sendVoice("g1-after-revoke", seq = 0, cfg = byteArrayOf(0x14, 0x08), frames = listOf(byteArrayOf(9, 10)), ms = 200L, last = true, live = true)
        delay(120)
        assertTrue(hostSink.livePackets.none { it.clipId == "g1-after-revoke" })

        // Independence: toggling askToJoin does NOT alter speakMode
        host.setAskToJoin(true)
        assertEquals(SpeakMode.APPROVED_ONLY, host.snapshot.value.speakMode)

        // Test 5 & multi-speaker + host-mute: EVERYONE allows both until host mutes g2
        host.setSpeakMode(SpeakMode.EVERYONE)
        awaitUntil { g1.localCanSpeak() && g2.localCanSpeak() }
        host.setGuestMuted(g2.myId, true)
        awaitUntil { !g2.localCanSpeak() }

        host.leave()
        g1.leave()
        g2.leave()
    }

    @Test
    fun driftNudgesRateModeratelyAndSeeksOnBigGap() = runBlocking {
        val code = RoomCode.generate()
        val hub = Hub()
        val clock = AtomicLong(1_700_000_000_000L)
        val hostPlayer = FakePlayer().apply {
            currentTrack = trackA
            isPlaying = true
            positionMs = 10_000L
        }
        val guestPlayer = FakePlayer()

        val host = RoomSession(code, hosting = true, myName = "Host", player = hostPlayer, transport = hub.transport(), now = clock::get)
        val guest = RoomSession(code, hosting = false, myName = "Guest", player = guestPlayer, transport = hub.transport(), now = clock::get)

        host.startHost(allowGuestsControl = true, requireApproval = false)
        guest.startGuest()

        awaitUntil { guestPlayer.currentTrack?.id == trackA.id }

        hostPlayer.positionMs = 10_600L
        guestPlayer.positionMs = 9_800L
        hostPlayer.addToQueue(trackB)
        awaitUntil { guestPlayer.lastRate > 1.0f }

        guestPlayer.positionMs = 1_000L
        clock.addAndGet(3_000L)
        hostPlayer.seekTo(30_000L)
        awaitUntil { guestPlayer.seeksList.any { it >= 30_000L } }

        host.leave()
        guest.leave()
    }

    @Test
    fun voiceClipNotesReassembleInChat() = runBlocking {
        val code = RoomCode.generate()
        val hub = Hub()
        val clock = AtomicLong(1_700_000_000_000L)
        val hostPlayer = FakePlayer().apply { currentTrack = trackA }
        val guestPlayer = FakePlayer()

        val host = RoomSession(code, hosting = true, myName = "Host", player = hostPlayer, transport = hub.transport(), now = clock::get)
        val guest = RoomSession(code, hosting = false, myName = "Guest", player = guestPlayer, transport = hub.transport(), now = clock::get)

        host.startHost(allowGuestsControl = true, requireApproval = false)
        guest.startGuest()
        awaitUntil { guest.snapshot.value.phase == Together.Phase.Live }

        val cfg = byteArrayOf(0x14, 0x08)
        val frame0 = byteArrayOf(1, 2, 3, 4)
        val frame1 = byteArrayOf(5, 6, 7, 8)
        host.sendVoice("clip-1", seq = 0, cfg = cfg, frames = listOf(frame0), ms = 600L, last = false, live = false)
        host.sendVoice("clip-1", seq = 1, cfg = null, frames = listOf(frame1), ms = 1200L, last = true, live = false)

        awaitUntil { guest.chat.value.any { it.voice?.id == "clip-1" } }
        val received = guest.chat.value.first { it.voice?.id == "clip-1" }.voice
        assertNotNull(received)
        assertArrayEquals(cfg, received!!.cfg)
        assertEquals(2, received.frames.size)
        assertArrayEquals(frame0, received.frames[0])
        assertArrayEquals(frame1, received.frames[1])

        host.leave()
        guest.leave()
    }

    @Test
    fun outOfOrderLiveVoiceUpdatesCfgAndDeliversAllSeqs() = runBlocking {
        val code = RoomCode.generate()
        val hub = Hub()
        val clock = AtomicLong(1_700_000_000_000L)
        val guestSink = FakeTalkSink()
        val host = RoomSession(code, hosting = true, myName = "Host", player = FakePlayer(), transport = hub.transport(), now = clock::get)
        val guest = RoomSession(code, hosting = false, myName = "Guest", player = FakePlayer(), transport = hub.transport(), talkSink = guestSink, now = clock::get)

        host.startHost(allowGuestsControl = true, requireApproval = false)
        guest.startGuest()
        awaitUntil { guest.snapshot.value.phase == Together.Phase.Live }

        val cfg = byteArrayOf(0x14, 0x08)
        // Send seq=1 with null cfg before seq=0 arrives with cfg
        host.sendVoice("live-ooo", seq = 1, cfg = null, frames = listOf(byteArrayOf(7, 8)), ms = 500L, last = true, live = true)
        host.sendVoice("live-ooo", seq = 0, cfg = cfg, frames = listOf(byteArrayOf(1, 2)), ms = 250L, last = false, live = true)

        awaitUntil { guestSink.livePackets.count { it.clipId == "live-ooo" } == 2 }
        val seq1 = guestSink.livePackets.first { it.clipId == "live-ooo" && it.seq == 1 }
        val seq0 = guestSink.livePackets.first { it.clipId == "live-ooo" && it.seq == 0 }
        assertNotNull(seq0.cfg)
        assertArrayEquals(cfg, seq0.cfg)
        assertEquals(1, seq1.seq)

        host.leave()
        guest.leave()
    }
}
