/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 *
 * Adapted from OpenTune's home-screen widgets (widget/NowPlayingWidget.kt +
 * widget/StyledWidgets.kt): the same seven painted designs (Frost, Glass,
 * Nightstand, Marquee, Cassette, Pocket player, Retro TV), driven by Ariya's
 * MusicServiceWidgetUpdater state and Ariya's WIDGET_* service actions.
 */
package moe.rukamori.archivetune.widget.remote

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import androidx.media3.common.C
import androidx.media3.common.Player
import com.ariya.music.R
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.MainActivity
import moe.rukamori.archivetune.models.MediaMetadata
import moe.rukamori.archivetune.playback.MusicService

/**
 * Base provider for the painted home-screen widgets. The playback service
 * pushes state through [refresh] (from MusicServiceWidgetUpdater); the last
 * song is persisted so widgets are not blank after a restart, cover included.
 * Transport buttons are service intents using the same WIDGET_* actions the
 * Glance widgets use; the heart toggles the like inside the service.
 */
open class StyledNowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, load(context))
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        render(context, load(context))
    }

    internal data class State(
        val videoId: String? = null,
        val title: String = "",
        val artist: String = "",
        val thumbnailUrl: String? = null,
        val playing: Boolean = false,
        val liked: Boolean = false,
        val positionMs: Long = 0,
        val durationMs: Long = 0,
        val sampledAt: Long = 0,
        val upNext: List<String> = emptyList(),
        val artPath: String? = null,
    ) {
        fun positionAt(now: Long): Long {
            val moved = if (playing && sampledAt > 0) now - sampledAt else 0L
            val at = positionMs + moved
            return if (durationMs > 0) at.coerceIn(0, durationMs) else at.coerceAtLeast(0)
        }

        fun looksLike(other: State, now: Long): Boolean =
            copy(positionMs = 0, sampledAt = 0) == other.copy(positionMs = 0, sampledAt = 0) &&
                kotlin.math.abs(positionAt(now) - other.positionAt(now)) < CLOCK_SLACK_MS
    }

    companion object {
        const val ACTION_LIKE = "moe.rukamori.archivetune.WIDGET_LIKE"
        const val ACTION_PLAY_PAUSE = "moe.rukamori.archivetune.WIDGET_PLAY_PAUSE"
        const val ACTION_SKIP_NEXT = "moe.rukamori.archivetune.WIDGET_SKIP_NEXT"
        const val ACTION_SKIP_PREV = "moe.rukamori.archivetune.WIDGET_SKIP_PREV"
        const val ACTION_PLAY_IDS = "moe.rukamori.archivetune.WIDGET_PLAY_IDS"
        const val ACTION_SHUFFLE_LIKED = "moe.rukamori.archivetune.WIDGET_SHUFFLE_LIKED"

        private const val PREFS = "ariya_widget_remote"
        private const val CLOCK_SLACK_MS = 1_500L
        private const val UP_NEXT = 4
        private const val TICK_MS = 5_000L
        private const val BAR_MAX = 1000
        private const val MAX_SCALE = 3f
        private const val LED_PITCH_DP = 24f / 9f

        const val POCKET_TITLE_LINES = 3

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private var last: State? = null
        private var ticker: Job? = null
        private var accent: Pair<Bitmap?, Int>? = null
        private var decodedArt: Pair<String, Bitmap>? = null

        /** Timed lyric lines of the current song (ms to text), for the Pocket screen. */
        @Volatile private var lyricLines: List<Pair<Long, String>> = emptyList()
        @Volatile private var lyricVideoId: String? = null
        @Volatile private var shownLyrics: Pair<String, String>? = null

        private val designs = listOf(
            StyledWidgetDesign(FrostWidget::class.java, R.layout.widget_frost, 320, 170, hasBar = true),
            StyledWidgetDesign(GlassWidget::class.java, R.layout.widget_glass, 320, 170, hasBar = true),
            StyledWidgetDesign(NightstandWidget::class.java, R.layout.widget_nightstand, 170, 300, hasBar = true),
            StyledWidgetDesign(MarqueeWidget::class.java, R.layout.widget_marquee, 330, 190, hasBar = true),
            StyledWidgetDesign(CassetteWidget::class.java, R.layout.widget_cassette, 320, 200, hasBar = false),
            StyledWidgetDesign(PocketWidget::class.java, R.layout.widget_pocket, 330, 170, hasBar = true),
        )

        val providers: List<Class<out StyledNowPlayingWidget>> =
            designs.map { it.provider } + TvWidget::class.java

        /** Pushes the player's current state to every placed styled widget. Cheap when nothing changed. */
        fun refresh(context: Context, player: Player, meta: MediaMetadata?, artFile: File?, lyricsText: String?) {
            val duration = player.duration
            val state = State(
                videoId = meta?.id,
                title = meta?.title.orEmpty(),
                artist = meta?.artists?.firstOrNull()?.name.orEmpty(),
                thumbnailUrl = meta?.thumbnailUrl,
                playing = player.isPlaying,
                liked = meta?.liked == true,
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = if (duration == C.TIME_UNSET || duration < 0) 0 else duration,
                sampledAt = SystemClock.elapsedRealtime(),
                upNext = upNextOf(player),
                artPath = artFile?.absolutePath,
            )
            if (state.videoId != lyricVideoId) {
                lyricVideoId = state.videoId
                lyricLines = parseWidgetTimedLyrics(lyricsText)
                shownLyrics = null
            }
            if (last?.looksLike(state, state.sampledAt) == true) return
            last = state
            save(context, state)
            render(context, state)
            keepTicking(context.applicationContext, state)
        }

        /** Recomputes the Pocket screen's lyric lines at [positionMs]; partial-updates only on change. */
        fun updateLyrics(context: Context, positionMs: Long) {
            val state = last ?: return
            if (state.videoId == null || lyricLines.isEmpty()) return
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(app, PocketWidget::class.java))
            if (ids.isEmpty()) return
            val (now, next) = lyricPairAt(positionMs)
            if (shownLyrics == (now to next)) return
            shownLyrics = now to next
            val views = RemoteViews(app.packageName, R.layout.widget_pocket)
            applyLyrics(views, now, next, titleLines = POCKET_TITLE_LINES)
            manager.partiallyUpdateAppWidget(ids, views)
        }

        internal fun current(context: Context): State = last ?: load(context)

        private fun upNextOf(player: Player): List<String> {
            val timeline = player.currentTimeline
            if (timeline.isEmpty) return emptyList()
            val titles = ArrayList<String>(UP_NEXT)
            var index = player.currentMediaItemIndex
            while (titles.size < UP_NEXT) {
                index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
                if (index == C.INDEX_UNSET) break
                player.getMediaItemAt(index).mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }?.let(titles::add)
            }
            return titles
        }

        private fun anyPlaced(context: Context): Boolean = runCatching {
            val manager = AppWidgetManager.getInstance(context) ?: return true
            (providers + HubWidget::class.java).any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
        }.getOrDefault(true)

        private fun render(context: Context, state: State) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val cover = coverFor(state)
            val empty = state.videoId == null
            shownLyrics = lyricPairAt(state.positionAt(SystemClock.elapsedRealtime()))
            StyledWidgetsRender.render(context, manager, state, cover, empty)
            HubWidgets.render(context, manager, state, cover, empty)
            val tvIds = manager.getAppWidgetIds(ComponentName(context, TvWidget::class.java))
            if (tvIds.isNotEmpty()) {
                val views = RemoteViews(context.packageName, R.layout.widget_tv)
                applyTv(views, context, state, cover, empty)
                manager.updateAppWidget(tvIds, views)
            }
        }

        private fun coverFor(state: State): Bitmap? {
            val path = state.artPath ?: return null
            val file = File(path)
            if (!file.exists()) return null
            val key = "$path@${file.lastModified()}"
            return decodedArt?.takeIf { it.first == key }?.second
                ?: BitmapFactory.decodeFile(file.path)?.also { decodedArt = key to it }
        }

        internal fun accentOf(cover: Bitmap?): Int {
            accent?.takeIf { it.first === cover }?.let { return it.second }
            return WidgetArt.accentOf(cover).also { accent = cover to it }
        }

        internal fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        internal fun playPause(context: Context, state: State): PendingIntent {
            val intent = Intent(ACTION_PLAY_PAUSE).setClass(context, MusicService::class.java)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return if (state.playing) {
                PendingIntent.getService(context, 10, intent, flags)
            } else {
                // Play may have to start the service in the foreground.
                PendingIntent.getForegroundService(context, 10, intent, flags)
            }
        }

        internal fun serviceAction(context: Context, action: String, code: Int, playing: Boolean = false): PendingIntent {
            val intent = Intent(action).setClass(context, MusicService::class.java)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return if (playing) {
                PendingIntent.getService(context, code, intent, flags)
            } else {
                PendingIntent.getForegroundService(context, code, intent, flags)
            }
        }

        internal fun likeIntent(context: Context, playing: Boolean = false): PendingIntent = serviceAction(context, ACTION_LIKE, 1, playing)

        internal fun applyCommon(views: RemoteViews, context: Context, state: State, empty: Boolean) {
            views.setTextViewText(R.id.widget_title, if (empty) context.getString(R.string.widget_nothing_playing) else state.title)
            views.setTextViewText(R.id.widget_artist, if (empty) context.getString(R.string.widget_open) else state.artist)
            if (views.layoutId != R.layout.widget_cassette) {
                views.setImageViewResource(R.id.widget_play, if (state.playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            }
            views.setContentDescription(R.id.widget_play, context.getString(if (state.playing) R.string.widget_pause else R.string.widget_play))
            views.setImageViewResource(R.id.widget_like, if (state.liked) R.drawable.ic_widget_heart_filled else R.drawable.ic_widget_heart)
            views.setContentDescription(R.id.widget_like, context.getString(if (state.liked) R.string.widget_unlike else R.string.widget_like))
            views.setViewVisibility(R.id.widget_like, if (empty) View.INVISIBLE else View.VISIBLE)
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            views.setOnClickPendingIntent(R.id.widget_open, openApp(context))
            views.setOnClickPendingIntent(R.id.widget_play, playPause(context, state))
            views.setOnClickPendingIntent(R.id.widget_previous, serviceAction(context, ACTION_SKIP_PREV, 11, state.playing))
            views.setOnClickPendingIntent(R.id.widget_next, serviceAction(context, ACTION_SKIP_NEXT, 12, state.playing))
            views.setOnClickPendingIntent(R.id.widget_like, likeIntent(context, state.playing))
        }

        internal fun applyTv(views: RemoteViews, context: Context, state: State, cover: Bitmap?, empty: Boolean) {
            val caption = when {
                empty -> context.getString(R.string.widget_nothing_playing)
                state.artist.isBlank() -> state.title
                else -> "${state.title} · ${state.artist}"
            }
            views.setTextViewText(R.id.widget_title, caption)
            if (cover != null) views.setImageViewBitmap(R.id.widget_cover, cover)
            else views.setImageViewResource(R.id.widget_cover, if (empty) R.drawable.widget_tv_no_signal else R.drawable.ic_widget_cover)
            views.setImageViewResource(R.id.widget_play, if (state.playing) R.drawable.ic_widget_tv_pause else R.drawable.ic_widget_tv_play)
            views.setContentDescription(R.id.widget_play, context.getString(if (state.playing) R.string.widget_pause else R.string.widget_play))
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            views.setOnClickPendingIntent(R.id.widget_play, playPause(context, state))
            views.setOnClickPendingIntent(R.id.widget_previous, serviceAction(context, ACTION_SKIP_PREV, 11, state.playing))
            views.setOnClickPendingIntent(R.id.widget_next, serviceAction(context, ACTION_SKIP_NEXT, 12, state.playing))
        }

        internal fun applyLyrics(views: RemoteViews, now: String?, next: String?, titleLines: Int) {
            views.setTextViewText(R.id.widget_lyric_now, now?.let(::rtlMarked).orEmpty())
            views.setTextViewText(R.id.widget_lyric_next, next?.let(::rtlMarked).orEmpty())
            views.setViewVisibility(R.id.widget_lyric_now, if (now != null) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_lyric_next, if (next != null) View.VISIBLE else View.GONE)
            views.setInt(R.id.widget_title, "setMaxLines", if (now != null) 1 else titleLines)
        }

        internal fun lyricPairAt(positionMs: Long): Pair<String, String> {
            if (lyricLines.isEmpty()) return "" to ""
            val idx = lyricLines.indexOfLast { it.first <= positionMs }
            val now = if (idx >= 0) lyricLines[idx].second else ""
            val next = lyricLines.getOrNull(idx + 1)?.second ?: ""
            return now to next
        }

        private fun rtlMarked(text: String): String {
            val first = text.firstOrNull { !it.isWhitespace() } ?: return text
            val dir = Character.getDirectionality(first)
            return if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
                "‏" + text
            } else {
                text
            }
        }

        internal fun clock(views: RemoteViews, state: State, now: Long, remaining: Boolean) {
            val at = state.positionAt(now)
            val known = state.durationMs > 0
            views.setChronometer(R.id.widget_elapsed, now - at, null, state.playing)
            if (remaining) {
                views.setViewVisibility(R.id.widget_remaining, if (known) View.VISIBLE else View.INVISIBLE)
                views.setChronometerCountDown(R.id.widget_remaining, true)
                views.setChronometer(R.id.widget_remaining, now + (state.durationMs - at).coerceAtLeast(0), "-%s", state.playing && known)
            }
            views.setTextViewText(R.id.widget_total, if (known) duration(state.durationMs) else "")
            views.setProgressBar(R.id.widget_progress, BAR_MAX, bar(state, now), false)
        }

        internal fun bar(state: State, now: Long): Int =
            if (state.durationMs <= 0) 0 else (state.positionAt(now) * BAR_MAX / state.durationMs).toInt().coerceIn(0, BAR_MAX)

        internal fun duration(ms: Long): String {
            val s = ms / 1000
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }

        internal fun coverBitmap(views: RemoteViews, cover: Bitmap?, side: Int, radius: Int) {
            if (cover != null) views.setImageViewBitmap(R.id.widget_cover, WidgetArt.rounded(cover, side, side, radius.toFloat()))
            else views.setImageViewResource(R.id.widget_cover, R.drawable.ic_widget_cover)
        }

        private fun keepTicking(context: Context, state: State) {
            val anyBar = designs.any { it.hasBar }
            if (!state.playing || !anyBar || state.durationMs <= 0 || !anyPlaced(context)) {
                ticker?.cancel()
                ticker = null
                return
            }
            if (ticker?.isActive == true) return
            val app = context.applicationContext
            ticker = scope.launch {
                while (isActive) {
                    delay(TICK_MS)
                    val shown = current(app)
                    if (!shown.playing) break
                    val manager = AppWidgetManager.getInstance(app) ?: break
                    val now = SystemClock.elapsedRealtime()
                    var placed = false
                    for (design in designs) {
                        if (!design.hasBar) continue
                        val ids = manager.getAppWidgetIds(ComponentName(app, design.provider))
                        if (ids.isEmpty()) continue
                        placed = true
                        val views = RemoteViews(app.packageName, design.layout)
                        views.setProgressBar(R.id.widget_progress, BAR_MAX, bar(shown, now), false)
                        manager.partiallyUpdateAppWidget(ids, views)
                    }
                    if (!placed) break
                }
            }
        }

        internal fun lightWallpaper(context: Context): Boolean {
            val now = SystemClock.elapsedRealtime()
            wallpaperLight?.let { (at, light) -> if (now - at < 60_000) return light }
            val light = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1 && runCatching {
                val colors = android.app.WallpaperManager.getInstance(context).getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)
                when {
                    colors == null -> false
                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
                        colors.colorHints and android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
                    else -> androidx.core.graphics.ColorUtils.calculateLuminance(colors.primaryColor.toArgb()) > 0.5
                }
            }.getOrDefault(false)
            wallpaperLight = now to light
            return light
        }

        private var wallpaperLight: Pair<Long, Boolean>? = null

        internal val designsList: List<StyledWidgetDesign> get() = designs
        internal val barMax: Int get() = BAR_MAX
        internal val ledPitchDp: Float get() = LED_PITCH_DP
        internal val maxScale: Float get() = MAX_SCALE

        private fun save(context: Context, s: State) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString("id", s.videoId)
            putString("title", s.title)
            putString("artist", s.artist)
            putString("thumb", s.thumbnailUrl)
            putBoolean("liked", s.liked)
            putLong("position", s.positionMs)
            putLong("duration", s.durationMs)
            putString("up-next", s.upNext.joinToString("\n"))
            putString("art", s.artPath)
        }

        private fun load(context: Context): State {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val id = p.getString("id", null)
            return State(
                id, p.getString("title", "").orEmpty(), p.getString("artist", "").orEmpty(), p.getString("thumb", null),
                playing = last?.playing == true, liked = p.getBoolean("liked", false),
                positionMs = p.getLong("position", 0), durationMs = p.getLong("duration", 0),
                sampledAt = SystemClock.elapsedRealtime(),
                upNext = p.getString("up-next", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty(),
                artPath = p.getString("art", null),
            )
        }

        internal fun renderAll(context: Context) = render(context, current(context))
    }
}

