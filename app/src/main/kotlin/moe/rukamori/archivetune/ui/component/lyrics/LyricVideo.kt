/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 *
 * Adapted from OpenTune's lyric-video frame renderer (ui/share/LyricVideo.kt).
 */
package moe.rukamori.archivetune.ui.component.lyrics

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** One word of a timed lyric line, as used by [LyricVideo]. */
internal data class VideoLyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

/** One timed lyric line for [LyricVideo]; [words] empty when the source has no word timing. */
internal data class VideoLyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<VideoLyricWord> = emptyList(),
)

/** An album's animated cover as a video background; null uses the ambient colours path. */
internal fun interface LyricVideoMotion {
    fun draw(c: Canvas, ms: Long, dst: RectF)
}

/** Cover/brand helpers for lyric cards and videos. */
internal object LyricVideoArt {
    fun centerSquare(b: Bitmap): Bitmap {
        val side = minOf(b.width, b.height)
        if (b.width == b.height) return b
        return Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
    }

    /**
     * The cover shrunk to a few dozen pixels and box-blurred three times over,
     * stretched back up with filtering into a smooth wash of the cover's colours.
     */
    fun blurred(cover: Bitmap, side: Int = 48, radius: Int = 4): Bitmap {
        val small = Bitmap.createScaledBitmap(cover, side, side, true)
        val px = IntArray(side * side)
        small.getPixels(px, 0, side, 0, 0, side, side)
        val tmp = IntArray(px.size)
        repeat(3) {
            boxPass(px, tmp, side, radius, horizontal = true)
            boxPass(tmp, px, side, radius, horizontal = false)
        }
        return Bitmap.createBitmap(px, side, side, Bitmap.Config.ARGB_8888)
    }

    private fun boxPass(src: IntArray, dst: IntArray, side: Int, r: Int, horizontal: Boolean) {
        for (line in 0 until side) {
            for (i in 0 until side) {
                var rs = 0; var gs = 0; var bs = 0; var n = 0
                for (k in -r..r) {
                    val j = (i + k).coerceIn(0, side - 1)
                    val p = if (horizontal) src[line * side + j] else src[j * side + line]
                    rs += (p shr 16) and 0xFF; gs += (p shr 8) and 0xFF; bs += p and 0xFF; n++
                }
                val v = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
                if (horizontal) dst[line * side + i] = v else dst[i * side + line] = v
            }
        }
    }

    private const val BRAND = "Ariya"

