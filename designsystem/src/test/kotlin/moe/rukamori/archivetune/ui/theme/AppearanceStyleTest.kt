/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceStyleTest {

    private val lightScheme = lightColorScheme()
    private val darkScheme = darkColorScheme()

    @Test
    fun `every appearance style resolves valid distinct visual parameters`() {
        val specs = AppearanceStyle.entries.map { style ->
            resolveAppearanceSpec(
                style = style,
                darkTheme = true,
                pureBlack = false,
                colorScheme = darkScheme,
            )
        }

        assertEquals(AppearanceStyle.entries.size, specs.size)
        // Each preset produces a distinct glass background or surface treatment
        assertEquals(specs.size, specs.map { it.style }.distinct().size)
    }

    @Test
    fun `frosted clear and liquid glass keep blur enabled with expected relative clarity`() {
        val frosted = resolveAppearanceSpec(AppearanceStyle.FROSTED_GLASS, darkTheme = true, pureBlack = false, darkScheme)
        val clear = resolveAppearanceSpec(AppearanceStyle.CLEAR_GLASS, darkTheme = true, pureBlack = false, darkScheme)
        val liquid = resolveAppearanceSpec(AppearanceStyle.LIQUID_GLASS, darkTheme = true, pureBlack = false, darkScheme)

        assertTrue(frosted.blurEnabled)
        assertTrue(clear.blurEnabled)
        assertTrue(liquid.blurEnabled)

        assertTrue(clear.blurRadiusMultiplier < frosted.blurRadiusMultiplier)
        assertTrue(clear.hazeTintAlpha < frosted.hazeTintAlpha)
        assertTrue(liquid.blurRadiusMultiplier > frosted.blurRadiusMultiplier)
        assertTrue(liquid.hasLiquidSheen)
        assertFalse(frosted.hasLiquidSheen)
        assertFalse(clear.hasLiquidSheen)
    }

    @Test
    fun `minimal and dark amoled disable heavy blur and honor dark amoled contrast`() {
        val minimalLight = resolveAppearanceSpec(AppearanceStyle.MINIMAL, darkTheme = false, pureBlack = false, lightScheme)
        assertFalse(minimalLight.blurEnabled)
        assertEquals(0f, minimalLight.blurRadiusMultiplier)
        assertEquals(1.0f, minimalLight.hazeTintAlpha)
        assertFalse(minimalLight.isDark)
        assertFalse(minimalLight.isAmoled)

        // DARK_AMOLED forces dark & AMOLED even when darkTheme = false and pureBlack = false
        val amoled = resolveAppearanceSpec(AppearanceStyle.DARK_AMOLED, darkTheme = false, pureBlack = false, darkScheme)
        assertTrue(amoled.isDark)
        assertTrue(amoled.isAmoled)
        assertFalse(amoled.blurEnabled)
        assertEquals(0f, amoled.blurRadiusMultiplier)
        assertEquals(Color.Black, amoled.navigationBarColor)
        assertEquals(Color.Black, amoled.navigationRailColor)
        assertEquals(0.75.dp, amoled.borderStrokeWidth)
    }
}