/** Parses `[mm:ss(.ff)]text` LRC lines into sorted (timeMs, text) pairs; plain text yields nothing. */
internal fun parseWidgetTimedLyrics(text: String?): List<Pair<Long, String>> {
    if (text.isNullOrBlank()) return emptyList()
    val out = mutableListOf<Pair<Long, String>>()
    for (raw in text.lineSequence()) {
        var rest = raw.trim()
        val stamps = mutableListOf<Long>()
        while (true) {
            val m = widgetLrcLine.find(rest) ?: break
            val min = m.groupValues[1].toLongOrNull() ?: break
            val sec = m.groupValues[2].toLongOrNull() ?: break
            val frac = m.groupValues[3]
            val ms = when (frac.length) {
                0 -> 0L
                1 -> frac.toLong() * 100
                2 -> frac.toLong() * 10
                else -> frac.toLong()
            }
            stamps += min * 60_000 + sec * 1_000 + ms
            rest = m.groupValues[4]
        }
        val line = rest.trim()
        if (line.isEmpty() || stamps.isEmpty()) continue
        stamps.forEach { out += it to line }
    }
    return out.sortedBy { it.first }
}

private val widgetLrcLine = Regex("""^\[(\d+):(\d{1,2})(?:[.:](\d{1,3}))?](.*)$""")