    private fun brandPaint(height: Float, colour: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        textSize = height * 0.82f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    /** How wide [drawBrand] draws at [height]: the logo (if any), a gap and the name. */
    fun brandWidth(height: Float, hasLogo: Boolean): Float =
        (if (hasLogo) height + height * 0.35f else 0f) + brandPaint(height, Color.WHITE).measureText(BRAND)

    /** The Ariya wordmark (with the app logo when supplied), ending at [right], centred on [centerY]. */
    fun drawBrand(c: Canvas, right: Float, centerY: Float, height: Float, colour: Int, logo: Bitmap?) {
        val text = brandPaint(height, colour)
        val textW = text.measureText(BRAND)
        c.drawText(BRAND, right - textW, centerY - (text.ascent() + text.descent()) / 2f, text)
        if (logo != null) {
            val left = right - textW - height * 0.35f - height
            c.drawBitmap(logo, null, RectF(left, centerY - height / 2f, left + height, centerY + height / 2f), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
    }
}

/**
 * A lyric video's frames: the picked lines sung in time over the cover's colours
 * drifting like liquid (or an animated cover via [motion]), with the song's
 * cover, title and artist at the foot. Every frame is drawn from the time
 * alone, so the preview in the sheet and the video saved are the same frames.
 */
internal class LyricVideo(
    private val lines: List<VideoLyricLine>,
    private val cover: Bitmap?,
    private val motion: LyricVideoMotion?,
    private val title: String,
    private val artist: String,
    private val layout: Layout,
    private val showLogo: Boolean,
    private val logo: Bitmap? = null,
    val width: Int = WIDTH,
    val height: Int = HEIGHT,
) {
    enum class Layout { STORY, CARD }

    companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1920
        const val FPS = 30
        /** The longest video made: a story's own limit is a minute; half that keeps it to the part. */
        const val MAX_MS = 30_000L
        private const val LEAD_MS = 700L
        private const val DIM = 0.42f
        private const val TAIL_MS = 1_200L
        private const val PAGE_LEAD_MS = 450L
        private const val PAGE_FADE_MS = 420f
        private const val FADE_MS = 420f

        /**
         * The lines a video of [picked] covers, cut to [MAX_MS], with ends filled in where a
         * source leaves them open (the next line's start, or three seconds).
         */
        fun span(picked: List<VideoLyricLine>): List<VideoLyricLine> {
            val sorted = picked.filter { it.text.isNotBlank() }.sortedBy { it.startMs }
            if (sorted.isEmpty()) return emptyList()
            val ended = sorted.mapIndexed { i, l ->
                val next = sorted.getOrNull(i + 1)?.startMs
                val end = when {
                    l.endMs > l.startMs -> l.endMs
                    next != null -> next
                    else -> l.startMs + 3_000
                }
                l.copy(endMs = end)
            }
            val first = ended.first().startMs
            return ended.filter { it.startMs - first < MAX_MS - LEAD_MS - TAIL_MS }
        }

        fun startOf(lines: List<VideoLyricLine>): Long = (lines.first().startMs - LEAD_MS).coerceAtLeast(0)

        fun lengthOf(lines: List<VideoLyricLine>): Long =
            (min(lines.last().endMs + TAIL_MS, startOf(lines) + MAX_MS) - startOf(lines)).coerceAtLeast(3_000)

        private fun ease(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            return 1f - (1f - t).pow(4)
        }
    }

    val startMs = startOf(lines)
    val lengthMs = lengthOf(lines)

    private val story = layout == Layout.STORY
    private val w = width.toFloat()
    private val h = height.toFloat()

    private val bg = Bitmap.createBitmap(width / 4, height / 4, Bitmap.Config.ARGB_8888)
    private val bgCanvas = Canvas(bg)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val blurredCover = cover?.let { LyricVideoArt.blurred(LyricVideoArt.centerSquare(it), 48, 4) }
    private val square = cover?.let(LyricVideoArt::centerSquare)
    private val palette = palette(cover)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lights = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val margin = w * 0.08f
    private val card = RectF(w * 0.11f, h * 0.24f, w * 0.89f, h * 0.76f)
    private val footH = if (story) w * 0.14f else card.height() * 0.17f
    private val area = if (story) RectF(margin, h * 0.16f, w - margin, h - margin - footH - h * 0.04f)
        else RectF(card.left + card.width() * 0.08f, card.top + card.height() * 0.07f, card.right - card.width() * 0.08f, card.bottom - footH - card.height() * 0.04f)
    private val laid = fit()
    private val textSize = laid.size
    private val gap = textSize * 0.5f
    private val dimPaint = laid.dimPaint
    private val litPaint = laid.litPaint
    private val dim = laid.dim
    private val lit = laid.lit
    private val pages: List<IntRange>
    private val lineTop = FloatArray(lines.size)
    init {
        val out = mutableListOf<IntRange>()
        var from = 0
        while (from < lines.size) {
            var to = from
            var height = dim[from].height.toFloat()
            while (to + 1 < lines.size && height + gap + dim[to + 1].height <= area.height()) {
                to++
                height += gap + dim[to].height
            }
            var y = area.top + (area.height() - height) * 0.42f
            for (i in from..to) { lineTop[i] = y; y += dim[i].height + gap }
            out += from..to
            from = to + 1
        }
        pages = out
    }
    private val lift = textSize * 0.13f
    private val glow = textSize * 0.42f
    private val wordSpans = lines.map { spans(it) }

    private class Laid(val size: Float, val dimPaint: TextPaint, val litPaint: TextPaint, val dim: List<StaticLayout>, val lit: List<StaticLayout>)

    private fun fit(): Laid {
        var size = if (story) w * 0.074f else w * 0.056f
        val smallest = if (story) w * 0.056f else w * 0.044f
        while (true) {
            val d = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = size; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            val l = TextPaint(d)
            val dimLayouts = lines.map { build(it.text, d) }
            val total = dimLayouts.sumOf { it.height.toDouble() } + size * 0.5f * (lines.size - 1)
            if (total <= area.height() || size <= smallest) {
                return Laid(size, d, l, dimLayouts, lines.map { build(it.text, l) })
            }
            size = max(smallest, size * 0.93f)
        }
    }

    private fun build(text: String, p: TextPaint) =
        StaticLayout.Builder.obtain(text, 0, text.length, p, area.width().toInt())
            .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.04f)
            .setIncludePad(false)
            .build()

    fun draw(c: Canvas, t: Long) {
        val song = startMs + t
        background(t)
        c.drawBitmap(bg, null, RectF(0f, 0f, w, h), bgPaint)
        shade.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.argb(70, 0, 0, 0), Color.argb(95, 0, 0, 0), Color.argb(170, 0, 0, 0)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, shade)

        if (!story) {
            val r = w * 0.05f
            paint.color = Color.argb(88, 0, 0, 0)
            c.drawRoundRect(card, r, r, paint)
            paint.color = Color.argb(18, 255, 255, 255)
            c.drawRoundRect(card, r, r, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = w * 0.0025f
            paint.color = Color.argb(60, 255, 255, 255)
            c.drawRoundRect(card, r, r, paint)
            paint.style = Paint.Style.FILL
        }

        lyrics(c, song)
        foot(c)
        if (showLogo) {
            val bh = w * (if (story) 0.036f else 0.028f)
            if (story) LyricVideoArt.drawBrand(c, w - margin, margin + bh, bh, Color.argb(235, 255, 255, 255), logo)
            else LyricVideoArt.drawBrand(c, card.right - card.width() * 0.07f, card.bottom - footH * 0.5f, bh, Color.argb(210, 255, 255, 255), logo)
        }

        val fade = min(1f, t / 350f) * min(1f, (lengthMs - t) / 450f)
        if (fade < 1f) {
            paint.color = Color.argb(((1f - fade.coerceIn(0f, 1f)) * 255).toInt(), 0, 0, 0)
            c.drawRect(0f, 0f, w, h, paint)
        }
    }

    private fun background(t: Long) {
        val bw = bg.width.toFloat()
        val bh = bg.height.toFloat()
        bgCanvas.drawColor(Color.BLACK)
        val m = motion
        if (m != null) {
            val side = bh * (1.05f + 0.06f * (t / lengthMs.toFloat()))
            m.draw(bgCanvas, t, RectF((bw - side) / 2f, (bh - side) / 2f, (bw + side) / 2f, (bh + side) / 2f))
            return
        }
        val s = t / 1000f
        blurredCover?.let { b ->
            val side = bh * 1.9f
            bgCanvas.save()
            bgCanvas.rotate(s * 7f, bw / 2f, bh / 2f)
            bgPaint.alpha = 255
            bgCanvas.drawBitmap(b, null, RectF((bw - side) / 2f, (bh - side) / 2f, (bw + side) / 2f, (bh + side) / 2f), bgPaint)
            bgCanvas.restore()
        } ?: bgCanvas.drawColor(palette[0])
        palette.forEachIndexed { i, colour ->
            val sp = 0.21f + i * 0.07f
            val x = bw * (0.5f + 0.42f * sin(s * sp + i * 1.7f))
            val y = bh * (0.5f + 0.40f * cos(s * sp * 0.8f + i * 2.3f))
            val r = bh * (0.42f + 0.08f * sin(s * 0.5f + i))
            lights.shader = RadialGradient(x, y, r, Color.argb(150, Color.red(colour), Color.green(colour), Color.blue(colour)), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            bgCanvas.drawCircle(x, y, r, lights)
        }
    }

    private fun palette(cover: Bitmap?): List<Int> {
        cover ?: return listOf(Color.rgb(48, 26, 92), Color.rgb(120, 40, 140), Color.rgb(30, 80, 160), Color.rgb(170, 60, 110))
        val tiny = Bitmap.createScaledBitmap(LyricVideoArt.centerSquare(cover), 6, 6, true)
        val all = (0 until 36).map { tiny.getPixel(it % 6, it / 6) }
        val picked = mutableListOf(all.maxBy { saturation(it) * lightness(it) })
        while (picked.size < 4) picked += all.maxBy { c -> picked.minOf { distance(it, c) } }
        return picked.map { lift(it) }
    }

    private fun saturation(c: Int): Float {
        val mx = max(Color.red(c), max(Color.green(c), Color.blue(c)))
        val mn = min(Color.red(c), min(Color.green(c), Color.blue(c)))
        return if (mx == 0) 0f else (mx - mn) / mx.toFloat()
    }

    private fun lightness(c: Int) = (Color.red(c) + Color.green(c) + Color.blue(c)) / 765f + 0.2f

    private fun distance(a: Int, b: Int): Int =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))

