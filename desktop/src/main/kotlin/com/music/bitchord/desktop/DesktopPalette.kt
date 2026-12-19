package com.music.bitchord.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.music.bitchord.ui.graphics.ColorUtils

/**
 * Every colour the desktop chrome is drawn in, resolved once per theme.
 *
 * Android reads the same roles from a Material 3 scheme generated off the user's seed colour. This
 * is the desktop's answer to that: the roles the window actually uses are named here rather than
 * baked into a hundred call sites, so switching the theme re-tints the whole app instead of the
 * handful of places that happened to go through `MaterialTheme.colorScheme`.
 *
 * The dark, monochrome values are the ones the app has always used and must stay byte-identical —
 * a palette is a way to reach the existing look, not a restyle of it.
 */
@Immutable
internal data class DesktopPalette(
    val isDark: Boolean,
    /** The page behind everything. */
    val background: Color,
    /** The window's opaque base: chrome, docks, anything that has to win against the page. */
    val surface: Color,
    val surfaceRaised: Color,
    /** Frosted pane fill, over the page backdrop. */
    val glass: Color,
    val glassStrong: Color,
    /** The floating bars in the narrow layout. */
    val barGlass: Color,
    val barEdge: Color,
    /** Brand: selected states, links, the fill of the primary button. */
    val accent: Color,
    /** What sits on [accent]. */
    val onAccent: Color,
    /** Primary text and glyphs. */
    val ink: Color,
    /** Supporting text, inactive glyphs. */
    val secondary: Color,
    val divider: Color,
    val destructive: Color,
    val cardFill: Color,
    val cardInsetFill: Color,
    val cardEdge: Color,
    val rowHover: Color,
    val scrim: Color,
)

/**
 * The palette for one theme.
 *
 * [accent] is the user's chosen colour, or null for the monochrome identity the app ships with:
 * white on dark, near-black on light. The accent is moved into a legible band rather than used
 * raw — see [desktopAccentFor] — and what sits on it is picked by contrast, so a dark pick in
 * light mode and a pale one in dark mode both end up readable.
 */
internal fun desktopPalette(
    dark: Boolean,
    accent: Color? = null,
    pureBlack: Boolean = false,
): DesktopPalette = if (dark) {
    val resolvedAccent = accent?.let { desktopAccentFor(it, dark = true) } ?: Color.White
    DesktopPalette(
        isDark = true,
        background = if (pureBlack) Color.Black else DARK_BACKGROUND,
        surface = if (pureBlack) Color.Black else DARK_SURFACE,
        surfaceRaised = if (pureBlack) PURE_BLACK_RAISED else DARK_SURFACE_RAISED,
        glass = DARK_GLASS,
        glassStrong = DARK_GLASS_STRONG,
        barGlass = DARK_BAR_GLASS,
        barEdge = DARK_BAR_EDGE,
        accent = resolvedAccent,
        onAccent = desktopOnColor(resolvedAccent),
        ink = Color.White,
        secondary = DARK_SECONDARY,
        divider = DARK_DIVIDER,
        destructive = DARK_DESTRUCTIVE,
        cardFill = if (pureBlack) PURE_BLACK_CARD_FILL else DARK_CARD_FILL,
        cardInsetFill = DARK_CARD_INSET_FILL,
        cardEdge = DARK_CARD_EDGE,
        rowHover = DARK_ROW_HOVER,
        scrim = DARK_SCRIM,
    )
} else {
    val resolvedAccent = accent?.let { desktopAccentFor(it, dark = false) } ?: LIGHT_INK
    DesktopPalette(
        isDark = false,
        background = LIGHT_BACKGROUND,
        surface = LIGHT_SURFACE,
        surfaceRaised = LIGHT_SURFACE_RAISED,
        glass = LIGHT_GLASS,
        glassStrong = LIGHT_GLASS_STRONG,
        barGlass = LIGHT_BAR_GLASS,
        barEdge = LIGHT_BAR_EDGE,
        accent = resolvedAccent,
        onAccent = desktopOnColor(resolvedAccent),
        ink = LIGHT_INK,
        secondary = LIGHT_SECONDARY,
        divider = LIGHT_DIVIDER,
        destructive = LIGHT_DESTRUCTIVE,
        cardFill = LIGHT_CARD_FILL,
        cardInsetFill = LIGHT_CARD_INSET_FILL,
        cardEdge = LIGHT_CARD_EDGE,
        rowHover = LIGHT_ROW_HOVER,
        scrim = LIGHT_SCRIM,
    )
}

/**
 * The chosen colour, moved into the band the theme can draw text and filled buttons in.
 *
 * A raw pick such as pure blue is unreadable as a glyph on a dark page and as a button fill under
 * white text on a light one, so the hue is kept and the lightness brought into range. A colour
 * that is nearly grey is left as it is: raising a saturation floor on #808080 does not make it
 * "more colourful", it invents a hue that the user never chose.
 */
internal fun desktopAccentFor(seed: Color, dark: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    val chroma = maxOf(seed.red, seed.green, seed.blue) - minOf(seed.red, seed.green, seed.blue)
    if (chroma > NEUTRAL_CHROMA) {
        hsl[1] = hsl[1].coerceIn(MIN_ACCENT_SATURATION, 1f)
    }
    hsl[2] = if (dark) {
        hsl[2].coerceIn(ACCENT_DARK_LIGHTNESS, ACCENT_DARK_LIGHTNESS_MAX)
    } else {
        hsl[2].coerceIn(ACCENT_LIGHT_LIGHTNESS, ACCENT_LIGHT_LIGHTNESS_MAX)
    }
    return Color(ColorUtils.HSLToColor(hsl))
}

