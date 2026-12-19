package com.music.bitchord.desktop

/** Which desktop this is running on. */
internal object DesktopPlatform {

    private val name: String = System.getProperty("os.name").orEmpty()

    val isWindows: Boolean = name.startsWith("Windows", ignoreCase = true)

    val isLinux: Boolean = name.contains("linux", ignoreCase = true)

    val isMac: Boolean = name.contains("mac", ignoreCase = true)

    /** The name Discord's protocol and user agent use for this desktop. */
    val discordOs: String = discordOsName(name)

    /** Whether the application draws the window's own frame instead of the system drawing it. */
    val drawsOwnWindowFrame: Boolean = isWindows || isMac

    /**
     * The version the packaged launcher passes in. The old `bitchord.version` name is still read
     * so a development run started by an older script reports the right number.
     */
    val appVersion: String
        get() = System.getProperty("ariya.version")
            ?: System.getProperty("bitchord.version")
            ?: "1.3.0"

    val isArm64: Boolean = System.getProperty("os.arch")
        .orEmpty()
        .lowercase()
        .let { it == "aarch64" || it == "arm64" }
}

/** Discord knows the three desktop names, and nothing else is worth guessing at. */
internal fun discordOsName(osName: String): String = when {
    osName.startsWith("Windows", ignoreCase = true) -> "Windows"
    osName.contains("mac", ignoreCase = true) -> "macOS"
    osName.contains("linux", ignoreCase = true) -> "Linux"
    else -> "Unknown"
}

/**
 * The client string Discord's gateway expects. It is part of the fingerprint that keeps the
 * external-artwork mirror working, so each platform gets its own rather than a Linux label
 * everywhere.
 */
internal fun discordUserAgent(os: String): String {
    val platform = when (os) {
        "Windows" -> "Windows NT 10.0; Win64; x64"
        "macOS" -> "Macintosh; Intel Mac OS X 10_15_7"
        else -> "X11; Linux x86_64"
    }
    return "Mozilla/5.0 ($platform) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "discord/0.0.83 Chrome/120.0.0.0 Electron/28.2.10 Safari/537.36"
}
