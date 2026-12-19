package com.music.bitchord.desktop

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** Each desktop keeps Ariya's cache and analysis data where that desktop's own tools look. */
class DesktopPathsTest {

    private val home: Path = Path.of("C:/Users/test")

    @Test
    fun `windows uses LocalAppData`() {
        val local = Path.of("C:/Users/test/AppData/Local")
        assertEquals(local.resolve("Ariya"), DesktopPaths.cacheRoot(true, false, home, null, local))
        assertEquals(local.resolve("Ariya"), DesktopPaths.dataRoot(true, false, home, null, local))
    }

    @Test
    fun `macos uses Library Caches and Application Support`() {
        assertEquals(
            home.resolve("Library/Caches/Ariya"),
            DesktopPaths.cacheRoot(false, true, home, null, null),
        )
        assertEquals(
            home.resolve("Library/Application Support/Ariya"),
            DesktopPaths.dataRoot(false, true, home, null, null),
        )
    }

    @Test
    fun `linux honours XDG and otherwise follows the conventional home folders`() {
        assertEquals(
            Path.of("/tmp/xdg-cache/Ariya"),
            DesktopPaths.cacheRoot(false, false, home, Path.of("/tmp/xdg-cache"), null),
        )
        assertEquals(
            home.resolve(".local/share/Ariya"),
            DesktopPaths.dataRoot(false, false, home, null, null),
        )
        assertEquals(
            home.resolve(".cache/Ariya"),
            DesktopPaths.cacheRoot(false, false, home, null, null),
        )
    }
}
