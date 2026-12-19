package com.music.bitchord.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.music.bitchord.ui.graphics.ColorUtils
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The palette carries two promises: that a theme change reaches every role the chrome draws with,
 * and that the theme the app ships with is still the one it shipped with. The dark table is the
 * contract — those hex values were the app's before there was a palette, and a palette that shifts
 * them is a redesign wearing a theme's name.
 */
class DesktopPaletteTest {

    @Test
    fun `the dark theme keeps the colours the window shipped with`() {
        val palette = desktopPalette(dark = true)
        assertTrue(palette.isDark)
        assertEquals(0xFF202020.toInt(), palette.background.toArgb())
        assertEquals(0xFF0D0D0F.toInt(), palette.surface.toArgb())
        assertEquals(0xFF1C1C1E.toInt(), palette.surfaceRaised.toArgb())
        assertEquals(0x8E8E93 or OPAQUE, palette.secondary.toArgb())
        assertEquals(0xFF2C2C2E.toInt(), palette.divider.toArgb())
        assertEquals(0xFFFF453A.toInt(), palette.destructive.toArgb())
        assertEquals(0xFA1A1A1D.toInt(), palette.cardFill.toArgb())
        assertEquals(0x1AFFFFFF, palette.rowHover.toArgb())
        assertEquals(0x1FFFFFFF, palette.cardEdge.toArgb())
        assertEquals(0xB324242A.toInt(), palette.barGlass.toArgb())
    }

    @Test
    fun `the shipped identity stays monochrome`() {
        val palette = desktopPalette(dark = true)
        assertEquals(Color.White.toArgb(), palette.accent.toArgb())
        assertEquals(Color.White.toArgb(), palette.ink.toArgb())
        assertEquals(Color.Black.toArgb(), palette.onAccent.toArgb())
    }

    @Test
    fun `the light theme inverts the page rather than the hex`() {
        val palette = desktopPalette(dark = false)
        assertFalse(palette.isDark)
        assertEquals(0xFFF2F2F7.toInt(), palette.background.toArgb())
        assertEquals(Color.White.toArgb(), palette.surface.toArgb())
        assertEquals(0xFF111114.toInt(), palette.ink.toArgb())
        // With no colour chosen the accent is the ink itself, and its label is the surface.
        assertEquals(palette.ink.toArgb(), palette.accent.toArgb())
        assertEquals(Color.White.toArgb(), palette.onAccent.toArgb())
        // The washes flip from white-at-low-alpha to black-at-low-alpha.
        assertTrue(palette.rowHover.luminance() < palette.background.luminance())
    }

    @Test
    fun `text reads on the page in both themes`() {
        val dark = desktopPalette(dark = true)
        assertTrue(contrastRatio(dark.ink, dark.background) >= 7f, "dark ink on the page")
        assertTrue(contrastRatio(dark.secondary, dark.background) >= 4f, "dark supporting text")

        val light = desktopPalette(dark = false)
        assertTrue(contrastRatio(light.ink, light.background) >= 7f, "light ink on the page")
        assertTrue(contrastRatio(light.secondary, light.background) >= 4f, "light supporting text")
    }

    @Test
    fun `pure black only has a dark theme to darken`() {
        val pure = desktopPalette(dark = true, pureBlack = true)
        assertEquals(Color.Black.toArgb(), pure.background.toArgb())
        assertEquals(Color.Black.toArgb(), pure.surface.toArgb())
        assertEquals(0xFF0A0A0B.toInt(), pure.surfaceRaised.toArgb())
        assertEquals(0xFA0A0A0C.toInt(), pure.cardFill.toArgb())
        // A card still has to read as a card on an OLED panel.
        assertNotEquals(pure.background.toArgb(), pure.cardFill.toArgb())

        // Light mode has no page dark enough to drop, so the switch leaves it where it was.
        assertEquals(
            desktopPalette(dark = false).background.toArgb(),
            desktopPalette(dark = false, pureBlack = true).background.toArgb(),
        )
    }

    @Test
    fun `a picked accent re-tints the palette and stays out of the monochrome default`() {
        val chosen = desktopPalette(dark = true, accent = Color(0xFFED5564))
        assertNotEquals(desktopPalette(dark = true).accent.toArgb(), chosen.accent.toArgb())
        assertTrue(chosen.onAccent.isLabelBlackOrWhite())
    }

