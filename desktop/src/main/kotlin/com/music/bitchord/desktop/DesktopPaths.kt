package com.music.bitchord.desktop

import java.nio.file.Path

/**
 * The directories Ariya owns on each desktop.
 *
 * Android gets these from `Context`; a JVM app has to follow the platform's own convention.
 * XDG on Linux, LocalAppData on Windows and Library on macOS, so an uninstall or a backup finds
 * the same folder the platform's tools would.
 */
internal object DesktopPaths {

    val data: Path = dataRoot(DesktopPlatform.isWindows, DesktopPlatform.isMac, home(), env("XDG_DATA_HOME"), env("LOCALAPPDATA"))
    val cache: Path = cacheRoot(DesktopPlatform.isWindows, DesktopPlatform.isMac, home(), env("XDG_CACHE_HOME"), env("LOCALAPPDATA"))

    /** Where downloaded tracks go; a music folder rather than application state. */
    val downloads: Path = home().resolve("Music").resolve("Ariya")

    internal fun dataRoot(
        windows: Boolean,
        mac: Boolean,
        home: Path,
        xdgData: Path?,
        localAppData: Path?,
    ): Path = when {
        windows -> localAppData ?: home.resolve("AppData/Local")
        mac -> home.resolve("Library/Application Support")
        else -> xdgData ?: home.resolve(".local/share")
    }.resolve("Ariya")

    internal fun cacheRoot(
        windows: Boolean,
        mac: Boolean,
        home: Path,
        xdgCache: Path?,
        localAppData: Path?,
    ): Path = when {
        windows -> localAppData ?: home.resolve("AppData/Local")
        mac -> home.resolve("Library/Caches")
        else -> xdgCache ?: home.resolve(".cache")
    }.resolve("Ariya")

    /** Both resolvers append the product name, so the caller does not append it twice. */
    private fun home(): Path = Path.of(System.getProperty("user.home"))

    private fun env(name: String): Path? =
        System.getenv(name)?.takeIf(String::isNotBlank)?.let(Path::of)
}
