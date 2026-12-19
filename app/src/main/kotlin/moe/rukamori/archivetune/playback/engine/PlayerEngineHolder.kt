/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
@file:Suppress("DEPRECATION")

package moe.rukamori.archivetune.playback.engine
import com.ariya.music.BuildConfig

import moe.rukamori.archivetune.playback.engine.*

import android.content.Context
import android.media.AudioFormat
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.LoadControl
import moe.rukamori.archivetune.playback.audio.AudioDecoderPolicy
import moe.rukamori.archivetune.playback.audio.DataSaverLoadControl
import moe.rukamori.archivetune.playback.audio.pass.AudioPass
import moe.rukamori.archivetune.playback.audio.pass.PassRouterSink
import moe.rukamori.archivetune.playback.audio.pass.PassSink
import moe.rukamori.archivetune.playback.haptics.MusicHapticsAnalyzer
import timber.log.Timber
import moe.rukamori.archivetune.audiodsp.AudioDeck
import moe.rukamori.archivetune.audiodsp.CrossfadeTarget
import moe.rukamori.archivetune.audiodsp.CustomEqualizerAudioProcessor
import moe.rukamori.archivetune.audiodsp.DeckController
import moe.rukamori.archivetune.audiodsp.DjFilterAudioProcessor
import moe.rukamori.archivetune.audiodsp.DualForwardingPlayer
import moe.rukamori.archivetune.audiodsp.DualPlayerRoleHolder
import moe.rukamori.archivetune.audiodsp.RemixAudioProcessor
import moe.rukamori.archivetune.extensions.setOffloadEnabled
import moe.rukamori.archivetune.innertube.YouTube
import moe.rukamori.archivetune.playback.PlaybackConstants
import moe.rukamori.archivetune.playback.audio.AudioBitrateSettler
import moe.rukamori.archivetune.playback.audio.AudioOutputs
import moe.rukamori.archivetune.playback.audio.LosslessCodecPolicy
import moe.rukamori.archivetune.playback.audio.PrecisionSink
import moe.rukamori.archivetune.playback.audio.StreamInspector
import moe.rukamori.archivetune.playback.crossmix.CrossmixClockSink
import moe.rukamori.archivetune.playback.crossmix.CrossmixTransitionAudioProcessor
import moe.rukamori.archivetune.playback.engine.flacCacheKey
import moe.rukamori.archivetune.playback.engine.flacStreamCacheKey
import moe.rukamori.archivetune.playback.engine.ytStreamCacheKey
import moe.rukamori.archivetune.constants.PlaybackSource
import moe.rukamori.archivetune.moriextractor.StreamingExtractionManager
import moe.rukamori.archivetune.playback.resolvers.StreamUrlCache
import moe.rukamori.archivetune.utils.StreamUrlCache as YouTubeStreamUrlCache
import moe.rukamori.archivetune.utils.AuthScopedCacheValue
import moe.rukamori.archivetune.utils.ProxyAuth
import moe.rukamori.archivetune.utils.StreamClientUtils
import okhttp3.OkHttpClient
import java.net.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@UnstableApi
class PlayerEngineHolder {
    lateinit var localPlayer: ExoPlayer
    lateinit var player: Player
    lateinit var controller: DeckController

    val isLocalPlayerInitialized: Boolean get() = ::localPlayer.isInitialized

    /** Live Data-saver state for [DataSaverLoadControl]; set by the service. */
    var dataSaverSaving: () -> Boolean = { false }
    val isControllerInitialized: Boolean get() = ::controller.isInitialized
    val activeDeck: AudioDeck get() = controller.activeDeck
    val transitionDeck: AudioDeck? get() = if (isControllerInitialized) controller.transitionDeck else null

    val dualForwardingPlayer: DualForwardingPlayer
        get() = (controller as ExoDeckController).dualForwardingPlayer
    val dualPlayerRoleHolder: DualPlayerRoleHolder
        get() = if (isControllerInitialized) (controller as ExoDeckController).dualPlayerRoleHolder else DualPlayerRoleHolder()
    val secondaryCrossfadePlayer: ExoPlayer?
        get() = if (isControllerInitialized) (controller as? ExoDeckController)?.secondaryCrossfadePlayer else null
    var secondaryCrossfadeTarget: CrossfadeTarget?
        get() = if (isControllerInitialized) (controller as? ExoDeckController)?.secondaryCrossfadeTarget else null
        set(value) { if (isControllerInitialized) (controller as? ExoDeckController)?.secondaryCrossfadeTarget = value }
    val reserveCrossfadePlayer: ExoPlayer?
        get() = if (isControllerInitialized) (controller as? ExoDeckController)?.reserveCrossfadePlayer else null