/** Black or white, whichever reads on [color]. */
internal fun desktopOnColor(color: Color): Color =
    if (color.luminance() > ON_COLOR_LUMINANCE_CUTOFF) Color.Black else Color.White

/** The palette in force. Provided once at the root of the window by [AriyaDesktopApp]. */
internal val LocalDesktopPalette = staticCompositionLocalOf { desktopPalette(dark = true) }

/**
 * The palette's roles as the tokens the chrome was already written against.
 *
 * These are composable getters rather than plain vals so that every existing call site — there are
 * a few hundred — keeps compiling unchanged while following the theme. A call made outside
 * composition (a `Modifier` extension that is not `@Composable`) has to take the colour as a
 * parameter instead, which is also the correct shape: it is not the modifier's colour to choose.
 */
internal val DesktopBackground: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.background

internal val DesktopSurface: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.surface

internal val DesktopSurfaceRaised: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.surfaceRaised

internal val DesktopGlass: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.glass

internal val DesktopGlassStrong: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.glassStrong

internal val DesktopBarGlass: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.barGlass

internal val DesktopBarEdge: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.barEdge

internal val DesktopAccent: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.accent

internal val DesktopOnAccent: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.onAccent

/** Primary text and glyphs: the one token that is white in dark and near-black in light. */
internal val DesktopInk: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.ink

/** Text on an accent-filled control. */
internal val DesktopOnInk: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.onAccent

internal val DesktopSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.secondary

internal val DesktopDivider: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.divider

internal val DesktopDestructive: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.destructive

internal val DesktopCardFill: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.cardFill

internal val DesktopCardInsetFill: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.cardInsetFill

internal val DesktopCardEdge: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.cardEdge

internal val DesktopRowHover: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.rowHover

internal val DesktopScrim: Color
    @Composable @ReadOnlyComposable get() = LocalDesktopPalette.current.scrim

// The dark table, unchanged since the first Windows build: a neutral page, a darker chrome and a
// white accent, which is what makes the artwork behind it carry all of the colour.
private val DARK_BACKGROUND = Color(0xFF202020)
private val DARK_SURFACE = Color(0xFF0D0D0F)
private val DARK_SURFACE_RAISED = Color(0xFF1C1C1E)
private val DARK_GLASS = Color(0x661C1C1E)
private val DARK_GLASS_STRONG = Color(0xCC0D0D0F)
private val DARK_BAR_GLASS = Color(0xB324242A)
private val DARK_BAR_EDGE = Color(0x1AFFFFFF)
private val DARK_SECONDARY = Color(0xFF8E8E93)
private val DARK_DIVIDER = Color(0xFF2C2C2E)
private val DARK_DESTRUCTIVE = Color(0xFFFF453A)
private val DARK_CARD_FILL = Color(0xFA1A1A1D)
private val DARK_CARD_INSET_FILL = Color(0x14FFFFFF)
private val DARK_CARD_EDGE = Color(0x1FFFFFFF)
private val DARK_ROW_HOVER = Color(0x1AFFFFFF)
private val DARK_SCRIM = Color(0x8C000000)

// Pure black drops the page and the chrome to black and keeps the raised tones just above it, so
// a card still reads as a card on an OLED panel.
private val PURE_BLACK_RAISED = Color(0xFF0A0A0B)
private val PURE_BLACK_CARD_FILL = Color(0xFA0A0A0C)

// The light table inverts the relationship rather than the hex: the page is the grey, the chrome
// is white, and the washes are black at low alpha instead of white.
private val LIGHT_BACKGROUND = Color(0xFFF2F2F7)
private val LIGHT_SURFACE = Color(0xFFFFFFFF)
private val LIGHT_SURFACE_RAISED = Color(0xFFF7F7FA)
private val LIGHT_GLASS = Color(0x66FFFFFF)
private val LIGHT_GLASS_STRONG = Color(0xCCFFFFFF)
private val LIGHT_BAR_GLASS = Color(0xB8FFFFFF)
private val LIGHT_BAR_EDGE = Color(0x14000000)
private val LIGHT_INK = Color(0xFF111114)
private val LIGHT_SECONDARY = Color(0xFF6C6C70)
private val LIGHT_DIVIDER = Color(0xFFD9D9DE)
private val LIGHT_DESTRUCTIVE = Color(0xFFD70015)
private val LIGHT_CARD_FILL = Color(0xFAFFFFFF)
private val LIGHT_CARD_INSET_FILL = Color(0x08000000)
private val LIGHT_CARD_EDGE = Color(0x16000000)
private val LIGHT_ROW_HOVER = Color(0x0F000000)
private val LIGHT_SCRIM = Color(0x66000000)

/** Below this a swatch is grey to the eye, whatever hue HSL assigns it. */
private const val NEUTRAL_CHROMA = 0.06f
private const val MIN_ACCENT_SATURATION = 0.45f
private const val ACCENT_DARK_LIGHTNESS = 0.64f
private const val ACCENT_DARK_LIGHTNESS_MAX = 0.80f
private const val ACCENT_LIGHT_LIGHTNESS = 0.28f
private const val ACCENT_LIGHT_LIGHTNESS_MAX = 0.44f

/** Above this a surface wants black on it; below it, white. */
private const val ON_COLOR_LUMINANCE_CUTOFF = 0.55f
