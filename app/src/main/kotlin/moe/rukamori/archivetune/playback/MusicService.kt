/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
@file:Suppress("DEPRECATION")

package moe.rukamori.archivetune.playback
import com.ariya.music.BuildConfig

import moe.rukamori.archivetune.playback.engine.ExoDeck
import moe.rukamori.archivetune.playback.engine.ExoDeckController
import moe.rukamori.archivetune.playback.engine.SafeTrackSelectionFactory
import moe.rukamori.archivetune.playback.recovery.PlaybackRecoveryEngine
import moe.rukamori.archivetune.playback.recovery.PlaybackStreamRecoveryTracker
import moe.rukamori.archivetune.playback.resolvers.updateActualPlaybackSources
import moe.rukamori.archivetune.playback.together.ServiceTogetherCoordinator
import moe.rukamori.archivetune.playback.audio.*
import moe.rukamori.archivetune.playback.discord.*
import moe.rukamori.archivetune.playback.engine.*
import moe.rukamori.archivetune.playback.host.*
import moe.rukamori.archivetune.playback.listeners.*
import moe.rukamori.archivetune.playback.queue.*
import moe.rukamori.archivetune.playback.service.*
import moe.rukamori.archivetune.playback.session.*
import moe.rukamori.archivetune.playback.together.*

import android.app.ActivityManager
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.getSystemService
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.audiodsp.AudioDeck
import moe.rukamori.archivetune.audiodsp.AutomixPlan
import moe.rukamori.archivetune.audiodsp.CrossfadeConfig
import moe.rukamori.archivetune.audiodsp.CrossfadeTarget
import moe.rukamori.archivetune.audiodsp.CustomEqualizerAudioProcessor
import moe.rukamori.archivetune.audiodsp.DeckController
import moe.rukamori.archivetune.audiodsp.DjFilterAudioProcessor
import moe.rukamori.archivetune.audiodsp.DualForwardingPlayer
import moe.rukamori.archivetune.audiodsp.ParametricEQ
import moe.rukamori.archivetune.audiodsp.RemixAudioProcessor
import moe.rukamori.archivetune.playback.audio.RemixEffectController
import moe.rukamori.archivetune.autoeq.readAutoEqSelection
import moe.rukamori.archivetune.cast.CastMediaItemResolver
import moe.rukamori.archivetune.cast.CastPlaybackRepository
import moe.rukamori.archivetune.cast.CastPlaybackRepositoryLocator
import moe.rukamori.archivetune.cast.CastScreenState
import moe.rukamori.archivetune.constants.AudioNormalizationKey
import moe.rukamori.archivetune.constants.AudioOffload
import moe.rukamori.archivetune.constants.AudioPassFixedVolumeKey
import moe.rukamori.archivetune.constants.AudioPassMode
import moe.rukamori.archivetune.constants.AudioPassModeKey
import moe.rukamori.archivetune.constants.AudioPassRestoreKey
import moe.rukamori.archivetune.constants.AudioQuality
import moe.rukamori.archivetune.constants.CrossmixAlwaysMixKey
import moe.rukamori.archivetune.constants.CrossmixLength
import moe.rukamori.archivetune.constants.CrossmixLengthKey
import moe.rukamori.archivetune.constants.CrossmixStuntsKey
import moe.rukamori.archivetune.constants.CrossmixStyleAuto
import moe.rukamori.archivetune.constants.CrossmixStyleKey
import moe.rukamori.archivetune.constants.CrossmixTempoKey
import moe.rukamori.archivetune.constants.CrossmixTempoMatch
import moe.rukamori.archivetune.constants.DsdOutputMode
import moe.rukamori.archivetune.constants.DsdOutputModeKey
import moe.rukamori.archivetune.constants.HiFiResamplerKey
import moe.rukamori.archivetune.constants.MusicHapticsEnabledKey
import moe.rukamori.archivetune.constants.MusicHapticsIntensityKey
import moe.rukamori.archivetune.constants.MusicHapticsModeKey
import moe.rukamori.archivetune.constants.MusicHapticsPauseOnBatterySaverKey
import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.constants.PlayerStreamClient
import moe.rukamori.archivetune.constants.PreferUsbDacKey
import moe.rukamori.archivetune.constants.EnableDiscordRPCKey
import moe.rukamori.archivetune.constants.DiscordTokenKey
import moe.rukamori.archivetune.constants.SkipSilenceKey
import moe.rukamori.archivetune.constants.TransitionMode
import moe.rukamori.archivetune.constants.TransitionModeKey
import moe.rukamori.archivetune.constants.UsbPassthroughKey
import moe.rukamori.archivetune.db.MusicDatabase
import moe.rukamori.archivetune.db.entities.FormatEntity
import moe.rukamori.archivetune.db.entities.LyricsEntity
import moe.rukamori.archivetune.db.entities.Song
import moe.rukamori.archivetune.db.entities.codecLabel
import moe.rukamori.archivetune.di.DownloadCache
import moe.rukamori.archivetune.di.PlayerCache
import moe.rukamori.archivetune.extensions.collect
import moe.rukamori.archivetune.extensions.currentMetadata
import moe.rukamori.archivetune.extensions.metadata
import moe.rukamori.archivetune.extensions.setOffloadEnabled
import moe.rukamori.archivetune.extensions.toMediaItem
import moe.rukamori.archivetune.extensions.toEnum
import moe.rukamori.archivetune.lyrics.LyricsHelper
import moe.rukamori.archivetune.lyrics.LyricsPreloadManager
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.models.PersistPlayerState
import moe.rukamori.archivetune.models.PersistQueue
import moe.rukamori.archivetune.playback.audio.AudioOutputs
import moe.rukamori.archivetune.playback.audio.AudioSignalPathState
import moe.rukamori.archivetune.playback.audio.EightDSpeed
import moe.rukamori.archivetune.playback.audio.PlaybackDiagnostics
import moe.rukamori.archivetune.playback.audio.UsbDacReader
import moe.rukamori.archivetune.playback.audio.ZeroVolumePlaybackObserver
import moe.rukamori.archivetune.playback.dsd.DsdMedia3Extractor
import moe.rukamori.archivetune.playback.haptics.MusicHapticsConfig
import moe.rukamori.archivetune.playback.haptics.MusicHapticsController
import moe.rukamori.archivetune.playback.haptics.MusicHapticsIntensity
import moe.rukamori.archivetune.playback.haptics.MusicHapticsMode
import moe.rukamori.archivetune.playback.oem.ColorOsLyrics
import moe.rukamori.archivetune.playback.oem.OriginOsMusicCard
import moe.rukamori.archivetune.playback.audio.EqualizerController
import moe.rukamori.archivetune.playback.audio.RemixSettings
import moe.rukamori.archivetune.playback.audio.ReverbPreset
import moe.rukamori.archivetune.playback.audio.ServiceAudioPolicyHolder
import moe.rukamori.archivetune.playback.audio.SincResampler
import moe.rukamori.archivetune.playback.audio.Space3DMode
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.audio.AudioSink
import kotlinx.coroutines.flow.update
import moe.rukamori.archivetune.playback.audio.StreamInspector
import moe.rukamori.archivetune.playback.audio.pass.AudioPass
import moe.rukamori.archivetune.playback.audio.pass.LabSound
import moe.rukamori.archivetune.playback.audio.pass.PassBlocker
import moe.rukamori.archivetune.playback.audio.pass.PassBlockersBefore
import moe.rukamori.archivetune.playback.audio.pass.clearPassBlockers
import moe.rukamori.archivetune.playback.audio.pass.clearRemixPassBlockers
import moe.rukamori.archivetune.playback.audio.pass.passBlockersOf
import moe.rukamori.archivetune.playback.audio.pass.restorePassBlockers
import moe.rukamori.archivetune.playback.audio.pass.restoreRemixPassBlockers
import moe.rukamori.archivetune.utils.isLocalMediaId
import kotlin.math.abs
import kotlin.math.log10
import moe.rukamori.archivetune.playback.crossfade.isFullyCached
import moe.rukamori.archivetune.playback.crossfade.kickOffTrackAnalysis
import moe.rukamori.archivetune.playback.crossfade.kickOffUpcomingTrackAnalysis
import moe.rukamori.archivetune.playback.crossfade.registerCacheListenerForKey
import moe.rukamori.archivetune.playback.crossfade.unregisterAllCacheListeners
import moe.rukamori.archivetune.playback.crossmix.CrossmixDirector
import moe.rukamori.archivetune.playback.crossmix.CrossmixSettings
import moe.rukamori.archivetune.playback.crossmix.CrossmixStyle
import moe.rukamori.archivetune.playback.crossmix.CrossmixTransitionAudioProcessor
import moe.rukamori.archivetune.playback.discord.DiscordHoldController
import moe.rukamori.archivetune.playback.discord.DiscordSyncOrchestrator
import moe.rukamori.archivetune.playback.engine.PlayerEngineHolder
import moe.rukamori.archivetune.playback.history.PlaybackHistoryStore
import moe.rukamori.archivetune.playback.host.ServiceConfigCollector
import moe.rukamori.archivetune.playback.queues.EmptyQueue
import moe.rukamori.archivetune.playback.queues.Queue
import moe.rukamori.archivetune.playback.queues.SpotifyQueue
import moe.rukamori.archivetune.playback.session.ServiceSessionHolder
import moe.rukamori.archivetune.playback.smart.TrackAnalyzer
import moe.rukamori.archivetune.spotify.SpotifyPlaceholders
import moe.rukamori.archivetune.spotify.SpotifyPlaybackResolver
import moe.rukamori.archivetune.utils.NetworkConnectivityObserver
import moe.rukamori.archivetune.utils.ProxyAuth
import moe.rukamori.archivetune.utils.SyncUtils
import moe.rukamori.archivetune.utils.YTPlayerUtils
import moe.rukamori.archivetune.utils.dataStore
import moe.rukamori.archivetune.utils.get
import moe.rukamori.archivetune.utils.isLocalMediaId
import moe.rukamori.archivetune.utils.reportException
import moe.rukamori.archivetune.widget.LoadWidgetInsightsUseCase
import okhttp3.OkHttpClient