/** One painted design: its provider, layout, placed size and whether it shows a progress bar. */
internal class StyledWidgetDesign(
    val provider: Class<out StyledNowPlayingWidget>,
    val layout: Int,
    val widthDp: Int,
    val heightDp: Int,
    val hasBar: Boolean,
)

/** Frosted glass over the cover's colours: the song, its time and the controls. */
class FrostWidget : StyledNowPlayingWidget()

/** A pane of glass over the wallpaper, with a thick bright edge, the song, its time and the controls. */
class GlassWidget : StyledNowPlayingWidget()

/** The cover large, over a panel in its colour with the time and controls. */
class NightstandWidget : StyledNowPlayingWidget()

/** An LED strip with the song's name, a record with the cover on it, and the time large. */
class MarqueeWidget : StyledNowPlayingWidget()

/** The song on a cassette's label, with what's up next. */
class CassetteWidget : StyledNowPlayingWidget()

/** A small pocket player: a screen with the song (lyrics included), and a round pad of controls. */
class PocketWidget : StyledNowPlayingWidget()

/** The song's cover on a little retro TV, with previous, play or pause, and next. */
class TvWidget : StyledNowPlayingWidget()

/** Renders the six painted designs (everything except TV and Hub). */
internal object StyledWidgetsRender {

    fun render(context: Context, manager: AppWidgetManager, state: StyledNowPlayingWidget.State, cover: Bitmap?, empty: Boolean) {
        val now = SystemClock.elapsedRealtime()
        for (design in StyledNowPlayingWidget.designsList) {
            val ids = manager.getAppWidgetIds(ComponentName(context, design.provider))
            if (ids.isEmpty()) continue
            for (id in ids) {
                val options = manager.getAppWidgetOptions(id)
                val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: design.widthDp
                val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: design.heightDp
                manager.updateAppWidget(id, views(context, design, state, cover, empty, w, h, now))
            }
        }
    }

    private fun views(
        context: Context,
        design: StyledWidgetDesign,
        state: StyledNowPlayingWidget.State,
        cover: Bitmap?,
        empty: Boolean,
        wDp: Int,
        hDp: Int,
        now: Long,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, design.layout)
        val d = min(context.resources.displayMetrics.density, StyledNowPlayingWidget.maxScale)
        fun px(dp: Number) = (dp.toFloat() * d).roundToInt().coerceAtLeast(1)
        val color = StyledNowPlayingWidget.accentOf(cover)
        StyledNowPlayingWidget.applyCommon(views, context, state, empty)
        when (design.provider) {
            FrostWidget::class.java -> {
                views.setImageViewBitmap(R.id.widget_backdrop, WidgetArt.frost(cover, color, px(wDp), px(hDp), 26 * d, d))
                StyledNowPlayingWidget.coverBitmap(views, cover, px(58), px(14))
                StyledNowPlayingWidget.clock(views, state, now, remaining = true)
            }
            GlassWidget::class.java -> {
                views.setImageViewBitmap(R.id.widget_backdrop, WidgetArt.glass(color, px(wDp), px(hDp), 28 * d, d, StyledNowPlayingWidget.lightWallpaper(context)))
                if (cover != null) views.setImageViewBitmap(R.id.widget_cover, WidgetArt.glassTile(cover, px(58), 15 * d, d))
                else views.setImageViewResource(R.id.widget_cover, R.drawable.ic_widget_cover)
                StyledNowPlayingWidget.clock(views, state, now, remaining = true)
            }
            NightstandWidget::class.java -> {
                val side = px(min(wDp, hDp) - 4)
                if (cover != null) views.setImageViewBitmap(R.id.widget_cover, WidgetArt.rounded(cover, side, side, 22 * d))
                views.setInt(R.id.widget_panel, "setColorFilter", WidgetArt.tone(color, 22.0, 26.0))
                views.setInt(R.id.widget_panel, "setImageAlpha", 0xEB)
                StyledNowPlayingWidget.clock(views, state, now, remaining = true)
            }
            MarqueeWidget::class.java -> {
                val line = if (empty) context.getString(R.string.widget_nothing_playing) else listOf(state.title, state.artist).filter { it.isNotBlank() }.joinToString("  ·  ")
                val cols = ((wDp - 28) / StyledNowPlayingWidget.ledPitchDp).toInt().coerceIn(24, 140)
                views.setImageViewBitmap(R.id.widget_marquee, WidgetArt.dotMatrix(line.uppercase(), cols, WidgetArt.tone(color, 80.0, 70.0), StyledNowPlayingWidget.ledPitchDp / 1.45f * d))
                views.setImageViewBitmap(R.id.widget_record, WidgetArt.record(cover, color, px(min(wDp * 0.4f, hDp * 0.72f))))
                views.setInt(R.id.widget_panel, "setColorFilter", WidgetArt.tone(color, 82.0, 36.0))
                StyledNowPlayingWidget.coverBitmap(views, cover, px(34), px(8))
                StyledNowPlayingWidget.clock(views, state, now, remaining = false)
            }
            CassetteWidget::class.java -> {
                val title = if (empty) context.getString(R.string.widget_nothing_playing) else state.title
                views.setImageViewBitmap(R.id.widget_tape, WidgetArt.cassette(cover, color, title, state.artist, state.upNext, state.playing, px(wDp), px(hDp), d))
                views.setContentDescription(R.id.widget_tape, if (empty || state.artist.isBlank()) title else "$title · ${state.artist}")
            }
            PocketWidget::class.java -> {
                StyledNowPlayingWidget.coverBitmap(views, cover, px(80), px(6))
                val (nowLine, nextLine) = StyledNowPlayingWidget.lyricPairAt(state.positionAt(SystemClock.elapsedRealtime()))
                StyledNowPlayingWidget.applyLyrics(views, nowLine.takeIf { it.isNotEmpty() }, nextLine.takeIf { it.isNotEmpty() }, StyledNowPlayingWidget.POCKET_TITLE_LINES)
                views.setInt(R.id.widget_body, "setColorFilter", WidgetArt.tone(color, 90.0, 16.0))
                StyledNowPlayingWidget.clock(views, state, now, remaining = false)
                views.setOnClickPendingIntent(R.id.widget_open, StyledNowPlayingWidget.openApp(context))
                views.setOnClickPendingIntent(R.id.widget_center, StyledNowPlayingWidget.playPause(context, state))
                views.setContentDescription(R.id.widget_center, context.getString(if (state.playing) R.string.widget_pause else R.string.widget_play))
            }
        }
        return views
    }
}