    private fun lift(c: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(c, hsv)
        hsv[1] = (hsv[1] * 1.25f).coerceAtMost(1f)
        hsv[2] = (hsv[2] * 1.15f + 0.08f).coerceAtMost(1f)
        return Color.HSVToColor(hsv)
    }

    private fun pageAt(p: Int): Long = if (p == 0) Long.MIN_VALUE else lines[pages[p].first].startMs - PAGE_LEAD_MS

    private fun lyrics(c: Canvas, song: Long) {
        val page = pages.indices.last { pageAt(it) <= song }
        val k = if (page == 0) 1f else ((song - pageAt(page)) / PAGE_FADE_MS).coerceIn(0f, 1f)
        if (k < 1f) for (i in pages[page - 1]) line(c, i, song, 1f - k)
        for (i in pages[page]) line(c, i, song, k)
    }

    private fun line(c: Canvas, i: Int, song: Long, shown: Float) {
        if (shown <= 0f) return
        val l = lines[i]
        val next = lines.getOrNull(i + 1)?.startMs ?: (l.endMs + 600)
        val on = when {
            song < l.startMs -> 0f
            song < next -> ease((song - l.startMs) / FADE_MS)
            else -> 1f - ease((song - next) / FADE_MS)
        }
        val rest = if (song >= next) DIM + 0.08f else DIM
        c.save()
        c.translate(area.left, lineTop[i])
        val words = wordSpans[i]
        if (on <= 0f) {
            dimPaint.alpha = (255 * rest * shown).toInt()
            dim[i].draw(c)
        } else if (words == null) {
            c.translate(0f, -lift * on)
            dimPaint.alpha = (255 * rest * (1f - on) * shown).toInt()
            dim[i].draw(c)
            lit(on * shown, on)
            lit[i].draw(c)
        } else {
            for ((range, timing) in words) word(c, i, range, timing, song, on, rest, shown)
        }
        litPaint.shader = null
        litPaint.clearShadowLayer()
        c.restore()
    }