internal typealias PendingHistoryFinalization = moe.rukamori.archivetune.playback.history.PendingHistoryFinalization
internal typealias ImmediateHistoryResult = moe.rukamori.archivetune.playback.history.ImmediateHistoryResult

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class, UnstableApi::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    MusicServiceLifecycle.Delegate {
    @Inject
    override lateinit var database: MusicDatabase

    @Inject
    override lateinit var lyricsHelper: LyricsHelper

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var dislikeStore: moe.rukamori.archivetune.utils.DislikeStore

    @Inject
    lateinit var aiMarkedArtistsStore: moe.rukamori.archivetune.aicontentfilter.AiMarkedArtistsStore

    @Inject
    lateinit var loadAiContentFilterPolicyUseCase: moe.rukamori.archivetune.aicontentfilter.LoadAiContentFilterPolicyUseCase

    @Inject
    lateinit var filterAiContentUseCase: moe.rukamori.archivetune.aicontentfilter.FilterAiContentUseCase

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    @Inject
    internal lateinit var losslessStreamResolver: moe.rukamori.archivetune.playback.resolvers.LosslessStreamResolver

    @Inject
    internal lateinit var loadWidgetInsightsUseCase: LoadWidgetInsightsUseCase

    @Inject
    lateinit var sponsorBlockPlaybackController: moe.rukamori.archivetune.sponsorblock.SponsorBlockPlaybackController

    @Inject
    internal lateinit var equalizerController: EqualizerController

    @Inject
    lateinit var musicHapticsController: MusicHapticsController

    private var zeroVolumePlaybackObserver: ZeroVolumePlaybackObserver? = null

    internal var scopeJob = Job()
    internal var scope = CoroutineScope(Dispatchers.Main + scopeJob)
    internal var ioScope = CoroutineScope(Dispatchers.IO + scopeJob)

    val audioOutputs by lazy { AudioOutputs(this) }
    val audioPass by lazy { AudioPass(this, audioOutputs) }

    private val _passBlockers = MutableStateFlow<Set<PassBlocker>>(emptySet())
    val passBlockers: StateFlow<Set<PassBlocker>> = _passBlockers.asStateFlow()

    var preferredDeviceId: Int? = null
        private set

    fun setPreferredAudioDevice(deviceId: Int?) {
        preferredDeviceId = deviceId
        audioOutputs.select(deviceId)
    }

    private fun applyOutputRoute(device: AudioDeviceInfo?) {
        if (playerEngineHolder.isLocalPlayerInitialized) localPlayer.setPreferredAudioDevice(device)
        secondaryCrossfadePlayer?.setPreferredAudioDevice(device)
    }

    fun clearPassBlockers() {
        val remix = RemixEffectController.settings.value
        val volume = playerVolume.value
        scope.launch {
            dataStore.edit { prefs ->
                prefs[AudioPassRestoreKey] = passJson.encodeToString(PassBlockersBefore.of(prefs, remix, volume))
                prefs.clearPassBlockers()
            }
        }
        clearRemixPassBlockers()
        playerVolume.value = 1f
    }

    fun restorePassBlockers() {
        scope.launch {
            var before: PassBlockersBefore? = null
            dataStore.edit { prefs ->
                before = prefs[AudioPassRestoreKey]?.let { runCatching { passJson.decodeFromString<PassBlockersBefore>(it) }.getOrNull() }
                before?.let(prefs::restorePassBlockers)
                prefs.remove(AudioPassRestoreKey)
            }
            before?.let {
                restoreRemixPassBlockers(it)
                playerVolume.value = it.playerVolume
            }
        }
    }

    val canRestorePassBlockers: Flow<Boolean> by lazy {
        dataStore.data.map { it[AudioPassRestoreKey] != null }.distinctUntilChanged()
    }

    internal val currentPlaybackSourceFlow = MutableStateFlow(PlaybackSource.YT_MUSIC)
    override var currentPlaybackSource: PlaybackSource
        get() = currentPlaybackSourceFlow.value
        set(value) { currentPlaybackSourceFlow.value = value }

    internal val actualPlaybackSources = MutableStateFlow<Map<String, PlaybackSource>>(emptyMap())

    internal fun setActualPlaybackSource(mediaId: String, source: PlaybackSource) {
        if (mediaId.isBlank()) return
        val currentPlayingId = runCatching { player.currentMediaItem?.mediaId }.getOrNull()
        actualPlaybackSources.update { current ->
            updateActualPlaybackSources(current, mediaId, source, currentPlayingId)
        }
    }

    private var isBecomingNoisyRegistered = false
    private val becomingNoisyReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            if (intent.action == android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                player.pause()
            }
        }
    }

    internal val configCollector by lazy {
        ServiceConfigCollector(
            context = this,
            scope = scope,
            database = database,
            dataStore = dataStore,
            actualPlaybackSources = actualPlaybackSources,
        )
    }

    internal val audioPolicyHolder by lazy {
        ServiceAudioPolicyHolder(
            context = this,
            scope = scope,
            ioScope = ioScope,
            dataStore = dataStore,
            onAudioOutputDeviceChanged = { onAudioOutputDeviceChanged() },
            desiredEqSettings = configCollector.desiredEqSettings,
        )
    }

    internal val playerEngineHolder =
        PlayerEngineHolder().apply {
            dataSaverSaving = { audioPolicyHolder.isDataSaving }
        }
    internal val eqProcessorByPlayer: ConcurrentHashMap<ExoPlayer, CustomEqualizerAudioProcessor> get() = playerEngineHolder.eqProcessorByPlayer
    internal val remixProcessorByPlayer: ConcurrentHashMap<ExoPlayer, RemixAudioProcessor> get() = playerEngineHolder.remixProcessorByPlayer
    internal val serviceSessionHolder = ServiceSessionHolder()

    internal var audioManager: AudioManager get() = audioPolicyHolder.audioManager; set(v) { audioPolicyHolder.audioManager = v }
    internal var audioFocusRequest: AudioFocusRequest? get() = audioPolicyHolder.audioFocusRequest; set(v) { audioPolicyHolder.audioFocusRequest = v }
    internal var lastAudioFocusState: Int get() = audioPolicyHolder.lastAudioFocusState; set(v) { audioPolicyHolder.lastAudioFocusState = v }
    internal var wasPlayingBeforeAudioFocusLoss: Boolean get() = audioPolicyHolder.wasPlayingBeforeAudioFocusLoss; set(v) { audioPolicyHolder.wasPlayingBeforeAudioFocusLoss = v }
    override var pauseOnDeviceMuteEnabled: Boolean get() = audioPolicyHolder.pauseOnDeviceMuteEnabled; set(v) { audioPolicyHolder.pauseOnDeviceMuteEnabled = v }
    override var deviceMutePlaybackRecoveryVolumePercent: Int get() = audioPolicyHolder.deviceMutePlaybackRecoveryVolumePercent; set(v) { audioPolicyHolder.deviceMutePlaybackRecoveryVolumePercent = v }
    override var wasAutoPausedByDeviceMute: Boolean get() = audioPolicyHolder.wasAutoPausedByDeviceMute; set(v) { audioPolicyHolder.wasAutoPausedByDeviceMute = v }
    internal var muteRecoveryObserver: ContentObserver? get() = audioPolicyHolder.muteRecoveryObserver; set(v) { audioPolicyHolder.muteRecoveryObserver = v }
    internal var lastDeviceMutePlaybackNoticeAtElapsedMs: Long get() = audioPolicyHolder.lastDeviceMutePlaybackNoticeAtElapsedMs; set(v) { audioPolicyHolder.lastDeviceMutePlaybackNoticeAtElapsedMs = v }
    internal var hasAudioFocus: Boolean get() = audioPolicyHolder.hasAudioFocus; set(v) { audioPolicyHolder.hasAudioFocus = v }
    override var resumeAfterOtherAppsEnabled: Boolean get() = audioPolicyHolder.resumeAfterOtherAppsEnabled; set(v) { audioPolicyHolder.resumeAfterOtherAppsEnabled = v }
    override var dataSaverSetting: moe.rukamori.archivetune.constants.DataSaver get() = audioPolicyHolder.dataSaverSetting; set(v) { audioPolicyHolder.dataSaverSetting = v }
    override val isDataSaving: Boolean get() = audioPolicyHolder.isDataSaving
    override var pausedForOthersAt: Long get() = audioPolicyHolder.pausedForOthersAt; set(v) { audioPolicyHolder.pausedForOthersAt = v }
    internal var resumeAfterOthersJob: Job? get() = audioPolicyHolder.resumeAfterOthersJob; set(v) { audioPolicyHolder.resumeAfterOthersJob = v }
    internal var otherAudioCallback: AudioManager.AudioPlaybackCallback? get() = audioPolicyHolder.otherAudioCallback; set(v) { audioPolicyHolder.otherAudioCallback = v }
    internal val autoStartOnBluetoothEnabled: Boolean get() = serviceLifecycle.autoStartOnBluetoothEnabled
    private var wakeLock: PowerManager.WakeLock? = null
    internal var audioRouteRecoveryJob: Job? get() = audioPolicyHolder.audioRouteRecoveryJob; set(v) { audioPolicyHolder.audioRouteRecoveryJob = v }
    internal var audiblePlaybackRecoveryJob: Job? get() = audioPolicyHolder.audiblePlaybackRecoveryJob; set(v) { audioPolicyHolder.audiblePlaybackRecoveryJob = v }
    internal var lastAudioOutputDeviceSignature: String? get() = audioPolicyHolder.lastAudioOutputDeviceSignature; set(v) { audioPolicyHolder.lastAudioOutputDeviceSignature = v }
    internal var lastAudioRouteRecoveryRealtimeMs: Long get() = audioPolicyHolder.lastAudioRouteRecoveryRealtimeMs; set(v) { audioPolicyHolder.lastAudioRouteRecoveryRealtimeMs = v }

    internal val serviceLifecycle: MusicServiceLifecycle by lazy {
        MusicServiceLifecycle(
            scope = scope,
            ioScope = ioScope,
            delegate = this,
        )
    }
    private val binder = MusicBinder()

    override lateinit var connectivityManager: ConnectivityManager
    override lateinit var connectivityObserver: NetworkConnectivityObserver
    override val isNetworkConnected = MutableStateFlow(false)
    val waitingForNetworkConnection: MutableStateFlow<Boolean> get() = playbackRecoveryEngine.waitingForNetworkConnection
    internal var networkStallRecoveryJob: Job? get() = playbackRecoveryEngine.networkStallRecoveryJob; set(value) { playbackRecoveryEngine.networkStallRecoveryJob = value }

    override val playbackRecoveryEngine: PlaybackRecoveryEngine by lazy {
        createPlaybackRecoveryEngine()
    }

    internal val audioQuality: AudioQuality get() = configCollector.audioQuality
    internal val preferredStreamClient: PlayerStreamClient get() = configCollector.preferredStreamClient
    internal val enableMemoryCache: Boolean get() = configCollector.enableMemoryCache
    internal val losslessUrlCache get() = playerEngineHolder.losslessUrlCache
    @Volatile override var isLowDataEnabled: Boolean = true
    internal val extractorPlaybackUrlCache get() = playerEngineHolder.extractorPlaybackUrlCache
    internal val remotePlaybackTrackingUrlCache get() = playerEngineHolder.remotePlaybackTrackingUrlCache
    internal val contentLengthCache get() = playerEngineHolder.contentLengthCache
    internal fun invalidatePlaybackUrlCache(mediaId: String) = playerEngineHolder.invalidatePlaybackUrlCache(mediaId)
    internal fun invalidateLosslessUrlCache(mediaId: String) = playerEngineHolder.invalidateLosslessUrlCache(mediaId)
    internal val streamingExtractionManager get() = playerEngineHolder.streamingExtractionManager
    internal val mediaOkHttpClient: OkHttpClient get() = playerEngineHolder.mediaOkHttpClient
    internal val extractorMediaOkHttpClient: OkHttpClient get() = playerEngineHolder.extractorMediaOkHttpClient

    internal var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null
    var queueOriginRoute: String? = null
    @Volatile
    internal var isInitializingQueue = false

    @Volatile
    override var isRestoringPersistentState = false

    @Volatile
    internal var isHydratingRestoredQueue = false
    internal val restoredQueueHydrationGeneration = AtomicLong(0L)
    internal var restoredQueueBackfillJob: Job? = null

    @Volatile
    internal var suppressAutoPlayback = false

    internal val discordHoldController = DiscordHoldController(this)
    internal val discordSyncOrchestrator by lazy { DiscordSyncOrchestrator(this, discordHoldController) }

    internal var pausedPresenceGate: PausedPresenceGate get() = discordHoldController.pausedPresenceGate; set(v) { discordHoldController.pausedPresenceGate = v }
    internal var discordServiceStopping: Boolean get() = discordSyncOrchestrator.discordServiceStopping; set(v) { discordSyncOrchestrator.discordServiceStopping = v }
    internal var lastPresenceToken: String? get() = discordSyncOrchestrator.lastPresenceToken; set(v) { discordSyncOrchestrator.lastPresenceToken = v }

    internal val playbackStreamRecoveryTracker = PlaybackStreamRecoveryTracker()
    internal val queuePersistenceStore: QueuePersistenceStore by lazy {
        createQueuePersistenceStore()
    }
    internal val historyCoordinator = moe.rukamori.archivetune.playback.history.ServicePlaybackHistoryCoordinator()
    internal val serverQueueSyncCoordinator = moe.rukamori.archivetune.playback.history.ServerQueueSyncCoordinator(this)

    override val currentMediaMetadata: MutableStateFlow<moe.rukamori.archivetune.models.MediaMetadata?> get() = configCollector.currentMediaMetadata
    override val queueRestoreCompleted = MutableStateFlow(false)
    val infiniteQueueLoading = MutableStateFlow(false)
    val previousQueueLoading = MutableStateFlow(false)
    internal var infiniteQueueJob: Job? = null
    override val playerInitialized = MutableStateFlow(false)
    override val currentSong: StateFlow<Song?> get() = configCollector.currentSong
    override val currentFormat: kotlinx.coroutines.flow.Flow<FormatEntity?> get() = configCollector.currentFormat

    override val normalizeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.normalizeFactor
    internal val audioNormalizationFactorCache: ConcurrentHashMap<String, Float> get() = audioPolicyHolder.audioNormalizationFactorCache
    override var audioNormalizationEnabled: Boolean get() = audioPolicyHolder.audioNormalizationEnabled; set(v) { audioPolicyHolder.audioNormalizationEnabled = v }
    override var playerVolume: MutableStateFlow<Float> get() = audioPolicyHolder.playerVolume; set(v) { audioPolicyHolder.playerVolume = v }
    internal val sleepTimerVolumeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.sleepTimerVolumeFactor
    override val audioFocusVolumeFactor: MutableStateFlow<Float> get() = audioPolicyHolder.audioFocusVolumeFactor
    internal var effectiveVolumeRampJob: Job? get() = audioPolicyHolder.effectiveVolumeRampJob; set(v) { audioPolicyHolder.effectiveVolumeRampJob = v }
    override var crossfadeEnabled = false
    override var automixEnabled = false
    override var automixTransitionPreset = "auto"
    internal var activeAutomixPlan: AutomixPlan? = null
    override var crossfadeDurationMs = 0L
    override var crossfadeGapless = false
    internal var crossfadeTriggerJob: Job? = null
    internal var upcomingAnalysisDebounceJob: Job? = null
    internal var activeCrossfadeScheduledKey: Pair<String, CrossfadeTarget>? = null
    internal var crossfadeJob: Job? = null
    internal var controller: DeckController get() = playerEngineHolder.controller; set(v) { playerEngineHolder.controller = v }
    val isControllerInitialized: Boolean get() = playerEngineHolder.isControllerInitialized
    val activeDeck: AudioDeck get() = playerEngineHolder.activeDeck
    val transitionDeck: AudioDeck? get() = playerEngineHolder.transitionDeck
    override var crossfadeConfig: CrossfadeConfig = CrossfadeConfig()

    override val secondaryCrossfadePlayer: ExoPlayer? get() = playerEngineHolder.secondaryCrossfadePlayer
    internal var secondaryCrossfadeTarget: CrossfadeTarget? get() = playerEngineHolder.secondaryCrossfadeTarget; set(v) { playerEngineHolder.secondaryCrossfadeTarget = v }

    internal var secondaryPreparationFailedMediaId: String? = null
    internal var hasPreparedSecondaryPlayer: Boolean = false
    private val isCrossfadingFlow = MutableStateFlow(false)
    internal var isCrossfading = false
        set(value) {
            field = value
            isCrossfadingFlow.value = value
        }
    internal var crossfadeHandoffInProgress = false
    internal var crossfadeBaseVolume = 1f
    internal var crossfadeIncomingBaseVolume = 1f
    internal var crossfadeProgress = 0f
    internal var crossfadePlaybackRequested = false
    internal val djFilterByPlayer: ConcurrentHashMap<ExoPlayer, DjFilterAudioProcessor> get() = playerEngineHolder.djFilterByPlayer
    val crossmixProcessorByPlayer: ConcurrentHashMap<ExoPlayer, CrossmixTransitionAudioProcessor>
        get() = playerEngineHolder.crossmixProcessorByPlayer

    fun crossmixProcessorFor(player: Player?): CrossmixTransitionAudioProcessor? =
        playerEngineHolder.crossmixProcessorFor(player)

    var transitionMode: TransitionMode = TransitionMode.OFF
        internal set

    var crossmixSettings: CrossmixSettings = CrossmixSettings.Default
        internal set

    lateinit var crossmixDirector: CrossmixDirector

    val isCrossmixDirectorInitialized: Boolean get() = ::crossmixDirector.isInitialized

    private val _crossmixStatus = MutableStateFlow<String?>(null)
    val crossmixStatus: StateFlow<String?> = _crossmixStatus.asStateFlow()

    val crossmixMixing = MutableStateFlow(false)

    val isMixing: StateFlow<Boolean> = crossmixMixing.asStateFlow()

    internal var listenBrainzJob: Job? = null

    internal data class StreamProcessingSnapshot(
        val isResampling: Boolean = false,
        val inRate: Int = 0,
        val outRate: Int = 0,
        val dithered: Boolean = false,
        val taps: Int = 0,
    )

    internal data class PipelineAnalyticsSnapshot(
        val decoderName: String = "",
        val decoderOutputLabel: String = "",
        val audioTrackEncodingLabel: String = "",
        val audioTrackSampleRateHz: Int = 0,
        val bufferMs: Int = 0,
        val bufferFrames: Int = 0,
        val isOffload: Boolean = false,
        val measuredBitrateKbps: Int? = null,
    )

    internal data class PlayerStreamTelemetry(
        val sourceFormat: Format? = null,
        val sinkFormat: Format? = null,
        val processing: StreamProcessingSnapshot = StreamProcessingSnapshot(),
        val pipeline: PipelineAnalyticsSnapshot = PipelineAnalyticsSnapshot(),
    )

    internal inner class DeckStreamInspector : StreamInspector, AnalyticsListener {
        @Volatile
        var owner: ExoPlayer? = null

        @Volatile
        var snapshot = PlayerStreamTelemetry()

        override fun onSourceFormatChanged(format: Format?) {
            snapshot = snapshot.copy(sourceFormat = format)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamSourceFormatFlow.value = format
                val mediaId = currentMediaMetadata.value?.id?.takeIf { it.isNotBlank() } ?: return
                val replayGainFactor = moe.rukamori.archivetune.playback.audio.LoudnessNormalizer.linearFactorFromFormat(format)
                if (replayGainFactor != null) {
                    moe.rukamori.archivetune.playback.audio.replayGainNormalizationCache[mediaId] = replayGainFactor
                    if (audioNormalizationEnabled && !audioNormalizationFactorCache.containsKey(mediaId)) {
                        normalizeFactor.value = replayGainFactor
                    }
                }
            }
        }

        override fun onSinkConfigured(format: Format) {
            snapshot = snapshot.copy(sinkFormat = format)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamSinkFormatFlow.value = format
            }
        }

        override fun onProcessing(resampler: SincResampler?, dithered: Boolean) {
            val proc = StreamProcessingSnapshot(
                isResampling = resampler != null,
                inRate = resampler?.inRate ?: 0,
                outRate = resampler?.outRate ?: 0,
                dithered = dithered,
                taps = resampler?.taps ?: 0,
            )
            snapshot = snapshot.copy(processing = proc)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamProcessingFlow.value = proc
            }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            val nextPipeline = snapshot.pipeline.copy(decoderName = decoderName)
            snapshot = snapshot.copy(pipeline = nextPipeline)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamPipelineFlow.value = nextPipeline
            }
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            val outLabel =
                if (format.sampleMimeType == MimeTypes.AUDIO_RAW) {
                    pcmEncodingLabel(format.pcmEncoding)
                } else {
                    null
                }
            if (!outLabel.isNullOrBlank()) {
                val nextPipeline = snapshot.pipeline.copy(decoderOutputLabel = outLabel)
                snapshot = snapshot.copy(pipeline = nextPipeline)
                if (isPlayerInitialized() && owner === localPlayer) {
                    streamPipelineFlow.value = nextPipeline
                }
            }
        }

        override fun onAudioTrackInitialized(
            eventTime: AnalyticsListener.EventTime,
            audioTrackConfig: AudioSink.AudioTrackConfig,
        ) {
            val bytesPerSample = pcmBytesPerSample(audioTrackConfig.encoding)
            val channelCount = Integer.bitCount(audioTrackConfig.channelConfig).coerceAtLeast(1)
            val bytesPerFrame = bytesPerSample * channelCount
            val frames = if (bytesPerFrame > 0) audioTrackConfig.bufferSize / bytesPerFrame else 0
            val bufferMs =
                if (frames > 0 && audioTrackConfig.sampleRate > 0) {
                    (frames * 1000L / audioTrackConfig.sampleRate).toInt()
                } else {
                    0
                }
            val encodingLabel = pcmEncodingLabel(audioTrackConfig.encoding).orEmpty()
            val nextPipeline =
                snapshot.pipeline.copy(
                    decoderOutputLabel = snapshot.pipeline.decoderOutputLabel.ifBlank { encodingLabel },
                    audioTrackEncodingLabel = encodingLabel,
                    audioTrackSampleRateHz = audioTrackConfig.sampleRate,
                    bufferMs = bufferMs,
                    bufferFrames = frames,
                    isOffload = audioTrackConfig.offload,
                )
            snapshot = snapshot.copy(pipeline = nextPipeline)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamPipelineFlow.value = nextPipeline
            }
        }

        override fun onMeasuredBitrateKbps(kbps: Int?) {
            val nextPipeline = snapshot.pipeline.copy(measuredBitrateKbps = kbps)
            if (nextPipeline == snapshot.pipeline) return
            snapshot = snapshot.copy(pipeline = nextPipeline)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamPipelineFlow.value = nextPipeline
            }
        }

        override fun onAudioDecoderReleased(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
        ) {
            val nextPipeline = snapshot.pipeline.copy(
                decoderName = "",
                decoderOutputLabel = "",
                measuredBitrateKbps = null,
            )
            snapshot = snapshot.copy(pipeline = nextPipeline)
            if (isPlayerInitialized() && owner === localPlayer) {
                streamPipelineFlow.value = nextPipeline
            }
        }
    }

    private val streamSourceFormatFlow = MutableStateFlow<Format?>(null)
    private val streamSinkFormatFlow = MutableStateFlow<Format?>(null)
    private val streamProcessingFlow = MutableStateFlow(StreamProcessingSnapshot())
    private val streamPipelineFlow = MutableStateFlow(PipelineAnalyticsSnapshot())
    private val playbackParametersFlow = MutableStateFlow(PlaybackParameters.DEFAULT)
    private val streamInspectorsByPlayer = ConcurrentHashMap<ExoPlayer, DeckStreamInspector>()

    internal fun createDeckStreamInspector(): DeckStreamInspector = DeckStreamInspector()

    internal fun registerStreamInspector(player: ExoPlayer, inspector: DeckStreamInspector) {
        inspector.owner = player
        streamInspectorsByPlayer[player] = inspector
        player.addAnalyticsListener(inspector)
    }

    internal fun unregisterStreamInspector(player: ExoPlayer) {
        val inspector = streamInspectorsByPlayer.remove(player)
        if (inspector != null) {
            inspector.owner = null
            runCatching { player.removeAnalyticsListener(inspector) }
        }
    }

    internal fun publishStreamTelemetry(player: ExoPlayer) {
        val snapshot = streamInspectorsByPlayer[player]?.snapshot ?: PlayerStreamTelemetry()
        streamSourceFormatFlow.value = snapshot.sourceFormat
        streamSinkFormatFlow.value = snapshot.sinkFormat
        streamProcessingFlow.value = snapshot.processing
        streamPipelineFlow.value = snapshot.pipeline
    }

    private val _audioSignalPath = MutableStateFlow(AudioSignalPathState())
    val audioSignalPath: StateFlow<AudioSignalPathState> = _audioSignalPath.asStateFlow()

    private val _transitionMarker = MutableStateFlow<TransitionMarker?>(null)
    val transitionMarker: StateFlow<TransitionMarker?> = _transitionMarker.asStateFlow()

    internal fun updateTransitionMarker(marker: TransitionMarker?) {
        val blocked = when (transitionMode) {
            TransitionMode.OFF -> true
            TransitionMode.CROSSMIX -> isCrossmixLogicallyBlocked() || isCrossfading
            TransitionMode.CROSSFADE, TransitionMode.AUTOMIX -> !crossfadeEnabled
        }
        _transitionMarker.value = if (blocked) null else marker?.takeIf { it.mediaId.isNotBlank() && it.positionMs > 0L }
    }

    internal fun isCrossmixLogicallyBlocked(): Boolean =
        !isPlayerInitialized() ||
            player.repeatMode == Player.REPEAT_MODE_ONE ||
            (castPlaybackRepository.screenState.value as? CastScreenState.Success)?.uiState?.isConnected == true ||
            sleepTimer.pauseWhenSongEnd.value

    fun testCrossmix() {
        if (::crossmixDirector.isInitialized) {
            crossmixDirector.testMix()
        }
    }
    internal var lyricsPreloadManager: LyricsPreloadManager? = null
    internal var streamPrefetcher: StreamPrefetcher? = null
    internal val placeholderLookahead by lazy { SpotifyPlaceholderLookahead(this) }
    internal lateinit var playerListeners: MusicServicePlayerListeners

    internal val secondaryCrossfadeListener: Player.Listener get() = playerListeners.secondaryCrossfadeListener

    override fun isAppInForeground(): Boolean {
        val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val appProcesses = activityManager.runningAppProcesses ?: return false
        return appProcesses.any { processInfo ->
            processInfo.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND &&
                processInfo.processName == packageName
        }
    }

    internal fun promptLoginRecovery(
        mediaId: String,
        targetUrl: String,
    ) {
        playbackRecoveryEngine.promptLoginRecovery(mediaId, targetUrl)
    }

    lateinit var sleepTimer: AdvancedSleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: Cache

    @Inject
    @DownloadCache
    override lateinit var downloadCache: Cache

    internal val registeredCacheKeys: MutableSet<String> get() = playbackRecoveryEngine.registeredCacheKeys

    internal val automixCacheListener: Cache.Listener by lazy {
        playbackRecoveryEngine.createAutomixCacheListener(
            tag = PlaybackConstants.TAG,
            flacCacheKeyPrefix = FLAC_CACHE_KEY_PREFIX,
        ) { cache, key, mediaId ->
            if (secondaryPreparationFailedMediaId == mediaId) {
                secondaryPreparationFailedMediaId = null
                scope.launch { scheduleCrossfade() }
            }
            if (cache !== playerCache && isFullyCached(cache, key)) {
                if (!TrackAnalyzer.hasCached(mediaId)) {
                    kickOffTrackAnalysis(mediaId)
                }
            }
        }
    }

    override var localPlayer: ExoPlayer get() = playerEngineHolder.localPlayer; internal set(value) { playerEngineHolder.localPlayer = value }
    override var player: Player get() = playerEngineHolder.player; internal set(value) { playerEngineHolder.player = value }

    internal fun transferAudioEffects(to: ExoPlayer) {
        playerEngineHolder.transferAudioEffects(to, audioEffectPlayerListener)
    }
    private lateinit var castPlaybackRepository: CastPlaybackRepository
    internal val mediaSession: MediaLibrarySession get() = serviceSessionHolder.mediaSession

    internal var isAudioEffectSessionOpened: Boolean get() = audioPolicyHolder.isAudioEffectSessionOpened; set(v) { audioPolicyHolder.isAudioEffectSessionOpened = v }
    internal var openedAudioSessionId: Int? get() = audioPolicyHolder.openedAudioSessionId; set(v) { audioPolicyHolder.openedAudioSessionId = v }
    val eqCapabilities: MutableStateFlow<EqCapabilities?> get() = audioPolicyHolder.eqCapabilities
    override val desiredEqSettings: MutableStateFlow<EqSettings> get() = audioPolicyHolder.desiredEqSettings
    internal var audioEffectsSessionId: Int? get() = audioPolicyHolder.audioEffectsSessionId; set(v) { audioPolicyHolder.audioEffectsSessionId = v }
    internal var audioEffectsInitializationJob: Job? get() = audioPolicyHolder.audioEffectsInitializationJob; set(v) { audioPolicyHolder.audioEffectsInitializationJob = v }
    internal var audioEffectsReady: Boolean get() = audioPolicyHolder.audioEffectsReady; set(v) { audioPolicyHolder.audioEffectsReady = v }
    internal var bassBoost: BassBoost? get() = audioPolicyHolder.bassBoost; set(v) { audioPolicyHolder.bassBoost = v }
    internal var virtualizer: Virtualizer? get() = audioPolicyHolder.virtualizer; set(v) { audioPolicyHolder.virtualizer = v }
    internal var loudnessEnhancer: LoudnessEnhancer? get() = audioPolicyHolder.loudnessEnhancer; set(v) { audioPolicyHolder.loudnessEnhancer = v }
    internal val audioEffectPlayerListener: Player.Listener get() = playerListeners.audioEffectPlayerListener

    override var scrobbleManager: moe.rukamori.archivetune.utils.ScrobbleManager? = null

    internal lateinit var widgetUpdater: MusicServiceWidgetUpdater

    val autoAddedMediaIds: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())

    internal var consecutivePlaybackErr: Int get() = playbackRecoveryEngine.consecutivePlaybackErrorCount; set(value) { playbackRecoveryEngine.consecutivePlaybackErr = value }

    val maxSafeGainFactor: Float get() = audioPolicyHolder.maxSafeGainFactor

    override val togetherSessionState: MutableStateFlow<moe.rukamori.archivetune.together.TogetherSessionState> get() = configCollector.togetherSessionState
    internal var togetherServer: moe.rukamori.archivetune.together.TogetherServer? get() = configCollector.togetherServer; set(v) { configCollector.togetherServer = v }
    internal var togetherOnlineHost: moe.rukamori.archivetune.together.TogetherOnlineHost? get() = configCollector.togetherOnlineHost; set(v) { configCollector.togetherOnlineHost = v }
    internal var togetherClient: moe.rukamori.archivetune.together.TogetherClient? get() = configCollector.togetherClient; set(v) { configCollector.togetherClient = v }
    internal var togetherBroadcastJob: Job? get() = configCollector.togetherBroadcastJob; set(v) { configCollector.togetherBroadcastJob = v }
    internal var togetherOnlineConnectJob: Job? get() = configCollector.togetherOnlineConnectJob; set(v) { configCollector.togetherOnlineConnectJob = v }
    internal var togetherClientEventsJob: Job? get() = configCollector.togetherClientEventsJob; set(v) { configCollector.togetherClientEventsJob = v }
    internal var togetherHeartbeatJob: Job? get() = configCollector.togetherHeartbeatJob; set(v) { configCollector.togetherHeartbeatJob = v }
    internal var togetherClock: moe.rukamori.archivetune.together.TogetherClock? get() = configCollector.togetherClock; set(v) { configCollector.togetherClock = v }
    internal var togetherSelfParticipantId: String? get() = configCollector.togetherSelfParticipantId; set(v) { configCollector.togetherSelfParticipantId = v }
    internal var togetherAuthorityParticipantId: String? get() = configCollector.togetherAuthorityParticipantId; set(v) { configCollector.togetherAuthorityParticipantId = v }
    internal var togetherLastAppliedQueueHash: String? get() = configCollector.togetherLastAppliedQueueHash; set(v) { configCollector.togetherLastAppliedQueueHash = v }
    internal var togetherIsOnlineSession: Boolean get() = configCollector.togetherIsOnlineSession; set(v) { configCollector.togetherIsOnlineSession = v }
    internal var togetherApplyingRemote: Boolean get() = configCollector.togetherApplyingRemote; set(v) { configCollector.togetherApplyingRemote = v }
    internal var togetherSuppressEchoUntilElapsedMs: Long get() = configCollector.togetherSuppressEchoUntilElapsedMs; set(v) { configCollector.togetherSuppressEchoUntilElapsedMs = v }
    internal var togetherLastAppliedRoomStateSentAtElapsedMs: Long get() = configCollector.togetherLastAppliedRoomStateSentAtElapsedMs; set(v) { configCollector.togetherLastAppliedRoomStateSentAtElapsedMs = v }
    internal var togetherLastRemoteAppliedPlayWhenReady: Boolean? get() = configCollector.togetherLastRemoteAppliedPlayWhenReady; set(v) { configCollector.togetherLastRemoteAppliedPlayWhenReady = v }
    internal var togetherLastRemoteAppliedIndex: Int get() = configCollector.togetherLastRemoteAppliedIndex; set(v) { configCollector.togetherLastRemoteAppliedIndex = v }
    internal var togetherLastSentControlAtElapsedMs: Long get() = configCollector.togetherLastSentControlAtElapsedMs; set(v) { configCollector.togetherLastSentControlAtElapsedMs = v }
    internal var togetherLastSentControlAction: moe.rukamori.archivetune.together.ControlAction? get() = configCollector.togetherLastSentControlAction; set(v) { configCollector.togetherLastSentControlAction = v }

    internal fun isTogetherApplyingRemote(): Boolean = configCollector.isTogetherApplyingRemote()
    internal val togetherHostId: String get() = configCollector.togetherHostId

    internal fun showTogetherParticipantNotification(participantName: String, joined: Boolean) =
        serviceSessionHolder.showTogetherParticipantNotification(this, participantName, joined)

    internal suspend fun getOrCreateTogetherClientId(): String = configCollector.getOrCreateTogetherClientId()

    internal val togetherCoordinator: ServiceTogetherCoordinator by lazy {
        ServiceTogetherCoordinator(
            configCollector = configCollector,
            playerProvider = { player },
            delegate = object : ServiceTogetherCoordinator.Delegate {
                override fun getString(resId: Int): String = this@MusicService.getString(resId)
                override fun showTogetherNotice(message: String, key: String?) = this@MusicService.showTogetherNotice(message, key)
                override fun playNext(items: List<MediaItem>) = this@MusicService.playNext(items)
                override fun addToQueue(items: List<MediaItem>) = this@MusicService.addToQueue(items)
                override var suppressAutoPlayback: Boolean
                    get() = this@MusicService.suppressAutoPlayback
                    set(value) { this@MusicService.suppressAutoPlayback = value }
                override var currentQueue: Queue
                    get() = this@MusicService.currentQueue
                    set(value) { this@MusicService.currentQueue = value }
                override var queueTitle: String?
                    get() = this@MusicService.queueTitle
                    set(value) { this@MusicService.queueTitle = value }
                override fun getPendingGuestControl(): TogetherPendingGuestControl? = togetherPendingGuestControl
                override fun clearPendingGuestControl() { togetherPendingGuestControl = null }
            },
        )
    }

    internal suspend fun applyHostControl(action: moe.rukamori.archivetune.together.ControlAction) =
        togetherCoordinator.applyHostControl(action)

    internal suspend fun applyHostAddTrack(track: moe.rukamori.archivetune.together.TogetherTrack, mode: moe.rukamori.archivetune.together.AddTrackMode) =
        togetherCoordinator.applyHostAddTrack(track, mode)

    internal suspend fun buildTogetherRoomState(sessionId: String, hostId: String): moe.rukamori.archivetune.together.TogetherRoomState =
        togetherCoordinator.buildTogetherRoomState(sessionId, hostId)

    internal suspend fun applyRemoteRoomState(state: moe.rukamori.archivetune.together.TogetherRoomState, force: Boolean = false) =
        togetherCoordinator.applyRemoteRoomState(state, force)

    internal fun ensureStartedAsForeground() = serviceLifecycle.ensureStartedAsForeground()
    internal fun promoteToStartedService() = serviceLifecycle.promoteToStartedService()
    internal fun cancelIdleStop() = serviceLifecycle.cancelIdleStop()
    internal fun hasResumablePlaybackNotification(): Boolean = serviceLifecycle.hasResumablePlaybackNotification()
    internal fun scheduleStopIfIdle() = serviceLifecycle.scheduleStopIfIdle()

    override fun onCreate() {
        super.onCreate()
        PlaybackDiagnostics.install(applicationContext)
        SpotifyPlaceholders.isOnline = { isNetworkConnected.value }
        SpotifyPlaybackResolver.attachDatabase(database)
        val timingStartNanos = if (com.ariya.music.BuildConfig.DEBUG) {
            val t = PlaybackTiming.nowNanos()
            PlaybackTiming.log("SERVICE_CREATE_START", startNanos = PlaybackTiming.processStartNanos.takeIf { it > 0L } ?: t)
            t
        } else 0L
        ProxyAuth.init()
        ensureScopesActive()
        if (
            dataStore.get(EnableDiscordRPCKey, true) &&
            (
                !dataStore.get(DiscordTokenKey, "").isNullOrBlank() ||
                    moe.rukamori.archivetune.discord.DiscordIpcPresenceClient.isAvailable(this)
            )
        ) {
            ensurePresenceManagerInternal(musicStart = false)
        }

        try {
            MusicServiceNotification.createNotificationChannels(
                context = this,
                notificationManager = getSystemService(NotificationManager::class.java),
            )
        } catch (e: Exception) {
            reportException(e)
        }

        audioOutputs.onRouteChanged = ::applyOutputRoute
        audioOutputs.preferUsb = dataStore.get(PreferUsbDacKey, false)
        audioOutputs.passthrough = dataStore.get(UsbPassthroughKey, false)
        audioOutputs.resampler = dataStore.get(HiFiResamplerKey, false)
        audioOutputs.start()
        audioPass.start()

        val currentDsdMode = java.util.concurrent.atomic.AtomicReference(
            DsdOutputMode.fromId(dataStore.get(DsdOutputModeKey, DsdOutputMode.NATIVE.id)),
        )
        DsdMedia3Extractor.defaultModeProvider = { currentDsdMode.get() }
        DsdMedia3Extractor.defaultUsbActiveProvider = {
            audioPass.engaged || getSystemService(android.media.AudioManager::class.java)?.let(UsbDacReader::usbOutput) != null
        }
        dataStore.data.map { DsdOutputMode.fromId(it[DsdOutputModeKey]) }
            .distinctUntilChanged()
            .collect(scope) { currentDsdMode.set(it) }

        val localDjFilter = DjFilterAudioProcessor()
        val localEqProcessor = equalizerController.createProcessor()
        val localRemixProcessor = RemixAudioProcessor()
        val localCrossmixProcessor = CrossmixTransitionAudioProcessor()
        val localInspector = createDeckStreamInspector()
        val localHapticsAnalyzer = musicHapticsController.createAnalyzer()
        playerListeners = createMusicServicePlayerListeners()
        localPlayer =
            ExoPlayer
                .Builder(applicationContext)
                .setMediaSourceFactory(createMediaSourceFactory())
                .setRenderersFactory(
                    createRenderersFactory(
                        djFilter = localDjFilter,
                        eqProcessor = localEqProcessor,
                        remixProcessor = localRemixProcessor,
                        crossmixProcessor = localCrossmixProcessor,
                        streamInspector = localInspector,
                        hapticsAnalyzer = localHapticsAnalyzer,
                    ),
                )
                .setLoadControl(createPrimaryLoadControl())
                .setTrackSelector(DefaultTrackSelector(applicationContext, SafeTrackSelectionFactory()))
                .setHandleAudioBecomingNoisy(false)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(
                    playbackAudioAttributes(),
                    false,
                ).setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .build()
                .apply {
                    addAnalyticsListener(PlaybackStatsListener(false, playerListeners))
                    addListener(playerListeners.audioEffectPlayerListener)
                    setOffloadEnabled(false)
                }
        registerStreamInspector(localPlayer, localInspector)
        musicHapticsController.registerPlayerTaps(localPlayer, listOf(localHapticsAnalyzer))
        musicHapticsController.bindToPlayer(localPlayer)
        djFilterByPlayer[localPlayer] = localDjFilter
        eqProcessorByPlayer[localPlayer] = localEqProcessor
        remixProcessorByPlayer[localPlayer] = localRemixProcessor
        crossmixProcessorByPlayer[localPlayer] = localCrossmixProcessor
        RemixEffectController.attach(localPlayer, localRemixProcessor)
        if (com.ariya.music.BuildConfig.DEBUG) {
            PlaybackTiming.log("PLAYER_CREATED", startNanos = timingStartNanos)
        }
        castPlaybackRepository = CastPlaybackRepositoryLocator.get(this)
        val basePlayer =
            castPlaybackRepository
                .createPlayer(
                    context = this,
                    localPlayer = localPlayer,
                    mediaItemResolver = CastMediaItemResolver(::resolveMediaItemForCast),
                )
        val initialDualForwardingPlayer = DualForwardingPlayer(basePlayer)
        val initialDeck = ExoDeck(player = localPlayer, djFilter = localDjFilter)
        controller =
            ExoDeckController(
                service = this,
                initialDeck = initialDeck,
                dualForwardingPlayer = initialDualForwardingPlayer,
            )
        player =
            initialDualForwardingPlayer.apply {
                addListener(playerListeners)
                sleepTimer = AdvancedSleepTimer(scope, this) { windDownFactor ->
                    sleepTimerVolumeFactor.value = windDownFactor
                    applyEffectiveVolumeImmediately()
                }
                addListener(sleepTimer)
                addListener(object : Player.Listener {
                    override fun onPositionDiscontinuity(
                        oldPosition: Player.PositionInfo,
                        newPosition: Player.PositionInfo,
                        reason: Int,
                    ) {
                        musicHapticsController.onPositionDiscontinuity()
                        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                            if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                                crossmixDirector.onUserSeek()
                            }
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        musicHapticsController.onIsPlayingChanged(isPlaying)
                    }

                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        musicHapticsController.onAudioSessionIdChanged(audioSessionId)
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (::mediaLibrarySessionCallback.isInitialized) {
                            mediaLibrarySessionCallback.downloadUtil.activePlayingMediaId = mediaItem?.mediaId
                        }
                        if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                            crossmixDirector.onItemChanged()
                            crossmixDirector.schedule()
                        }
                    }

                    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                        playbackParametersFlow.value = playbackParameters
                        if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                            crossmixDirector.onPlaybackParametersChanged()
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                            crossmixDirector.schedule()
                        }
                    }

                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                        if (::crossmixDirector.isInitialized && transitionMode == TransitionMode.CROSSMIX) {
                            crossmixDirector.schedule()
                        }
                    }
                })
            }
        playerInitialized.value = true
        crossmixDirector = CrossmixDirector(scope = scope, host = CrossmixHost())
        observeTransitionSettings()
        widgetUpdater =
            MusicServiceWidgetUpdater(
                service = this,
                player = player,
                scope = scope,
                loadWidgetInsights = loadWidgetInsightsUseCase,
            )

        sponsorBlockPlaybackController.attach(
            player = player,
            scope = scope,
            playbackSourceProvider = { mediaId ->
                actualPlaybackSources.value[mediaId] ?: currentPlaybackSource
            },
            isTransitionActive = {
                isCrossfading || crossfadeHandoffInProgress || (isControllerInitialized && controller.transitionDeck != null)
            },
        )

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        zeroVolumePlaybackObserver = ZeroVolumePlaybackObserver(
            context = applicationContext,
            audioManager = audioManager,
            isPauseOnZeroVolumeEnabled = { pauseOnDeviceMuteEnabled && !isTogetherGuestSession() },
            isPlaying = { isPlayerInitialized() && player.playWhenReady },
            onPausePlayback = { scope.launch { handleDeviceMuteStateChanged(false) } },
            onResumePlayback = { scope.launch { handleDeviceMuteStateChanged(false) } },
        ).also { it.register() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            audioManager.setAllowedCapturePolicy(android.media.AudioAttributes.ALLOW_CAPTURE_BY_ALL)
        }
        wakeLock =
            (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ArchiveTune:Playback")
                .also { it.setReferenceCounted(false) }
        setupAudioFocusRequest()

        mediaLibrarySessionCallback.apply {
            toggleLike = ::toggleLike
            toggleStartRadio = ::toggleStartRadio
            toggleLibrary = ::toggleLibrary
            moveInShuffleOrder = ::moveInShuffleOrderInternal
        }
        serviceSessionHolder.buildMediaLibrarySession(
            service = this,
            player = player,
            callback = mediaLibrarySessionCallback,
            scope = scope,
        )
        setMediaNotificationProvider(
            serviceSessionHolder.createNotificationProvider(this),
        )

        player.repeatMode = REPEAT_MODE_OFF

        serviceSessionHolder.initSessionTokenAndController(this, MusicService::class.java)

        connectivityManager = getSystemService()!!
        connectivityObserver = NetworkConnectivityObserver(this)

        if (!isBecomingNoisyRegistered) {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                android.content.IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            isBecomingNoisyRegistered = true
        }

        serviceLifecycle.onCreate()
        observeAudioRouteSettings()
        observeAudioPassSettings()
        observeAudioSignalPath()
        observeOemLyricsAndCard()
    }

    private fun observeOemLyricsAndCard() {
        if (!OriginOsMusicCard.isSupportedDevice() && !ColorOsLyrics.isSupportedDevice()) return
        val colorLyrics = ColorOsLyrics()
        combine(
            currentMediaMetadata,
            OriginOsMusicCard.playerLyrics,
        ) { meta, liveLyrics ->
            meta to liveLyrics
        }.collect(ioScope) { (meta, liveLyrics) ->
            if (meta == null) return@collect
            val lrc = liveLyrics?.takeIf { it.trackId == meta.id }?.let { OriginOsMusicCard.lrcOf(it.lines) }
                ?: runCatching { database.lyrics(meta.id).first()?.lyrics }.getOrNull()
                    ?.takeIf { it.contains("[") && it.contains("]") }
            val colorPayload = if (ColorOsLyrics.isSupportedDevice()) {
                val token = colorLyrics.select(meta)
                if (token != null) {
                    colorLyrics.accept(token, lrc)
                    colorLyrics.payload(meta)
                } else {
                    null
                }
            } else {
                null
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                if (::mediaLibrarySessionCallback.isInitialized && isPlayerInitialized()) {
                    val extras = android.os.Bundle()
                    if (OriginOsMusicCard.isSupportedDevice()) {
                        extras.putAll(
                            OriginOsMusicCard.sessionExtras(
                                mediaId = meta.id,
                                lrc = lrc,
                                shuffleEnabled = player.shuffleModeEnabled,
                                repeatMode = player.repeatMode,
                            ),
                        )
                    }
                    if (colorPayload != null) {
                        extras.putString(ColorOsLyrics.KEY, colorPayload)
                    }
                    runCatching { mediaSession.setSessionExtras(extras) }
                }
            }
        }
    }

    private fun observeAudioPassSettings() {
        val autoEqFlow = dataStore.data.map { readAutoEqSelection(it).resolved != null }.distinctUntilChanged()
        val labSound = combine(desiredEqSettings, autoEqFlow, RemixEffectController.settings) { eq, hasAutoEq, remix ->
            LabSound.of(eq, hasAutoEq, remix)
        }
        combine(dataStore.data, labSound, playerVolume) { prefs, lab, volume ->
            passBlockersOf(prefs, lab, volume)
        }.distinctUntilChanged()
            .collect(scope) { blockers ->
                _passBlockers.value = blockers
            }

        combine(dataStore.data, passBlockers) { prefs, blockers ->
            PassSettings(
                enabled = prefs[UsbPassthroughKey] ?: false,
                mode = prefs[AudioPassModeKey].toEnum(AudioPassMode.Default),
                blocked = blockers.isNotEmpty(),
                fixedVolume = prefs[AudioPassFixedVolumeKey] ?: false,
            )
        }.distinctUntilChanged().collect(scope) {
            audioPass.update(it.enabled, it.mode, it.blocked, it.fixedVolume)
            reconcileAudioOffload()
        }

        RemixEffectController.settings
            .map { it.isDefault }
            .distinctUntilChanged()
            .collect(scope) {
                reconcileAudioOffload()
            }
        dataStore.data
            .map { prefs ->
                MusicHapticsConfig(
                    enabled = prefs[MusicHapticsEnabledKey] ?: false,
                    mode = MusicHapticsMode.fromName(prefs[MusicHapticsModeKey]),
                    intensity = MusicHapticsIntensity.fromName(prefs[MusicHapticsIntensityKey]),
                    pauseOnBatterySaver = prefs[MusicHapticsPauseOnBatterySaverKey] ?: true,
                )
            }.distinctUntilChanged()
            .collect(scope) { cfg ->
                musicHapticsController.updateConfig(cfg)
            }
        playerVolume.collect(scope) { vol ->
            musicHapticsController.setAppVolume(vol)
        }
        audioPass.status.collect(scope) { status ->
            musicHapticsController.setUsbExclusiveModeActive(status is AudioPass.Status.Playing)
        }
    }

    private fun observeAudioRouteSettings() {
        desiredEqSettings
            .map { !it.bassBoostEnabled && !it.virtualizerEnabled && !it.outputGainEnabled }
            .distinctUntilChanged()
            .collect(scope) { floatOk ->
                audioOutputs.floatAllowed = floatOk
            }

        dataStore.data.map { it[PreferUsbDacKey] ?: false }.distinctUntilChanged().collect(scope) {
            audioOutputs.preferUsb = it
        }
        dataStore.data.map { it[UsbPassthroughKey] ?: false }.distinctUntilChanged().collect(scope) {
            audioOutputs.passthrough = it
        }
        dataStore.data.map { it[HiFiResamplerKey] ?: false }.distinctUntilChanged().collect(scope) {
            audioOutputs.resampler = it
        }
    }

    private fun observeAudioSignalPath() {
        val streamFlow = combine(
            streamSourceFormatFlow,
            streamSinkFormatFlow,
            streamProcessingFlow,
            currentFormat,
            streamPipelineFlow,
        ) { sourceFmt, sinkFmt, proc, dbFmt, pipeline ->
            SignalStreamTelemetry(sourceFmt, sinkFmt, proc, dbFmt, pipeline)
        }
        val routeFlow = combine(
            audioPass.status,
            audioOutputs.devices,
            audioOutputs.mixer,
            castPlaybackRepository.screenState,
        ) { passStatus, devices, mixer, castState ->
            val castUi = (castState as? CastScreenState.Success)?.uiState
            SignalRouteTelemetry(
                passStatus = passStatus,
                devices = devices,
                mixer = mixer,
                isCasting = castUi?.isConnected == true,
                castDeviceName = castUi?.device?.name.orEmpty(),
            )
        }
        val dspFlow = combine(
            desiredEqSettings,
            dataStore.data.map { readAutoEqSelection(it).resolved != null }.distinctUntilChanged(),
            RemixEffectController.settings,
            dataStore.data.map { it[AudioNormalizationKey] ?: true }.distinctUntilChanged(),
            isMixing,
        ) { eq, hasAutoEq, remix, normalizeAudio, mixing ->
            SignalDspTelemetry(eq, hasAutoEq, remix, normalizeAudio, mixing)
        }
        val dynamicFlow = combine(
            normalizeFactor,
            playbackParametersFlow,
            audioPolicyHolder.audioEffectSessionOpenFlow,
            currentMediaMetadata,
            actualPlaybackSources,
        ) { normFactor, params, effectsOpen, metadata, sourceMap ->
            SignalDynamicTelemetry(
                normalizeFactor = normFactor,
                speed = params.speed,
                pitch = params.pitch,
                isSystemEffectsOpen = effectsOpen,
                mediaId = metadata?.id,
                playbackSource = metadata?.id?.let { sourceMap[it] } ?: currentPlaybackSource,
            )
        }

        combine(streamFlow, routeFlow, dspFlow, dynamicFlow) { stream, route, dsp, dynamic ->
            buildAudioSignalPathState(stream, route, dsp, dynamic)
        }.collect(scope) { state ->
            _audioSignalPath.value = state
        }
    }

    private fun buildAudioSignalPathState(
        stream: SignalStreamTelemetry,
        route: SignalRouteTelemetry,
        dsp: SignalDspTelemetry,
        dynamic: SignalDynamicTelemetry,
    ): AudioSignalPathState {
        val dbFormat = stream.dbFormat
        val sourceFmt = stream.sourceFormat
        val sinkFmt = stream.sinkFormat
        val proc = stream.processing
        val pipeline = stream.pipeline

        val codec = dbFormat?.codecLabel()?.takeIf { it.isNotBlank() }
            ?: sourceFmt?.codecs?.takeIf { it.isNotBlank() }
            ?: sourceFmt?.sampleMimeType?.substringAfter("/")?.uppercase().orEmpty()
        val mimeType = dbFormat?.mimeType?.takeIf { it.isNotBlank() }
            ?: sourceFmt?.sampleMimeType.orEmpty()
        val measuredKbps = pipeline.measuredBitrateKbps?.takeIf { it > 0 }
        val bitrateBps = measuredKbps?.times(1000)
            ?: dbFormat?.bitrate?.takeIf { it > 0 }
            ?: sourceFmt?.bitrate?.takeIf { it > 0 }
            ?: 0
        val sourceRate = dbFormat?.sampleRate?.takeIf { it > 0 }
            ?: sourceFmt?.sampleRate?.takeIf { it > 0 }
            ?: sinkFmt?.sampleRate?.takeIf { it > 0 }
            ?: 0
        val sourceBits = dbFormat?.bitsPerSample?.takeIf { it > 0 }
            ?: bitDepthOfPcmEncoding(sourceFmt?.pcmEncoding)
        val sourceChannels = sourceFmt?.channelCount?.takeIf { it > 0 }
            ?: sinkFmt?.channelCount?.takeIf { it > 0 }
            ?: 0
        val isLossless = codec in LosslessCodecs ||
            mimeType.contains("flac", ignoreCase = true) ||
            mimeType.contains("alac", ignoreCase = true)
        val sourceProvider = when {
            dynamic.isLocal -> "Local Storage"
            dynamic.playbackSource == PlaybackSource.FLAC || isLossless -> {
                val url = dbFormat?.playbackUrl.orEmpty()
                if (url.contains("jiosaavn", ignoreCase = true) || url.contains("saavncdn", ignoreCase = true)) {
                    "JioSaavn"
                } else {
                    "Lossless"
                }
            }
            dynamic.mediaId != null -> "YouTube Music"
            else -> ""
        }
        val pcmKbps =
            if (isLossless && sourceBits > 0 && sourceRate > 0 && sourceChannels > 0) {
                sourceBits.toLong() * sourceRate.toLong() * sourceChannels.toLong() / 1000L
            } else {
                0L
            }

        val dolbyName = moe.rukamori.archivetune.playback.audio.DolbyCodec.nameFor(mimeType, codec)
        val dolbyUnplayable = moe.rukamori.archivetune.playback.audio.DolbyCodec.isUnplayable(mimeType, codec)
        val sourceStage = AudioSignalPathState.SourceStage(
            codec = dolbyName ?: codec,
            mimeType = mimeType,
            bitrateBps = bitrateBps,
            measuredBitrateKbps = measuredKbps,
            sampleRateHz = sourceRate,
            bitsPerSample = sourceBits,
            channels = sourceChannels,
            isLossless = isLossless,
            sourceProvider = sourceProvider,
            pcmKbps = pcmKbps,
            selectionDetail = if (dolbyUnplayable) "No Dolby AC-4 decoder on this device" else null,
        )

        val decoderRate = sinkFmt?.sampleRate?.takeIf { it > 0 } ?: sourceRate
        val decoderFloat = sinkFmt?.pcmEncoding == C.ENCODING_PCM_FLOAT ||
            pipeline.decoderOutputLabel == "Float32"
        val decoderBits = bitDepthOfPcmEncoding(sinkFmt?.pcmEncoding).takeIf { it > 0 } ?: 16
        val decoderChannels = sinkFmt?.channelCount?.takeIf { it > 0 } ?: sourceChannels
        val decoderStage = AudioSignalPathState.DecoderStage(
            sampleRateHz = decoderRate,
            bitDepth = decoderBits,
            isFloat = decoderFloat,
            channels = decoderChannels,
            decoderName = pipeline.decoderName.ifBlank {
                if (pipeline.isOffload) "Hardware offload" else ""
            },
            decoderOutputLabel = pipeline.decoderOutputLabel.ifBlank {
                if (decoderFloat) "Float32" else if (decoderBits > 0) "$decoderBits-bit PCM" else ""
            },
            isOffload = pipeline.isOffload,
        )

        val passStatus = route.passStatus
        val mixer = route.mixer
        val systemMixerRate =
            runCatching {
                audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            }.getOrNull() ?: 0
        val resamplerStage = when {
            passStatus is AudioPass.Status.Playing -> AudioSignalPathState.ResamplerStage(
                isActive = false,
                inputSampleRateHz = decoderRate,
                outputSampleRateHz = passStatus.sampleRate,
                resamplerType = AudioSignalPathState.ResamplerType.NONE,
                isDithered = false,
                isFloatOutput = decoderFloat,
            )
            proc.isResampling -> AudioSignalPathState.ResamplerStage(
                isActive = true,
                inputSampleRateHz = proc.inRate,
                outputSampleRateHz = proc.outRate,
                resamplerType = AudioSignalPathState.ResamplerType.SINC,
                isDithered = proc.dithered,
                isFloatOutput = !proc.dithered && (decoderFloat || audioOutputs.floatAllowed),
                filterTaps = proc.taps,
                stopbandDb = SincResampler.StopbandDb.toInt(),
            )
            else -> {
                val mixerRate = mixer?.sampleRate ?: audioOutputs.fixedOutputRate ?: systemMixerRate
                val androidResampling = mixerRate > 0 && decoderRate > 0 && mixerRate != decoderRate
                AudioSignalPathState.ResamplerStage(
                    isActive = androidResampling,
                    inputSampleRateHz = decoderRate,
                    outputSampleRateHz = if (mixerRate > 0) mixerRate else decoderRate,
                    resamplerType = if (androidResampling) {
                        AudioSignalPathState.ResamplerType.ANDROID_MIXER
                    } else {
                        AudioSignalPathState.ResamplerType.NONE
                    },
                    isDithered = proc.dithered,
                    isFloatOutput = decoderFloat,
                )
            }
        }

        val activeProcessors =
            AudioSignalPathState.activeProcessors(
                equalizerActive = equalizerController.isActive && eqProcessorByPlayer.isNotEmpty(),
                remixAttached = RemixEffectController.isAttached,
                reverbSupported = RemixEffectController.reverbSupported.value,
                virtualizerAvailable = virtualizer != null,
                bassBoostAvailable = bassBoost != null,
                loudnessEnhancerAvailable = loudnessEnhancer != null,
                remix = dsp.remix,
                eq = dsp.eq,
                isMixing = dsp.mixing,
                normalizeAudio = dsp.normalizeAudio,
                isPassPlaying = passStatus is AudioPass.Status.Playing,
            )
        val mediaId = dynamic.mediaId
        val hasMeasuredLoudness =
            stream.dbFormat?.let { it.perceptualLoudnessDb != null || it.loudnessDb != null } == true ||
                (mediaId != null && moe.rukamori.archivetune.playback.audio.replayGainNormalizationCache.containsKey(mediaId))
        val loudnessGainDb =
            if (!dsp.normalizeAudio) {
                null
            } else if (hasMeasuredLoudness && dynamic.normalizeFactor.isFinite() && dynamic.normalizeFactor > 0f) {
                (20f * log10(dynamic.normalizeFactor)).takeIf { it.isFinite() }
            } else if (abs(dynamic.normalizeFactor - 1f) > 0.002f && dynamic.normalizeFactor > 0f) {
                (20f * log10(dynamic.normalizeFactor)).takeIf { it.isFinite() }
            } else {
                null
            }
        val isFloatPcm = resamplerStage.isFloatOutput || decoderFloat
        val tempoAltered = abs(dynamic.speed - 1f) > 0.001f || abs(dynamic.pitch - 1f) > 0.001f
        val dspPcmLabel =
            when {
                resamplerStage.resamplerType == AudioSignalPathState.ResamplerType.SINC ->
                    if (resamplerStage.isFloatOutput) "Float32" else "16-bit PCM"
                decoderStage.decoderOutputLabel.isNotBlank() -> decoderStage.decoderOutputLabel
                isFloatPcm -> "Float32"
                else -> "16-bit PCM"
            }
        val dspStage = AudioSignalPathState.DspStage(
            activeProcessors = activeProcessors,
            isBitPerfect = activeProcessors.isEmpty() && !tempoAltered &&
                ((passStatus is AudioPass.Status.Playing && passStatus.exact) || mixer?.bitPerfect == true),
            pcmFormatLabel = dspPcmLabel,
            speed = dynamic.speed,
            pitch = dynamic.pitch,
            isNormalizationEnabled = dsp.normalizeAudio,
            loudnessGainDb = loudnessGainDb,
            isDithered = proc.dithered,
            isSystemEffectsOpen = dynamic.isSystemEffectsOpen,
            bufferMs = pipeline.bufferMs,
            bufferFrames = pipeline.bufferFrames,
        )

        val activeDevice = route.devices.firstOrNull { it.isActive }
        val deviceKind = when (activeDevice?.kind) {
            AudioOutputs.Kind.USB -> AudioSignalPathState.OutputDeviceKind.USB_DAC
            AudioOutputs.Kind.WIRED -> AudioSignalPathState.OutputDeviceKind.WIRED
            AudioOutputs.Kind.BLUETOOTH -> AudioSignalPathState.OutputDeviceKind.BLUETOOTH
            AudioOutputs.Kind.HDMI -> AudioSignalPathState.OutputDeviceKind.HDMI
            AudioOutputs.Kind.PHONE, null -> AudioSignalPathState.OutputDeviceKind.SPEAKER
        }
        val deviceName = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.device
            else -> activeDevice?.name?.takeIf { it.isNotBlank() } ?: mixer?.deviceName.orEmpty()
        }
        val outputRate = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.sampleRate
            else -> mixer?.sampleRate
                ?: pipeline.audioTrackSampleRateHz.takeIf { it > 0 }
                ?: resamplerStage.outputSampleRateHz
        }
        val outputBits = when (passStatus) {
            is AudioPass.Status.Playing -> passStatus.bits
            else -> bitDepthOfPcmEncoding(mixer?.encoding).takeIf { it > 0 }
                ?: if (resamplerStage.isFloatOutput) 32 else decoderBits
        }
        val outputFloat = passStatus !is AudioPass.Status.Playing &&
            (mixer?.encoding == C.ENCODING_PCM_FLOAT ||
                resamplerStage.isFloatOutput ||
                pipeline.audioTrackEncodingLabel == "Float32")
        val outputBitPerfect = (passStatus is AudioPass.Status.Playing && passStatus.exact) ||
            (mixer?.bitPerfect == true)
        val outputMode = if (outputBitPerfect) {
            AudioSignalPathState.OutputPathMode.BIT_PERFECT_MIXER
        } else {
            AudioSignalPathState.OutputPathMode.ANDROID_MIXER
        }
        val trackEncodingLabel = when (passStatus) {
            is AudioPass.Status.Playing -> "${passStatus.bits}-bit PCM"
            else -> pipeline.audioTrackEncodingLabel.ifBlank {
                if (outputFloat) "Float32" else "16-bit PCM"
            }
        }

        val outputStage = AudioSignalPathState.OutputDeviceStage(
            deviceName = deviceName,
            deviceKind = deviceKind,
            outputMode = outputMode,
            passStatus = passStatus,
            sampleRateHz = outputRate,
            bitDepth = outputBits,
            isFloat = outputFloat,
            isBitPerfect = outputBitPerfect,
            audioTrackEncodingLabel = trackEncodingLabel,
            mixerSampleRateHz = systemMixerRate,
            isCasting = route.isCasting,
            castDeviceName = route.castDeviceName,
        )

        return AudioSignalPathState(
            source = sourceStage,
            decoder = decoderStage,
            resampler = resamplerStage,
            dsp = dspStage,
            output = outputStage,
        )
    }

    private fun pcmEncodingLabel(encoding: Int): String? = when (encoding) {
        C.ENCODING_PCM_8BIT -> "8-bit PCM"
        C.ENCODING_PCM_16BIT -> "16-bit PCM"
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> "24-bit PCM"
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> "32-bit PCM"
        C.ENCODING_PCM_FLOAT -> "Float32"
        C.ENCODING_INVALID, Format.NO_VALUE -> null
        else -> null
    }

    private fun pcmBytesPerSample(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_8BIT -> 1
        C.ENCODING_PCM_16BIT -> 2
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
        else -> 0
    }

    private fun bitDepthOfPcmEncoding(encoding: Int?): Int = when (encoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT -> 16
        C.ENCODING_PCM_24BIT -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
        else -> 0
    }

    private data class SignalStreamTelemetry(
        val sourceFormat: Format?,
        val sinkFormat: Format?,
        val processing: StreamProcessingSnapshot,
        val dbFormat: FormatEntity?,
        val pipeline: PipelineAnalyticsSnapshot,
    )

    private data class SignalRouteTelemetry(
        val passStatus: AudioPass.Status,
        val devices: List<AudioOutputs.Device>,
        val mixer: AudioOutputs.Mixer?,
        val isCasting: Boolean = false,
        val castDeviceName: String = "",
    )

    private data class SignalDynamicTelemetry(
        val normalizeFactor: Float,
        val speed: Float,
        val pitch: Float,
        val isSystemEffectsOpen: Boolean,
        val mediaId: String?,
        val playbackSource: PlaybackSource,
    ) {
        val isLocal: Boolean get() = mediaId?.isLocalMediaId() == true
    }

    private data class SignalDspTelemetry(
        val eq: EqSettings,
        val hasAutoEq: Boolean,
        val remix: RemixSettings,
        val normalizeAudio: Boolean,
        val mixing: Boolean,
    )

    private companion object {
        val LosslessCodecs = setOf("FLAC", "ALAC", "WAV", "PCM", "AIFF")
    }
    internal fun ensureScopesActive() {
        if (!scopeJob.isActive) scopeJob = Job()
        if (!scope.isActive) scope = CoroutineScope(Dispatchers.Main + scopeJob)
        if (!ioScope.isActive) ioScope = CoroutineScope(Dispatchers.IO + scopeJob)
        startDiscordSyncWorker()
    }

    override fun cancelRestoredQueueHydration() {
        queuePersistenceStore.cancelRestoredQueueHydration()
        restoredQueueHydrationGeneration.incrementAndGet()
        restoredQueueBackfillJob?.cancel()
        restoredQueueBackfillJob = null
        isHydratingRestoredQueue = false
    }

    override fun ensurePresenceManager() = ensurePresenceManagerInternal(musicStart = true)

    internal fun calculateAudioNormalizationFactor(format: FormatEntity?, normalizeAudio: Boolean): Float =
        moe.rukamori.archivetune.playback.audio.calculateAudioNormalizationFactor(format, normalizeAudio)

    override fun resolveAudioNormalizationFactor(mediaId: String?, format: FormatEntity?, normalizeAudio: Boolean): Float =
        moe.rukamori.archivetune.playback.audio.resolveAudioNormalizationFactor(mediaId, format, normalizeAudio)

    override fun hasBluetoothConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    override fun registerBluetoothReceiver(receiver: BroadcastReceiver) {
        val filter = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(receiver, filter, RECEIVER_EXPORTED) else registerReceiver(receiver, filter)
    }

    override fun unregisterBluetoothReceiver(receiver: BroadcastReceiver) { runCatching { unregisterReceiver(receiver) } }

    internal fun forceRevivePlayback(): Boolean = playbackRecoveryEngine.forceRevivePlayback()
    internal fun evictMediaConnectionPools() = playerEngineHolder.evictMediaConnectionPools()

    override fun updateNotification() {
        serviceSessionHolder.updateNotification(
            context = this, player = player, mediaMetadata = currentMediaMetadata.value ?: player.currentMetadata,
            hasMetadata = currentMediaMetadata.value != null || player.currentMediaItem != null, isLiked = currentSong.value?.song?.liked == true,
        )
    }

    fun refreshPlaybackNotification() {
        serviceSessionHolder.refreshPlaybackNotification(
            context = this, player = player, mediaMetadata = currentMediaMetadata.value ?: player.currentMetadata,
            hasMetadata = currentMediaMetadata.value != null || player.currentMediaItem != null, isLiked = currentSong.value?.song?.liked == true,
            onUpdateNotification = ::onUpdateNotification,
        )
    }

    private val activeRecoveryJobs = ConcurrentHashMap<String, Job>()

    internal suspend fun recoverSong(mediaId: String, playbackData: YTPlayerUtils.PlaybackData? = null) {
        val currentJob = currentCoroutineContext()[Job]
        if (currentJob == null) {
            playbackRecoveryEngine.recoverSong(mediaId, playbackData)
            return
        }
        while (true) {
            val existing = activeRecoveryJobs.putIfAbsent(mediaId, currentJob)
            if (existing == null) break
            if (existing.isActive) return
            activeRecoveryJobs.remove(mediaId, existing)
        }
        try {
            playbackRecoveryEngine.recoverSong(mediaId, playbackData)
        } finally {
            activeRecoveryJobs.remove(mediaId, currentJob)
        }
    }

    fun playQueue(queue: Queue, playWhenReady: Boolean = true) = playQueueInternal(queue, playWhenReady)
    fun startRadioSeamlessly() = startRadioSeamlesslyInternal()
    fun clearQueue() = clearQueueInternal()
    fun onInfiniteQueueDisabled() = onInfiniteQueueDisabledInternal()
    fun onInfiniteQueueEnabled() = onInfiniteQueueEnabledInternal()
    fun requestQueuePagination() {
        playerListeners.triggerPagination(isPlaybackEnded = false)
    }
    fun requestPreviousQueuePage(): Boolean = playerListeners.triggerBackwardPagination()
    fun hasPreviousQueuePage(): Boolean {
        val queue = currentQueue as? SpotifyQueue ?: return false
        return queue.hasPreviousPage() || playerListeners.hasPendingBackwardBatch()
    }
    fun stopAndClearPlayback(clearPersistentState: Boolean = false) = stopAndClearPlaybackInternal(clearPersistentState)
    fun playNext(items: List<MediaItem>) = playNextInternal(items)
    fun addToQueue(items: List<MediaItem>) = addToQueueInternal(items)
    fun playFromVoiceSearch(query: String) = playFromVoiceSearchInternal(query)
    internal fun toggleLibrary() = toggleLibraryInternal()
    fun toggleLike() = toggleLikeInternal()
    fun toggleDislike(songId: String) = toggleDislikeInternal(songId)
    fun setDislike(songId: String, disliked: Boolean) = setDislikeInternal(songId, disliked)
    fun markArtistAsAi(artistId: String?, artistName: String) = markArtistAsAiInternal(artistId, artistName)
    fun unmarkArtistAsAi(artistId: String?, artistName: String) = unmarkArtistAsAiInternal(artistId, artistName)
    fun toggleStartRadio() = toggleStartRadioInternal()

    internal fun decodeBandLevelsMb(raw: String?): List<Int> = audioPolicyHolder.decodeBandLevelsMb(raw)
    internal fun encodeBandLevelsMb(levelsMb: List<Int>): String = audioPolicyHolder.encodeBandLevelsMb(levelsMb)
    fun applyEqFlatPreset() = audioPolicyHolder.applyEqFlatPreset()
    fun applySystemEqPreset(presetIndex: Int) = audioPolicyHolder.applySystemEqPreset(presetIndex)

    internal fun isCurrentPlaybackItemLocal(currentMediaMetadata: MediaMetadata): Boolean =
        currentSong.value?.song?.isLocal == true || currentMediaMetadata.id.trim().isLocalMediaId() || player.currentMediaItem?.localConfiguration?.uri?.shouldBypassPlayerCache() == true

    internal fun onPlayerError(error: PlaybackException) = playbackRecoveryEngine.onPlayerError(error)

    internal suspend fun handlePresenceAndListenBrainz(
        mediaId: String?, mediaMetadata: MediaMetadata?, durationMs: Long, positionMs: Long, reason: String,
    ) = handlePresenceAndListenBrainzInternal(mediaId, mediaMetadata, durationMs, positionMs, reason)

    override fun updateAudioOffload(enabled: Boolean) {
        val passEngaged = audioPass.engaged
        val eq = desiredEqSettings.value
        val hasSessionEffects = eq.bassBoostEnabled || eq.virtualizerEnabled || eq.outputGainEnabled
        val hasDspEffects = equalizerController.isActive || !RemixEffectController.settings.value.isDefault || hasSessionEffects
        playerEngineHolder.updateAudioOffload(enabled && !hasDspEffects, crossfadeEnabled, passEngaged)
    }

    internal fun reconcileAudioOffload() {
        val offloadPref = dataStore.get(AudioOffload, false)
        val skipSilence = dataStore.get(SkipSilenceKey, false)
        val transitionBlocksOffload = crossfadeEnabled || transitionMode == TransitionMode.CROSSMIX
        updateAudioOffload(offloadPref && !transitionBlocksOffload && !skipSilence)
    }

    internal fun reattachRemixController(targetPlayer: ExoPlayer) {
        val processor = remixProcessorByPlayer[targetPlayer] ?: return
        RemixEffectController.attach(targetPlayer, processor)
    }

    internal fun updateWakeLock() = serviceLifecycle.updateWakeLock()

    override fun acquireWakeLock() {
        runCatching { wakeLock?.acquire() }
    }

    override fun releaseWakeLock() {
        runCatching { wakeLock?.release() }
    }

    override fun isWakeLockHeld(): Boolean = wakeLock?.isHeld == true

    private fun createPrimaryLoadControl(): androidx.media3.exoplayer.LoadControl = playerEngineHolder.createPrimaryLoadControl()

    internal fun createCrossfadeLoadControl(): DefaultLoadControl = playerEngineHolder.createCrossfadeLoadControl()

    internal fun createRenderersFactory(
        djFilter: DjFilterAudioProcessor,
        eqProcessor: CustomEqualizerAudioProcessor,
        remixProcessor: RemixAudioProcessor? = null,
        crossmixProcessor: CrossmixTransitionAudioProcessor? = null,
        streamInspector: StreamInspector? = null,
        hapticsAnalyzer: moe.rukamori.archivetune.playback.haptics.MusicHapticsAnalyzer? = null,
    ) = playerEngineHolder.createRenderersFactory(
        context = this,
        djFilter = djFilter,
        eqProcessor = eqProcessor,
        remixProcessor = remixProcessor,
        audioOutputs = audioOutputs,
        audioPass = audioPass,
        crossmixProcessor = crossmixProcessor,
        streamInspector = streamInspector,
        hapticsAnalyzer = hapticsAnalyzer,
    )

    internal fun djFilterFor(player: ExoPlayer?): DjFilterAudioProcessor? = playerEngineHolder.djFilterFor(player)

    internal fun resetDjFilters(vararg players: ExoPlayer?) {
        playerEngineHolder.resetDjFilters(*players)
    }

    internal fun handlePlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) = PlaybackHistoryStore(this).handlePlaybackStatsReady(eventTime, playbackStats)

    internal fun currentPresenceSong(): Song? =
        resolvePresenceSong(
            dbSong = currentSong.value,
            mediaMetadata = player.currentMetadata,
            durationMs = player.duration,
        )

    internal fun createTransientSongFromMedia(media: MediaMetadata): Song =
        moe.rukamori.archivetune.playback.discord.createTransientSongFromMedia(media)

    override fun onDestroy() {
        if (::mediaLibrarySessionCallback.isInitialized) {
            mediaLibrarySessionCallback.downloadUtil.activePlayingMediaId = null
        }
        unregisterOtherAudioCallback()
        zeroVolumePlaybackObserver?.unregister()
        zeroVolumePlaybackObserver = null
        musicHapticsController.release()
        RemixEffectController.detach()
        remixProcessorByPlayer.clear()
        if (::crossmixDirector.isInitialized) {
            crossmixDirector.release()
        }
        audioOutputs.release()
        audioPass.release()
        if (isBecomingNoisyRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            isBecomingNoisyRegistered = false
        }
        SpotifyPlaceholders.isOnline = { true }
        sponsorBlockPlaybackController.detach()
        serviceLifecycle.onDestroy {
            super.onDestroy()
        }
    }

    override fun onBind(intent: Intent?): android.os.IBinder? =
        serviceLifecycle.onBind(intent, super.onBind(intent))

    override fun onUnbind(intent: Intent?): Boolean {
        serviceLifecycle.onUnbind(intent)
        return super.onUnbind(intent)
    }

    override fun onRebind(intent: Intent?) {
        serviceLifecycle.onRebind(intent)
        super.onRebind(intent)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        serviceLifecycle.onTaskRemoved(rootIntent)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession =
        serviceLifecycle.onGetSession(controllerInfo)

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val result = serviceLifecycle.onStartCommand(intent, flags, startId) {
            super.onStartCommand(intent, flags, startId)
        }
        when (intent?.action) {
            moe.rukamori.archivetune.widget.remote.StyledNowPlayingWidget.ACTION_LIKE -> toggleLike()
            moe.rukamori.archivetune.widget.remote.StyledNowPlayingWidget.ACTION_PLAY_IDS -> playWidgetSongs(intent)
            moe.rukamori.archivetune.widget.remote.StyledNowPlayingWidget.ACTION_SHUFFLE_LIKED -> playShuffledLiked()
        }
        return result
    }

    /** A Music Hub row tap: play the tapped songs from the first, in place. */
    private fun playWidgetSongs(intent: Intent) {
        val ids = intent.getStringArrayExtra(moe.rukamori.archivetune.widget.remote.HubWidgets.EXTRA_IDS) ?: return
        val titles = intent.getStringArrayExtra(moe.rukamori.archivetune.widget.remote.HubWidgets.EXTRA_TITLES).orEmpty()
        val artists = intent.getStringArrayExtra(moe.rukamori.archivetune.widget.remote.HubWidgets.EXTRA_ARTISTS).orEmpty()
        val thumbs = intent.getStringArrayExtra(moe.rukamori.archivetune.widget.remote.HubWidgets.EXTRA_THUMBS).orEmpty()
        val items = ids.indices.map { i ->
            moe.rukamori.archivetune.models.MediaMetadata(
                id = ids[i],
                title = titles.getOrNull(i).orEmpty(),
                artists = artists.getOrNull(i).orEmpty().split(", ").filter { it.isNotBlank() }
                    .map { moe.rukamori.archivetune.models.MediaMetadata.Artist(id = null, name = it) },
                duration = 0,
                thumbnailUrl = thumbs.getOrNull(i)?.takeIf { it.isNotBlank() },
            ).toMediaItem()
        }
        if (items.isEmpty()) return
        player.setMediaItems(items)
        player.prepare()
        player.play()
    }

    private fun playShuffledLiked() {
        ioScope.launch {
            val liked = runCatching { database.likedSongsByCreateDateAscUnion().first() }.getOrNull().orEmpty()
            if (liked.isEmpty()) return@launch
            val items = liked.shuffled().map { it.toMediaItem() }
            scope.launch {
                player.setMediaItems(items)
                player.prepare()
                player.play()
            }
        }
    }

    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean,
    ) {
        serviceLifecycle.onUpdateNotification(session, startInForegroundRequired) { keepInForeground ->
            try {
                super.onUpdateNotification(session, keepInForeground)
            } catch (e: IllegalStateException) {
                reportException(e)
            } catch (e: Exception) {
                reportException(e)
            }
        }
    }

    override val dataStore: DataStore<Preferences> get() = (this as Context).dataStore

    override val serviceBinder: IBinder get() = binder

    override val mediaLibrarySession: MediaLibrarySession get() = mediaSession

    override fun computeEffectivePlayerVolume(volume: Float, factor: Float, focus: Float): Float = this.calculateEffectivePlayerVolume(volume, factor, focus)
    override fun applyEffectiveVolume(volume: Float) = this.updateEffectiveVolume(volume)
    override fun updateCurrentMediaMetadata(metadata: MediaMetadata?) { currentMediaMetadata.value = metadata }
    override fun dispatchDiscordSync(reason: String, force: Boolean) = this.requestDiscordSync(reason = reason, force = force)
    override fun handleMediaNotificationDismissedWhilePausedInBackground() {
        pausedPresenceGate = PausedPresenceGate.HiddenByNotificationDismiss
        requestDiscordSync(reason = "notification_dismissed_while_paused_background", force = true)
    }

    override fun initLyricsPreloadManager() {
        lyricsPreloadManager = LyricsPreloadManager(context = this, database = database, networkConnectivity = connectivityObserver, lyricsHelper = lyricsHelper)
    }

    override fun parseEqSettings(prefs: Preferences): EqSettings = this.readEqSettingsFromPrefs(prefs)
    override fun applyEqSettings(settings: EqSettings) = this.applyEqSettingsToEffects(settings)
    override fun parseAutoEqProfile(prefs: Preferences): ParametricEQ? = readAutoEqSelection(prefs).resolved?.eq
    override fun applyAutoEqProfile(profile: ParametricEQ?) = this.applyAutoEqProfileToEffects(profile)
    override fun onDeviceMuteChanged() = this.handleDeviceMuteStateChanged(playbackRequestedWhileMuted = false)
    override fun removeMuteRecoveryObserver() = this.unregisterMuteRecoveryObserver()
    override fun schedulePlayerCrossfade() = this.scheduleCrossfade()
    override fun cancelPlayerCrossfade(resetVolume: Boolean, resetPauseAtEnd: Boolean) = this.cancelCrossfade(resetVolume = resetVolume, resetPauseAtEnd = resetPauseAtEnd)
    override fun registerCacheListener(key: String) = this.registerCacheListenerForKey(key)
    override suspend fun performTrimPlayerCache(limitBytes: Long) = playbackRecoveryEngine.trimPlayerCacheToBytes(limitBytes)
    override fun createScrobbleManager(minSongDuration: Int, scrobbleDelayPercent: Float, scrobbleDelaySeconds: Int): moe.rukamori.archivetune.utils.ScrobbleManager =
        moe.rukamori.archivetune.utils.ScrobbleManager(ioScope, minSongDuration = minSongDuration, scrobbleDelayPercent = scrobbleDelayPercent, scrobbleDelaySeconds = scrobbleDelaySeconds)

    override suspend fun restorePersistentState() {
        val persistedQueue = readPersistentObject<PersistQueue>(QueuePersistenceStore.PERSISTENT_QUEUE_FILE)
        val persistedPlayerState = readPersistentObject<PersistPlayerState>(QueuePersistenceStore.PERSISTENT_PLAYER_STATE_FILE)
        if (persistedQueue != null || persistedPlayerState != null) isRestoringPersistentState = true
        var restoredQueue = false
        try {
            persistedQueue?.let { queue -> restorePersistentQueue(queue); restoredQueue = true }
            persistedPlayerState?.let { playerState -> restorePersistentPlayerState(playerState, restoredQueue) }
        } finally {
            isRestoringPersistentState = false
        }
    }

    override fun clearQueuePersistenceFiles() = this.clearPersistedQueueFiles()
    override fun triggerServerQueueSyncOnStartup() = serverQueueSyncCoordinator.scheduleSyncIfIdle(reason = "startup", forceCheck = true)
    fun onAppForegrounded() = serverQueueSyncCoordinator.scheduleSyncIfIdle(reason = "foreground")
    override suspend fun saveQueueToStorage() = this.saveQueueToDisk(immediate = true)
    override fun startForegroundPlaybackService(): Boolean = serviceSessionHolder.startForegroundPlaybackService(this)
    override fun stopForegroundService() = serviceSessionHolder.stopForegroundService(this)
    override fun stopSelfService() = stopSelf()
    override fun startSelfService() { runCatching { startService(Intent(this, MusicService::class.java)) }.onFailure { reportException(it) } }
    override fun registerAudioDeviceCallback() = audioPolicyHolder.registerAudioDeviceCallback(mainLooper, currentAudioOutputDeviceSignature())
    override fun unregisterAudioDeviceCallback() = audioPolicyHolder.unregisterAudioDeviceCallback()
    override fun cancelStreamPrefetch() = this.cancelPrefetch()
    override fun setDiscordServiceStopping(stopping: Boolean) { discordServiceStopping = stopping }
    override fun cancelEffectiveVolumeRamp() = audioPolicyHolder.cancelEffectiveVolumeRamp()
    override fun cancelAudioRouteRecovery() = audioPolicyHolder.cancelAudioRouteRecovery()
    override suspend fun stopTogether() = stopTogetherInternal()
    override fun abandonPlaybackAudioFocus() = this.abandonAudioFocus()
    override fun releaseServiceAudioEffects() = this.releaseAudioEffects()
    override fun releaseReserveAndTransitionDecks() = playerEngineHolder.releaseReserveAndTransitionDecks()
    override fun removeDjFilterFromLocalPlayer() = playerEngineHolder.removeDjFilterFromLocalPlayer()
    override fun removePlayerListeners() {
        localPlayer.removeListener(playerListeners.audioEffectPlayerListener)
        player.removeListener(playerListeners)
        player.removeListener(sleepTimer)
    }

    override fun releasePlayer() = playerEngineHolder.releasePlayer()
    override fun releaseAllCacheListeners() = this.unregisterAllCacheListeners()
    override fun cancelScopeJob() = scopeJob.cancel()
    override fun isTogetherHostSessionActive(): Boolean = configCollector.isTogetherHostSessionActive()
    override fun isTogetherSessionIdle(): Boolean = configCollector.isTogetherSessionIdle()
    override fun resetTogetherSessionState() = configCollector.resetTogetherSessionState()
    override fun isTogetherGuestSessionActive(): Boolean = this.isTogetherGuestSession()
    override fun stopAndClearPlaybackSession(clearPersistentState: Boolean) = this.stopAndClearPlayback(clearPersistentState)

    // ── Widget Support ────────────────────────────────────────────────────────────

    private fun observeTransitionSettings() {
        dataStore.data.map { prefs ->
            val mode = prefs[TransitionModeKey]?.let { runCatching { TransitionMode.valueOf(it) }.getOrNull() } ?: TransitionMode.OFF
            val length = prefs[CrossmixLengthKey]?.let { runCatching { CrossmixLength.valueOf(it) }.getOrNull() } ?: CrossmixLength.MEDIUM
            val tempo = prefs[CrossmixTempoKey]?.let { runCatching { CrossmixTempoMatch.valueOf(it) }.getOrNull() } ?: CrossmixTempoMatch.FULL
            val styleRaw = prefs[CrossmixStyleKey]
            val style = if (styleRaw == null || styleRaw == CrossmixStyleAuto) null else runCatching { CrossmixStyle.valueOf(styleRaw) }.getOrNull()
            val stunts = prefs[CrossmixStuntsKey] ?: true
            val alwaysMix = prefs[CrossmixAlwaysMixKey] ?: true
            mode to CrossmixSettings(length, tempo, style, stunts, alwaysMix)
        }.distinctUntilChanged()
            .collect(scope) { (mode, settings) ->
                transitionMode = mode
                crossmixSettings = settings
                updateTransitionMarker(null)
                when (mode) {
                    TransitionMode.CROSSMIX -> {
                        crossfadeEnabled = false
                        automixEnabled = false
                        cancelPlayerCrossfade(resetVolume = true, resetPauseAtEnd = true)
                        crossmixDirector.onSettingsChanged()
                    }
                    TransitionMode.CROSSFADE, TransitionMode.AUTOMIX -> {
                        crossmixDirector.release()
                        _crossmixStatus.value = null
                        crossfadeEnabled = true
                        automixEnabled = (mode == TransitionMode.AUTOMIX)
                        scheduleCrossfade()
                    }
                    TransitionMode.OFF -> {
                        crossmixDirector.release()
                        _crossmixStatus.value = null
                        crossfadeEnabled = false
                        automixEnabled = false
                        cancelPlayerCrossfade(resetVolume = true, resetPauseAtEnd = true)
                    }
                }
            }
    }

    private inner class CrossmixHost : CrossmixDirector.Host {
        override val currentPlayer: ExoPlayer get() = localPlayer

        override fun processorFor(player: Player): CrossmixTransitionAudioProcessor? =
            playerEngineHolder.crossmixProcessorFor(player)

        override fun createIncoming(index: Int, positionMs: Long, parameters: PlaybackParameters): ExoPlayer {
            val incomingDjFilter = DjFilterAudioProcessor()
            val incomingEqProcessor = equalizerController.createProcessor()
            val incomingRemixProcessor = RemixEffectController.createProcessor()
            val incomingCrossmixProcessor = CrossmixTransitionAudioProcessor()
            val incomingInspector = createDeckStreamInspector()
            val incomingHapticsAnalyzer = musicHapticsController.createAnalyzer()
            val incoming = ExoPlayer
                .Builder(applicationContext)
                .setMediaSourceFactory(createMediaSourceFactory())
                .setRenderersFactory(
                    createRenderersFactory(
                        djFilter = incomingDjFilter,
                        eqProcessor = incomingEqProcessor,
                        remixProcessor = incomingRemixProcessor,
                        crossmixProcessor = incomingCrossmixProcessor,
                        streamInspector = incomingInspector,
                        hapticsAnalyzer = incomingHapticsAnalyzer,
                    ),
                )
                .setLoadControl(createPrimaryLoadControl())
                .setTrackSelector(DefaultTrackSelector(applicationContext, SafeTrackSelectionFactory()))
                .setHandleAudioBecomingNoisy(false)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(playbackAudioAttributes(), false)
                .setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .build()
                .apply {
                    setOffloadEnabled(false)
                }
            musicHapticsController.registerPlayerTaps(incoming, listOf(incomingHapticsAnalyzer))
            registerStreamInspector(incoming, incomingInspector)
            djFilterByPlayer[incoming] = incomingDjFilter
            eqProcessorByPlayer[incoming] = incomingEqProcessor
            remixProcessorByPlayer[incoming] = incomingRemixProcessor
            crossmixProcessorByPlayer[incoming] = incomingCrossmixProcessor

            val queueItems = (0 until player.mediaItemCount).mapNotNull {
                runCatching { player.getMediaItemAt(it) }.getOrNull()
            }
            incoming.setMediaItems(queueItems, index.coerceIn(0, (queueItems.size - 1).coerceAtLeast(0)), positionMs)
            incoming.repeatMode = localPlayer.repeatMode
            incoming.shuffleModeEnabled = localPlayer.shuffleModeEnabled
            runCatching { incoming.setShuffleOrder(localPlayer.shuffleOrder) }
            incoming.playbackParameters = parameters
            incoming.volume = localPlayer.volume
            incoming.playWhenReady = false
            return incoming
        }

        override fun promote(incoming: ExoPlayer, outgoing: ExoPlayer) {
            outgoing.pauseAtEndOfMediaItems = true

            transferAudioEffects(incoming)
            incoming.repeatMode = outgoing.repeatMode
            incoming.shuffleModeEnabled = outgoing.shuffleModeEnabled
            runCatching { incoming.setShuffleOrder(outgoing.shuffleOrder) }

            localPlayer = incoming
            reattachRemixController(incoming)
            reconcileAudioEffectSession()
            publishStreamTelemetry(incoming)
            playerEngineHolder.dualForwardingPlayer.attachPlayer(incoming)

            val exoDeckController = controller as? ExoDeckController
            if (exoDeckController != null) {
                val filter = djFilterFor(incoming) ?: DjFilterAudioProcessor()
                exoDeckController.promoteDeck(incoming, filter)
            }

            applyEffectiveVolumeImmediately()

            incoming.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (!crossmixDirector.isTransitioning) {
                        incoming.removeListener(this)
                        return
                    }
                    if (isPlaying) {
                        val finished = outgoing.playbackState == Player.STATE_ENDED ||
                            (outgoing.duration > 0 && outgoing.currentPosition >= outgoing.duration - 250)
                        if (!finished && !outgoing.playWhenReady) outgoing.play()
                    } else {
                        if (outgoing.playWhenReady) outgoing.pause()
                    }
                }
            })

            currentMediaMetadata.value = incoming.currentMetadata
            if (transitionMode == TransitionMode.CROSSMIX) {
                this@MusicService.kickOffTrackAnalysis(incoming.currentMediaItem)
                this@MusicService.kickOffUpcomingTrackAnalysis(incoming.currentMediaItemIndex)
            }
        }

        override fun release(outgoing: ExoPlayer) {
            unregisterStreamInspector(outgoing)
            runCatching {
                outgoing.stop()
                outgoing.clearMediaItems()
                outgoing.release()
            }
            crossmixProcessorByPlayer.remove(outgoing)
            djFilterByPlayer.remove(outgoing)
            eqProcessorByPlayer.remove(outgoing)
            RemixEffectController.unregisterProcessor(remixProcessorByPlayer.remove(outgoing))
        }

        override fun discard(incoming: ExoPlayer) {
            unregisterStreamInspector(incoming)
            runCatching {
                incoming.stop()
                incoming.clearMediaItems()
                incoming.release()
            }
            crossmixProcessorByPlayer.remove(incoming)
            djFilterByPlayer.remove(incoming)
            eqProcessorByPlayer.remove(incoming)
            RemixEffectController.unregisterProcessor(remixProcessorByPlayer.remove(incoming))
        }

        override fun crossmixBlocker(): String? = when {
            transitionMode != TransitionMode.CROSSMIX -> "Crossfade is set to ${transitionMode.name.lowercase()}, not Crossmix"
            isCrossfading -> "A plain crossfade is running"
            player.repeatMode == Player.REPEAT_MODE_ONE -> "Repeat one plays the song straight round"
            (castPlaybackRepository.screenState.value as? CastScreenState.Success)?.uiState?.isConnected == true -> "Casting: Crossmix waits until you're back"
            sleepTimer.pauseWhenSongEnd.value -> "The sleep timer stops after this song"
            else -> null
        }

        override fun nextIndex(): Int =
            if (player.repeatMode == Player.REPEAT_MODE_ONE) player.currentMediaItemIndex else player.nextMediaItemIndex

        override suspend fun lyrics(item: MediaItem): String? = withContext(Dispatchers.IO) {
            val stored = runCatching { database.lyrics(item.mediaId).first()?.lyrics }.getOrNull()
            if (stored != null) return@withContext stored.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
            val metadata = item.metadata ?: return@withContext null
            val lyrics = kotlinx.coroutines.withTimeoutOrNull(1_500L) {
                runCatching { lyricsHelper.getLyrics(metadata) }.getOrNull()
            } ?: return@withContext null
            lyrics.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
        }

        override fun baseParameters(): PlaybackParameters = player.playbackParameters

        override fun onMixingChanged(mixing: Boolean) {
            crossmixMixing.value = mixing
        }

        override fun onStatus(status: String) {
            _crossmixStatus.value = status
        }

        override fun albumOf(index: Int): String? {
            if (!crossfadeGapless || index !in 0 until player.mediaItemCount) return null
            return player.getMediaItemAt(index).mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
        }

        override fun settings(): CrossmixSettings = crossmixSettings

        override fun learnedStartLatencyMs(): Double? = null

        override fun onStartLatencyLearned(ms: Double) {}

        override fun kickOffAnalysis(item: MediaItem) {
            this@MusicService.kickOffTrackAnalysis(item)
        }

        override fun onPlannedMarkerChanged(marker: TransitionMarker?) {
            updateTransitionMarker(marker)
        }

        override fun fallbackDurationMs(): Long =
            if (crossfadeDurationMs > 0L) crossfadeDurationMs else 5_000L
    }

    fun updateWidget() = widgetUpdater.update()

    inner class MusicBinder : Binder() {
        val service: MusicService get() = this@MusicService
    }
}

private data class PassSettings(
    val enabled: Boolean,
    val mode: AudioPassMode,
    val blocked: Boolean,
    val fixedVolume: Boolean,
)

private val passJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }




