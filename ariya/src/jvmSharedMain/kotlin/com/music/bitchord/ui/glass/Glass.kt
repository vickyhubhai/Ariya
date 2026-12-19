package com.music.bitchord.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The depth a glass surface sits at. A single opacity for everything is what makes glassmorphism
 * read as a grey filter; each level instead has its own fill, border and lift so a panel that
 * *holds* content stays quiet while a surface that *floats* over it wins.
 */
enum class GlassLevel { PANEL, CARD, RAISED, OVERLAY }

/**
 * One level's numbers, resolved for the theme in use.
 *
 * Pure data rather than a composable's local arithmetic: the fills are a gradient, the invariants
 * worth keeping (light glass stays more opaque than dark, no two levels collapse onto the same
 * alpha, every opacity stays inside 0–1) can then be reasoned about without a composition.
 */
data class GlassSpec(
    val fillTop: Float,
    val fillBottom: Float,
    val border: Float,
    val highlight: Float,
    val elevation: Dp,
) {
    init {
        require(fillTop in 0f..1f) { "fillTop is an opacity: $fillTop" }
        require(fillBottom in 0f..1f) { "fillBottom is an opacity: $fillBottom" }
    }

    /** The fill [fraction] of the way down the surface — the gradient the eye reads as glass. */
    fun opacityAt(fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        return fillTop + (fillBottom - fillTop) * t
    }
}

/**
 * Pure styling data for the glass layer. The screens never choose an alpha or a radius directly:
 * they ask for a level and a token, so Home and Settings cannot drift apart.
 */
object GlassTokens {

    object Radii {
        /** Sidebars, docks and settings groups. */
        val PANEL = 22.dp
        /** Artwork tiles and list cards. */
        val CARD = 16.dp
        /** Rows inside a group. */
        val ROW = 12.dp
        /** Chips, buttons and fields. */
        val PILL = 999.dp
    }

    object Spacing {
        val XS = 4.dp
        val S = 8.dp
        val M = 12.dp
        val L = 16.dp
        val XL = 24.dp
        val XXL = 32.dp
    }

    object Motion {
        /** Quick enough to feel like a response rather than an animation. */
        const val HOVER_MS = 140
        /** Barely more than a nudge — enough to acknowledge the pointer, not enough to jostle a shelf. */
        const val HOVER_SCALE = 1.03f
        /** A hero card is several hundred pixels wide; the same fraction would be a leap. */
        const val HERO_HOVER_SCALE = 1.012f
    }

    /**
     * How far a scrolling row dissolves into its panel at either end.
     *
     * The same as the page gutter, so the band is measured from the panel's edge to where the
     * first card starts: nothing is dimmed at rest, but a row that continues past the edge fades
     * out instead of being guillotined by the panel's rounded clip.
     */
    val EDGE_FADE = 16.dp

    /** How far a level floats above the one below it, in fill opacity. */
    private fun lift(level: GlassLevel): Float = when (level) {
        GlassLevel.PANEL -> 0f
        GlassLevel.CARD -> -0.10f
        GlassLevel.RAISED -> 0.06f
        GlassLevel.OVERLAY -> 0.14f
    }

    fun elevation(level: GlassLevel): Dp = when (level) {
        GlassLevel.PANEL -> 10.dp
        GlassLevel.CARD -> 4.dp
        GlassLevel.RAISED -> 16.dp
        GlassLevel.OVERLAY -> 24.dp
    }

    fun defaultShape(level: GlassLevel): Shape = when (level) {
        GlassLevel.PANEL -> RoundedCornerShape(Radii.PANEL)
        GlassLevel.CARD -> RoundedCornerShape(Radii.CARD)
        GlassLevel.RAISED -> RoundedCornerShape(Radii.CARD)
        GlassLevel.OVERLAY -> RoundedCornerShape(Radii.PANEL)
    }

    /**
     * The numbers for [level]. Dark glass is deliberately thinner than light glass: translucent
     * white over a bright page washes text out, translucent ink over a dark one does not.
     */
    fun spec(level: GlassLevel, dark: Boolean): GlassSpec {
        val lift = lift(level)
        val top = ((if (dark) 0.72f else 0.82f) + lift).coerceIn(0f, 1f)
        val bottom = (top - if (dark) 0.17f else 0.13f).coerceIn(0f, 1f)
        return GlassSpec(
            fillTop = top,
            fillBottom = bottom,
            border = (if (dark) 0.11f else 0.12f) + lift * 0.35f,
            highlight = (if (dark) 0.09f else 0.55f) + lift * 0.4f,
            elevation = elevation(level),
        )
    }
}

/**
 * The desktop's single glass switch.
 *
 * Settings → Appearance → "Reduce dynamic blur" flips it, and every [GlassSurface] then draws a
 * solid fill instead. It lives here rather than as a composition local so a page in this module can
 * honour the setting without the desktop module having to thread it through the whole window.
 * Named around "effects" rather than "glass" because the desktop shell already uses `DesktopGlass`
 * for one of its colour constants.
 */
object GlassEffects {
    /** False while the reduced-blur preference is on. */
    val enabled = mutableStateOf(true)

    /** False while the reduce-motion preference is on; hover and press stop moving. */
    val motionEnabled = mutableStateOf(true)
}

/** Per-subtree override, for a surface that must stay solid (or glass) regardless of the switch. */
val LocalGlassEnabled = compositionLocalOf { true }

/**
 * One translucent surface: a vertical gradient fill, a 1 dp hairline and a bright top edge.
 *
 * Compose Desktop has no backdrop filter — `Modifier.blur` blurs the node it is attached to, not
 * what is behind it — so the page's own floor (solid tint, artwork mesh when the ambient setting is
 * on, the OS window material on Windows 11 and macOS) is what the fill refracts. That is the
 * documented approach in `docs/desktop/DESIGN_SYSTEM.md`: one pre-blurred backdrop and translucent
 * layers over it, rather than re-blurring every panel every frame.
 *
 * With the blur preference on, the same layout is drawn with an opaque fill so contrast never drops.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    level: GlassLevel = GlassLevel.PANEL,
    shape: Shape = GlassTokens.defaultShape(level),
    enabled: Boolean = LocalGlassEnabled.current && GlassEffects.enabled.value,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f

    if (!enabled) {
        // Framed the same way as the glass, so turning the effect off moves no pixels.
        Box(
            modifier
                .clip(shape)
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.55f), shape),
        ) {
            content()
        }
        return
    }

    val spec = GlassTokens.spec(level, dark)
    // Light falls from above: the top of the sheet catches it, the bottom is a touch deeper.
    val topFill = (if (dark) scheme.surfaceVariant else Color.White).copy(alpha = spec.fillTop)
    val bottomFill = (if (dark) scheme.surface else Color.White).copy(alpha = spec.fillBottom)
    val edge = if (dark) {
        Color.White.copy(alpha = spec.border)
    } else {
        Color.Black.copy(alpha = spec.border)
    }

    Box(
        modifier
            .shadow(spec.elevation, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topFill, bottomFill)))
            .drawBehind {
                // One bright edge over the top half: a full outline reads as a card, this reads as glass.
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = spec.highlight),
                        1f to Color.Transparent,
                        endY = size.height * 0.5f,
                    ),
                )
            }
            .border(1.dp, edge, shape),
    ) {
        content()
    }
}

/** A glass group with generous internal padding — the container for a Home section or a Settings block. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    level: GlassLevel = GlassLevel.PANEL,
    shape: Shape = GlassTokens.defaultShape(level),
    contentPadding: PaddingValues = PaddingValues(GlassTokens.Spacing.L),
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(modifier = modifier, level = level, shape = shape) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}

/** The hairline used between rows inside a glass group. */
@Composable
fun glassDividerColor(): Color =
    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

/**
 * A card's answer to the pointer: it rises a little and casts a little more shadow.
 *
 * The :ariya counterpart of the shell's `Modifier.desktopHoverLift` - Home's cards are drawn in
 * this module, so the same behaviour has to exist here. The movement is small on purpose: a shelf
 * of twenty cards is a lot of motion if each one leaps. [GlassEffects.motionEnabled] turns it off
 * for anyone who has asked the app to hold still, leaving the card still clickable.
 */
@Composable
fun Modifier.glassHoverLift(
    shape: Shape = RoundedCornerShape(GlassTokens.Radii.CARD),
    scale: Float = GlassTokens.Motion.HOVER_SCALE,
    elevation: Dp = 18.dp,
): Modifier = composed {
    if (!GlassEffects.motionEnabled.value) return@composed this
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val lift by animateFloatAsState(
        targetValue = if (hovered) 1f else 0f,
        animationSpec = tween(GlassTokens.Motion.HOVER_MS),
        label = "glassHoverLift",
    )
    this
        .hoverable(interaction)
        .graphicsLayer {
            val grown = 1f + (scale - 1f) * lift
            scaleX = grown
            scaleY = grown
        }
        .shadow(elevation * lift, shape)
}

/**
 * Dissolves a scrolling row into its panel at the leading and trailing edges.
 *
 * A row that runs to the panel's border is otherwise cut by the panel's clip, artwork and caption
 * included, right where the corner starts to curve — which reads as a mistake rather than as "there
 * is more this way". Masking the content instead leaves the panel's own fill and hairline intact
 * underneath, so the row appears to sink into the glass.
 *
 * The content is drawn into an offscreen layer so the destination-in mask applies to this row alone
 * and not to the window behind it. One layer per visible panel, only while it is on screen.
 */
fun Modifier.glassEdgeFade(width: Dp = GlassTokens.EDGE_FADE): Modifier =
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val band = width.toPx()
            if (band <= 0f) return@drawWithContent
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    1f to Color.Black,
                    startX = 0f,
                    endX = band,
                ),
                blendMode = BlendMode.DstIn,
            )
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Black,
                    1f to Color.Transparent,
                    startX = size.width - band,
                    endX = size.width,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