    val djFilterByPlayer = ConcurrentHashMap<ExoPlayer, DjFilterAudioProcessor>()

    val eqProcessorByPlayer = ConcurrentHashMap<ExoPlayer, CustomEqualizerAudioProcessor>()

    val remixProcessorByPlayer = ConcurrentHashMap<ExoPlayer, RemixAudioProcessor>()

    val crossmixProcessorByPlayer = ConcurrentHashMap<ExoPlayer, CrossmixTransitionAudioProcessor>()

    val mediaOkHttpClient: OkHttpClient by lazy {
        OkHttpClient
            .Builder()
            .proxy(YouTube.streamOkHttpProxy)
            .proxyAuthenticator(ProxyAuth.proxyAuthenticator)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host
                val isYouTubeMediaHost =
                    host.endsWith("googlevideo.com") ||
                        host.endsWith("googleusercontent.com") ||
                        host.endsWith("youtube.com") ||
                        host.endsWith("youtube-nocookie.com") ||
                        host.endsWith("ytimg.com")

                if (!isYouTubeMediaHost) return@addInterceptor chain.proceed(request)

                val requestProfile = StreamClientUtils.resolveRequestProfile(request.url)
                chain.proceed(
                    StreamClientUtils
                        .applyRequestProfile(
                            request.newBuilder(),
                            requestProfile,
                        ).build(),
                )
            }.build()
    }

    val extractorMediaOkHttpClient: OkHttpClient by lazy {
        OkHttpClient
            .Builder()
            .proxy(Proxy.NO_PROXY)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request =
                    chain
                        .request()
                        .newBuilder()
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
                        ).header("Accept", "*/*")
                        .build()
                chain.proceed(request)
            }.build()
    }

    fun evictMediaConnectionPools() {
        runCatching { mediaOkHttpClient.connectionPool.evictAll() }
        runCatching { extractorMediaOkHttpClient.connectionPool.evictAll() }
    }

    val losslessUrlCache = StreamUrlCache()
    val extractorPlaybackUrlCache = ConcurrentHashMap<String, AuthScopedCacheValue>()
    val remotePlaybackTrackingUrlCache = ConcurrentHashMap<String, String>()
    val contentLengthCache = ConcurrentHashMap<String, Long>()

    fun invalidatePlaybackUrlCache(mediaId: String) {
        YouTubeStreamUrlCache.invalidateCachedStreamUrls(mediaId)
    }

    fun invalidateLosslessUrlCache(mediaId: String) {
        losslessUrlCache.remove(mediaId)
        losslessUrlCache.remove("${mediaId}_${PlaybackSource.YT_MUSIC.name}")
        losslessUrlCache.remove(flacCacheKey(mediaId))
        losslessUrlCache.remove(ytStreamCacheKey(mediaId))
        losslessUrlCache.remove(flacStreamCacheKey(mediaId))
        losslessUrlCache.remove("${mediaId}_${PlaybackSource.FLAC.name}")
    }

    val streamingExtractionManager by lazy {
        StreamingExtractionManager(
            bearerToken = com.ariya.music.BuildConfig.EXTRACTOR_BEARER,
        )
    }

    fun djFilterFor(player: ExoPlayer?): DjFilterAudioProcessor? = player?.let { djFilterByPlayer[it] }

    fun resetDjFilters(vararg players: ExoPlayer?) {
        for (player in players) {
            djFilterFor(player)?.clearAutomation()
        }
    }

    fun removeDjFilterFromLocalPlayer() {
        runCatching { djFilterByPlayer.remove(localPlayer) }
    }

    fun transferAudioEffects(to: ExoPlayer, listener: Player.Listener) {
        localPlayer.removeListener(listener)
        to.addListener(listener)
    }

    fun createPrimaryLoadControl(): LoadControl =
        DataSaverLoadControl(
            DefaultLoadControl
                .Builder()
                .setBufferDurationsMs(
                    PlaybackConstants.PRIMARY_MIN_BUFFER_MS,
                    PlaybackConstants.PRIMARY_MAX_BUFFER_MS,
                    PlaybackConstants.PRIMARY_BUFFER_FOR_PLAYBACK_MS,
                    PlaybackConstants.PRIMARY_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
                ).setPrioritizeTimeOverSizeThresholds(true)
                .build(),
            saving = { dataSaverSaving() },
        )

    fun createCrossfadeLoadControl(): DefaultLoadControl =
        DefaultLoadControl
            .Builder()
            .setBufferDurationsMs(
                PlaybackConstants.CROSSFADE_MIN_BUFFER_MS,
                PlaybackConstants.CROSSFADE_MAX_BUFFER_MS,
                PlaybackConstants.CROSSFADE_MIN_BUFFER_BEFORE_START_MS.toInt(),
                PlaybackConstants.CROSSFADE_MIN_BUFFER_BEFORE_START_MS.toInt(),
            ).setPrioritizeTimeOverSizeThresholds(true)
            .build()

    fun crossmixProcessorFor(player: Player?): CrossmixTransitionAudioProcessor? = player?.let { crossmixProcessorByPlayer[it] }

    private var lastEffectiveOffloadEnabled: Boolean? = null

    fun updateAudioOffload(enabled: Boolean, crossfadeEnabled: Boolean, passEngaged: Boolean = false) {
        val effectiveEnabled = enabled && !crossfadeEnabled && !passEngaged
        if (lastEffectiveOffloadEnabled == effectiveEnabled) return
        lastEffectiveOffloadEnabled = effectiveEnabled
        runCatching {
            val builder = localPlayer.trackSelectionParameters.buildUpon()
            val audioOffloadPrefsClass = Class.forName("androidx.media3.common.AudioOffloadPreferences")
            val modeField = audioOffloadPrefsClass.getField("AUDIO_OFFLOAD_MODE_ENABLED")
            val disabledField = audioOffloadPrefsClass.getField("AUDIO_OFFLOAD_MODE_DISABLED")
            val modeValue = if (effectiveEnabled) modeField.getInt(null) else disabledField.getInt(null)
            val prefsBuilderClass = Class.forName("androidx.media3.common.AudioOffloadPreferences\$Builder")
            val prefsBuilder = prefsBuilderClass.getConstructor().newInstance()
            prefsBuilderClass.getMethod("setAudioOffloadMode", Int::class.javaPrimitiveType).invoke(prefsBuilder, modeValue)
            val prefs = prefsBuilderClass.getMethod("build").invoke(prefsBuilder)
            builder.javaClass.methods
                .firstOrNull { method ->
                    method.name == "setAudioOffloadPreferences" && method.parameterTypes.size == 1
                }?.invoke(builder, prefs)
            localPlayer.trackSelectionParameters = builder.build()
        }
        localPlayer.setOffloadEnabled(effectiveEnabled)
    }

    fun createRenderersFactory(
        context: Context,
        djFilter: DjFilterAudioProcessor,
        eqProcessor: CustomEqualizerAudioProcessor,
        remixProcessor: RemixAudioProcessor? = null,
        audioOutputs: AudioOutputs? = null,
        audioPass: AudioPass? = null,
        crossmixProcessor: CrossmixTransitionAudioProcessor? = null,
        streamInspector: StreamInspector? = null,
        hapticsAnalyzer: MusicHapticsAnalyzer? = null,
    ) =
        object : DefaultRenderersFactory(context.applicationContext) {
            private var router: PassRouterSink? = null
            private var precision: PrecisionSink? = null

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val processors = listOfNotNull(
                    djFilter,
                    eqProcessor,
                    remixProcessor,
                    crossmixProcessor,
                ).toTypedArray()
                val defaultAudioSink = DefaultAudioSink
                    .Builder(context)
                    .setEnableFloatOutput(audioOutputs != null && audioPass != null)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessorChain(
                        DefaultAudioSink.DefaultAudioProcessorChain(*processors),
                    ).build()

                val baseSink: AudioSink = if (audioOutputs != null && audioPass != null) {
                    val prec = PrecisionSink(defaultAudioSink, audioOutputs, streamInspector).also {
                        it.hapticsAnalyzer = hapticsAnalyzer
                        precision = it
                    }
                    PassRouterSink(prec, PassSink(audioPass), audioPass).also { router = it }
                } else if (audioOutputs != null) {
                    PrecisionSink(defaultAudioSink, audioOutputs, streamInspector).also {
                        it.hapticsAnalyzer = hapticsAnalyzer
                        precision = it
                    }
                } else {
                    defaultAudioSink
                }

                return if (crossmixProcessor != null) {
                    CrossmixClockSink(baseSink, crossmixProcessor)
                } else {
                    baseSink
                }
            }

            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: AudioRendererEventListener,
                out: ArrayList<Renderer>,
            ) {
                val songs = router
                val prec = precision
                val audioCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                    val raw = mediaCodecSelector.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                    val safe = LosslessCodecPolicy.filterSafeDecoders(mimeType, raw, MediaCodecInfo::name)
                    AudioDecoderPolicy.selectDecoders(mimeType, safe, hasFfmpegFallback = false)
                }
                out.add(
                    object : MediaCodecAudioRenderer(
                        context,
                        codecAdapterFactory,
                        audioCodecSelector,
                        enableDecoderFallback,
                        eventHandler,
                        eventListener,
                        audioSink,
                    ) {
                        private val bitrateSettler = AudioBitrateSettler()
                        private var codecConfiguredFloat: Boolean? = null

                        override fun onDisabled() {
                            codecConfiguredFloat = null
                            super.onDisabled()
                        }

                        override fun onQueueInputBuffer(buffer: DecoderInputBuffer) {
                            super.onQueueInputBuffer(buffer)
                            if (buffer.isEndOfStream) {
                                bitrateSettler.ended()?.let { streamInspector?.onMeasuredBitrateKbps(it) }
                                return
                            }
                            val size = buffer.data?.limit() ?: return
                            bitrateSettler.frame(size, buffer.timeUs)?.let {
                                streamInspector?.onMeasuredBitrateKbps(it)
                            }
                        }

                        override fun onInputFormatChanged(formatHolder: FormatHolder): DecoderReuseEvaluation? {
                            bitrateSettler.reset()
                            streamInspector?.onMeasuredBitrateKbps(null)
                            songs?.sourceFormat = formatHolder.format
                            prec?.sourceFormat = formatHolder.format
                            streamInspector?.onSourceFormatChanged(formatHolder.format)
                            return super.onInputFormatChanged(formatHolder)
                        }

                        override fun canReuseCodec(
                            codecInfo: MediaCodecInfo,
                            oldFormat: Format,
                            newFormat: Format,
                            isBypassing: Boolean,
                        ): DecoderReuseEvaluation {
                            songs?.sourceFormat = newFormat
                            prec?.sourceFormat = newFormat
                            val evaluation = super.canReuseCodec(codecInfo, oldFormat, newFormat, isBypassing)
                            val wantFloat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                                codecInfo.codecMimeType != MimeTypes.AUDIO_RAW &&
                                newFormat.channelCount > 0 &&
                                newFormat.sampleRate > 0 &&
                                AudioDecoderPolicy.shouldRequestFloatForMediaCodec(newFormat) &&
                                audioSink.getFormatSupport(
                                    Util.getPcmFormat(
                                        C.ENCODING_PCM_FLOAT,
                                        newFormat.channelCount,
                                        newFormat.sampleRate,
                                    ),
                                ) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
                            if (codecConfiguredFloat != null && codecConfiguredFloat != wantFloat) {
                                return DecoderReuseEvaluation(
                                    codecInfo.name,
                                    oldFormat,
                                    newFormat,
                                    DecoderReuseEvaluation.REUSE_RESULT_NO,
                                    evaluation.discardReasons or DecoderReuseEvaluation.DISCARD_REASON_AUDIO_ENCODING_CHANGED,
                                )
                            }
                            return evaluation
                        }

                        override fun getMediaFormat(
                            format: Format,
                            codecMimeType: String,
                            codecMaxInputSize: Int,
                            codecOperatingRate: Float,
                        ): MediaFormat {
                            songs?.sourceFormat = format
                            prec?.sourceFormat = format
                            val mediaFormat = super.getMediaFormat(format, codecMimeType, codecMaxInputSize, codecOperatingRate)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && codecMimeType != MimeTypes.AUDIO_RAW) {
                                val superRequestedFloat = mediaFormat.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                    mediaFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                                val allowFloat = superRequestedFloat &&
                                    AudioDecoderPolicy.shouldRequestFloatForMediaCodec(format)
                                if (!allowFloat) {
                                    mediaFormat.setInteger(
                                        MediaFormat.KEY_PCM_ENCODING,
                                        AudioFormat.ENCODING_PCM_16BIT,
                                    )
                                }
                                codecConfiguredFloat = allowFloat
                            } else {
                                codecConfiguredFloat = false
                            }
                            return mediaFormat
                        }

                        override fun onPositionReset(
                            positionUs: Long,
                            joining: Boolean,
                            sampleStreamWasReset: Boolean,
                        ) {
                            super.onPositionReset(positionUs, joining, sampleStreamWasReset)
                            bitrateSettler.seeked()
                        }
                    },
                )
            }
        }.apply {
            setEnableDecoderFallback(true)
        }

    fun releaseReserveAndTransitionDecks() {
        if (isControllerInitialized) {
            (controller as? ExoDeckController)?.releaseReserveDeck()
            (controller as? ExoDeckController)?.releaseTransitionDeck()
        }
    }

    fun releasePlayer() {
        player.release()
    }
}




