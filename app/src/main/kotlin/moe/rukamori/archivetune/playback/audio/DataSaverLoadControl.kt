/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Data-saver load control adapted for Ariya (from LossyHoldBack's saving branch)
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.playback.audio

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator

/**
 * While [saving] (Data saver, see [DataPolicy]) says so, a song coming over the network is
 * fetched only a limited distance ahead: the song playing at most [SAVING_AHEAD_US], a song
 * after it its first [SAVING_NEXT_US] (enough to start at once, or to blend into), and while
 * paused only [SAVING_PAUSED_US] past the place, until play. Otherwise [base] decides.
 *
 * Each stop lets fetching resume only once what's buffered has fallen some way under the cap
 * ([RESUME_GAP_US], at most half of it), so the loader doesn't restart every few seconds.
 */
@OptIn(UnstableApi::class)
@Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
class DataSaverLoadControl(
    private val base: LoadControl,
    private val saving: () -> Boolean,
) : LoadControl {
    private val period = Timeline.Period()
    private val window = Timeline.Window()

    // Every call is passed on to [base] by hand: delegation would skip the default bodies
    // Media3 gives these, and those defaults throw "not implemented".
    override fun onPrepared(playerId: PlayerId) = base.onPrepared(playerId)

    override fun onPrepared() = base.onPrepared()

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>,
    ) = base.onTracksSelected(parameters, trackGroups, trackSelections)

    override fun onTracksSelected(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        renderers: Array<out Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>,
    ) = base.onTracksSelected(playerId, timeline, mediaPeriodId, renderers, trackGroups, trackSelections)

    override fun onTracksSelected(
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        renderers: Array<out Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>,
    ) = base.onTracksSelected(timeline, mediaPeriodId, renderers, trackGroups, trackSelections)

    override fun onTracksSelected(
        renderers: Array<out Renderer>,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>,
    ) = base.onTracksSelected(renderers, trackGroups, trackSelections)

    override fun onStopped(playerId: PlayerId) = base.onStopped(playerId)

    override fun onStopped() = base.onStopped()

    override fun onReleased(playerId: PlayerId) = base.onReleased(playerId)

    override fun onReleased() = base.onReleased()

    override fun getAllocator(playerId: PlayerId): Allocator = base.getAllocator(playerId)

    override fun getBackBufferDurationUs(playerId: PlayerId): Long = base.getBackBufferDurationUs(playerId)

    override fun getBackBufferDurationUs(): Long = base.backBufferDurationUs

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean = base.retainBackBufferFromKeyframe(playerId)

    override fun retainBackBufferFromKeyframe(): Boolean = base.retainBackBufferFromKeyframe()

    override fun shouldContinueLoading(
        playbackPositionUs: Long,
        bufferedDurationUs: Long,
        playbackSpeed: Float,
    ): Boolean = base.shouldContinueLoading(playbackPositionUs, bufferedDurationUs, playbackSpeed)

    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        bufferedDurationUs: Long,
    ): Boolean {
        val item = item(timeline, mediaPeriodId)
        if (item != null && streamed(item) && saving() && bufferedDurationUs >= SAVING_NEXT_US) return false
        return base.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean = base.shouldStartPlayback(parameters)

    override fun shouldStartPlayback(
        timeline: Timeline,
        mediaPeriodId: MediaSource.MediaPeriodId,
        bufferedDurationUs: Long,
        playbackSpeed: Float,
        rebuffering: Boolean,
        targetLiveOffsetUs: Long,
    ): Boolean = base.shouldStartPlayback(timeline, mediaPeriodId, bufferedDurationUs, playbackSpeed, rebuffering, targetLiveOffsetUs)

    override fun shouldStartPlayback(
        bufferedDurationUs: Long,
        playbackSpeed: Float,
        rebuffering: Boolean,
        targetLiveOffsetUs: Long,
    ): Boolean = base.shouldStartPlayback(bufferedDurationUs, playbackSpeed, rebuffering, targetLiveOffsetUs)

    /** The song whose fetching was last stopped here, for [RESUME_GAP_US]. */
    private var resting: MediaSource.MediaPeriodId? = null

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        if (!saving()) {
            resting = null
            return base.shouldContinueLoading(parameters)
        }
        val item = item(parameters.timeline, parameters.mediaPeriodId)
        if (item == null || !streamed(item)) return base.shouldContinueLoading(parameters)

        val ahead = parameters.bufferedDurationUs
        val rest = resting == parameters.mediaPeriodId
        // A song after the one playing: its own part of what's buffered is what's past the
        // (negative) position. The playing song buffers ahead of its own place.
        val later = parameters.playbackPositionUs < 0
        val own = if (later) (ahead + parameters.playbackPositionUs).coerceAtLeast(0) else ahead
        val stop =
            when {
                !parameters.playWhenReady -> over(ahead, SAVING_PAUSED_US, rest)
                later -> over(own, SAVING_NEXT_US, rest)
                else -> over(ahead, SAVING_AHEAD_US, rest)
            }
        if (stop) {
            resting = parameters.mediaPeriodId
            return false
        }
        resting = null
        return base.shouldContinueLoading(parameters)
    }

    /** [buffered] has reached [cap]; or, [rest]ing under it, hasn't yet fallen [RESUME_GAP_US] under it. */
    private fun over(
        buffered: Long,
        cap: Long,
        rest: Boolean,
    ): Boolean = buffered >= if (rest) cap - minOf(RESUME_GAP_US, cap / 2) else cap

    /** Read over the network, so Data saver counts it: not a file or a download on the phone. */
    private fun streamed(item: MediaItem): Boolean {
        val uri = item.localConfiguration?.uri ?: return false
        return uri.scheme == "http" || uri.scheme == "https"
    }

    private fun item(
        timeline: Timeline,
        id: MediaSource.MediaPeriodId,
    ): MediaItem? {
        if (timeline.isEmpty) return null
        val index = timeline.getIndexOfPeriod(id.periodUid)
        if (index == C.INDEX_UNSET) return null
        return timeline.getWindow(timeline.getPeriod(index, period).windowIndex, window).mediaItem
    }

    companion object {
        /** Saving data, how far ahead of the place the song playing is fetched. */
        const val SAVING_AHEAD_US = 120_000_000L

        /** Saving data and paused, how far past the place is kept ready, so play starts at once. */
        const val SAVING_PAUSED_US = 30_000_000L

        /** Saving data, how much of a song after the one playing is fetched before it plays. */
        const val SAVING_NEXT_US = 60_000_000L

        /** How far under a limit what's buffered falls before fetching goes on. */
        const val RESUME_GAP_US = 30_000_000L
    }
}