    private fun word(c: Canvas, i: Int, range: IntRange, timing: VideoLyricLine, song: Long, on: Float, rest: Float, shown: Float) {
        val layout = dim[i]
        val sung = when {
            song <= timing.startMs -> 0f
            song >= timing.endMs -> 1f
            else -> (song - timing.startMs).toFloat() / (timing.endMs - timing.startMs)
        }
        val row = layout.getLineForOffset(range.first)
        val rowStart = layout.getLineStart(row)
        val rowEnd = layout.getLineEnd(row)
        val a = layout.getPrimaryHorizontal(range.first)
        val b = if (range.last + 1 >= rowEnd) layout.getLineRight(row) else layout.getPrimaryHorizontal(range.last + 1)
        val left = min(a, b)
        val right = max(a, b)
        val clip = RectF(
            if (range.first <= rowStart) left - glow else left,
            layout.getLineTop(row) - if (row == 0) glow else 0f,
            if (range.last + 1 >= rowEnd) right + glow else right,
            layout.getLineBottom(row) + if (row == layout.lineCount - 1) glow else 0f,
        )
        c.save()
        c.translate(0f, -lift * ease(min(1f, sung * 1.6f)) * on)
        c.clipRect(clip)
        dimPaint.alpha = (255 * rest * shown).toInt()
        layout.draw(c)
        if (sung > 0f) {
            if (sung < 1f) {
                val rtl = a > b
                val x = if (rtl) right - (right - left) * sung else left + (right - left) * sung
                val feather = textSize * 0.6f
                litPaint.shader = if (rtl) LinearGradient(x + feather, 0f, x - feather * 0.25f, 0f, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                    else LinearGradient(x - feather, 0f, x + feather * 0.25f, 0f, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            } else litPaint.shader = null
            lit(on * shown, on)
            lit[i].draw(c)
        }
        c.restore()
    }

    private fun lit(alpha: Float, on: Float) {
        litPaint.alpha = (255 * alpha).toInt()
        litPaint.setShadowLayer(glow * 0.55f, 0f, 0f, Color.argb((150 * on * alpha).toInt(), 255, 255, 255))
    }

    private fun spans(line: VideoLyricLine): List<Pair<IntRange, VideoLyricLine>>? {
        if (line.words.isEmpty()) return null
        var from = 0
        val found = mutableListOf<Pair<Int, VideoLyricWord>>()
        for (word in line.words) {
            val text = word.text.trim()
            if (text.isEmpty()) continue
            val at = line.text.indexOf(text, from)
            if (at < 0) return null
            found += at to VideoLyricWord(word.startMs, max(word.endMs, word.startMs + 1), text)
            from = at + text.length
        }
        if (found.isEmpty()) return null
        return found.mapIndexed { k, (at, timing) ->
            val start = if (k == 0) 0 else at
            val end = found.getOrNull(k + 1)?.first ?: line.text.length
            (start until end) to VideoLyricLine(timing.startMs, timing.endMs, timing.text, emptyList())
        }
    }

    private fun foot(c: Canvas) {
        val left = if (story) margin else card.left + card.width() * 0.07f
        val right = if (story) w - margin else card.right - card.width() * 0.07f
        val thumb = if (story) footH else footH * 0.62f
        val top = if (story) h - margin - thumb else card.bottom - footH / 2f - thumb / 2f
        if (!story) {
            paint.color = Color.argb(26, 255, 255, 255)
            c.save()
            c.clipRect(card.left, card.bottom - footH, card.right, card.bottom)
            c.drawRoundRect(card, w * 0.05f, w * 0.05f, paint)
            c.restore()
        }
        val rect = RectF(left, top, left + thumb, top + thumb)
        square?.let { s ->
            c.save()
            c.clipPath(Path().apply { addRoundRect(rect, thumb * 0.14f, thumb * 0.14f, Path.Direction.CW) })
            c.drawBitmap(s, null, rect, image)
            c.restore()
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = thumb * 0.3f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 255, 255, 255); textSize = thumb * 0.25f }
        val x = if (square != null) rect.right + thumb * 0.28f else left
        val room = right - x - if (!story && showLogo) LyricVideoArt.brandWidth(w * 0.028f, logo != null) + thumb * 0.3f else 0f
        c.drawText(TextUtils.ellipsize(title, titlePaint, room, TextUtils.TruncateAt.END).toString(), x, top + thumb * 0.45f, titlePaint)
        c.drawText(TextUtils.ellipsize(artist, artistPaint, room, TextUtils.TruncateAt.END).toString(), x, top + thumb * 0.82f, artistPaint)
    }
}
