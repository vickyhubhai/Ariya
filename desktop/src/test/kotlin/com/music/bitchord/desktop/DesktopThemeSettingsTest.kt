package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What is written to preferences outlives the build that wrote it, so a value this version does not
 * recognise has to land on the shipped look rather than on an exception or a blank window.
 */
class DesktopThemeSettingsTest {

    @Test
    fun `every theme mode is read back from its stored id`() {
        DesktopThemeMode.entries.forEach { mode ->
            assertEquals(mode, DesktopThemeMode.stored(mode.id))
        }
    }

    @Test
    fun `an unknown or missing theme mode falls back to the shipped dark theme`() {
        assertEquals(DesktopThemeMode.DARK, DesktopThemeMode.stored(""))
        assertEquals(DesktopThemeMode.DARK, DesktopThemeMode.stored("solarized"))
        assertEquals(DesktopThemeMode.DARK, DesktopThemeMode.stored("DARK"))
    }

    @Test
    fun `every accent source is read back from its stored id`() {
        DesktopAccentSource.entries.forEach { source ->
            assertEquals(source, DesktopAccentSource.stored(source.id))
        }
    }

    @Test
    fun `an unknown accent source falls back to the monochrome identity`() {
        assertEquals(DesktopAccentSource.DEFAULT, DesktopAccentSource.stored(""))
        assertEquals(DesktopAccentSource.DEFAULT, DesktopAccentSource.stored("wallpaper"))
    }
}