    @Test
    fun `a picked accent is moved into the band the theme can draw with`() {
        val seeds = listOf(
            Color(0xFF000000),
            Color(0xFFFFFFFF),
            Color(0xFFFF0000),
            Color(0xFF00FF00),
            Color(0xFF0000FF),
            Color(0xFFED5564),
            Color(0xFF808080),
            Color(0xFF3B82F6),
        )
        seeds.forEach { seed ->
            val dark = hsl(desktopAccentFor(seed, dark = true))
            assertTrue(dark[2] in 0.62f..0.82f, "dark accent for $seed had lightness ${dark[2]}")
            val light = hsl(desktopAccentFor(seed, dark = false))
            assertTrue(light[2] in 0.26f..0.46f, "light accent for $seed had lightness ${light[2]}")
        }
    }

    @Test
    fun `black and white picks both come back usable`() {
        // Black on a dark page would be invisible as a glyph, white on a light one as a fill.
        assertTrue(hsl(desktopAccentFor(Color.Black, dark = true))[2] > 0.6f)
        assertTrue(hsl(desktopAccentFor(Color.White, dark = false))[2] < 0.5f)
    }

    @Test
    fun `a grey pick is not given a hue it never had`() {
        val grey = hsl(desktopAccentFor(Color(0xFF808080), dark = true))
        assertTrue(grey[1] < 0.02f, "a neutral swatch gained saturation ${grey[1]}")
    }

    @Test
    fun `a picked accent keeps its hue`() {
        val accent = desktopAccentFor(Color(0xFF3B82F6), dark = true)
        assertEquals(217f, hsl(accent)[0], 3f)
    }

    @Test
    fun `what sits on an accent is black or white, chosen by lightness`() {
        assertEquals(Color.Black.toArgb(), desktopOnColor(Color.White).toArgb())
        assertEquals(Color.White.toArgb(), desktopOnColor(Color.Black).toArgb())
        assertEquals(Color.White.toArgb(), desktopOnColor(Color(0xFF1B1B1F)).toArgb())
        assertEquals(Color.Black.toArgb(), desktopOnColor(Color(0xFFFFE082)).toArgb())
    }

    @Test
    fun `a colour survives the hex round trip`() {
        assertEquals("#ED5564", desktopColorToHex(Color(0xFFED5564)))
        assertEquals(Color(0xFFED5564).toArgb(), desktopColorFromHex("#ED5564")?.toArgb())
        assertEquals(Color(0xFFED5564).toArgb(), desktopColorFromHex("ed5564")?.toArgb())
        assertEquals(Color(0xFF000000).toArgb(), desktopColorFromHex("#000000")?.toArgb())
        assertEquals(Color(0xFFFFFFFF).toArgb(), desktopColorFromHex("#FFFFFF")?.toArgb())
    }

    @Test
    fun `every channel value survives the hex round trip`() {
        // A channel is stored as byte / 255f; truncating it on the way back out is off by one for
        // some bytes, and the value the field shows would not be the value that was saved.
        for (channel in 0..255) {
            val argb = OPAQUE or (channel shl 16) or ((255 - channel) shl 8) or (channel * 7 % 256)
            val hex = desktopColorToHex(Color(argb))
            assertEquals(argb, desktopColorFromHex(hex)?.toArgb(), "$hex came back as something else")
        }
    }

    @Test
    fun `something that is not a colour is rejected`() {
        listOf("", "#", "red", "#12345", "#1234567", "#GGGGGG", "  ", "#-12345").forEach {
            assertNull(desktopColorFromHex(it), "'$it' should not parse as a colour")
        }
    }

    private companion object {
        /** A fully opaque alpha byte, which every colour this app stores carries. */
        const val OPAQUE = 0xFF000000.toInt()
    }
}

/** HSL of a colour, in the three slots `ColorUtils` fills: hue in degrees, saturation, lightness. */
private fun hsl(color: Color): FloatArray = FloatArray(3).also {
    ColorUtils.colorToHSL(color.toArgb(), it)
}

private fun contrastRatio(a: Color, b: Color): Float {
    val lighter = maxOf(a.luminance(), b.luminance())
    val darker = minOf(a.luminance(), b.luminance())
    return (lighter + 0.05f) / (darker + 0.05f)
}

private fun Color.isLabelBlackOrWhite(): Boolean {
    val argb = toArgb()
    return argb == Color.Black.toArgb() || argb == Color.White.toArgb()
}
