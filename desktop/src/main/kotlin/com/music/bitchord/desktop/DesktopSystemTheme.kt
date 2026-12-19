package com.music.bitchord.desktop

import androidx.compose.ui.graphics.Color
import java.util.concurrent.TimeUnit

/**
 * Whether the operating system is currently asking for a dark interface.
 *
 * Android reads this from `Configuration.uiMode`, which a JVM process does not have. Each desktop
 * reports it in its own place instead, so it is asked once at launch and again whenever the window
 * comes back to the foreground — a person changes the system theme from the same settings window
 * they then return to the app from.
 *
 * Every path falls back to dark: it is what the app has always drawn, so a platform whose answer
 * cannot be read keeps the look it shipped with rather than flipping to a light theme nobody asked
 * for.
 */
internal object DesktopSystemTheme {

    fun prefersDark(): Boolean = runCatching {
        when {
            DesktopPlatform.isWindows -> windowsPrefersDark()
            DesktopPlatform.isMac -> macPrefersDark()
            DesktopPlatform.isLinux -> linuxPrefersDark()
            else -> true
        }
    }.getOrDefault(true)

    /**
     * `AppsUseLightTheme` is 1 for the light shell and 0 for the dark one, under the signed-in
     * user's own hive — the same value the Settings app writes.
     */
    private fun windowsPrefersDark(): Boolean {
        val output = query(
            "reg", "query", WINDOWS_PERSONALIZE, "/v", WINDOWS_LIGHT_VALUE,
        ) ?: return true
        val value = output.lineSequence()
            .firstOrNull { it.contains(WINDOWS_LIGHT_VALUE) }
            ?.substringAfterLast("REG_DWORD")
            ?.let(::parseDword)
            ?: return true
        return value == 0L
    }

    /** Present and equal to `Dark` in dark mode; absent entirely in light mode. */
    private fun macPrefersDark(): Boolean {
        val output = query("defaults", "read", "-g", "AppleInterfaceStyle") ?: return false
        return output.contains("Dark", ignoreCase = true)
    }

    /** The freedesktop preference, as GNOME and the portals that follow it spell it. */
    private fun linuxPrefersDark(): Boolean {
        val output = query("gsettings", "get", "org.gnome.desktop.interface", "color-scheme")
            ?: return true
        return when {
            output.contains("prefer-dark", ignoreCase = true) -> true
            output.contains("prefer-light", ignoreCase = true) -> false
            // `default` means "no preference", and the app's own default is dark.
            else -> true
        }
    }

    /**
     * The colour the operating system themes its own controls with, when it publishes one.
     *
     * This is the desktop's stand-in for Android's wallpaper-derived seed: there is no wallpaper to
     * sample through a JVM, but the user has already told every other window what colour they want.
     */
    fun accentSeed(): Color? = runCatching {
        when {
            DesktopPlatform.isWindows -> windowsAccent()
            DesktopPlatform.isMac -> macAccent()
            DesktopPlatform.isLinux -> linuxAccent()
            else -> null
        }
    }.getOrNull()

    /** `AccentColor` is ABGR, opaque only in its high byte. */
    private fun windowsAccent(): Color? {
        val output = query("reg", "query", WINDOWS_DWM, "/v", WINDOWS_ACCENT_VALUE) ?: return null
        val value = output.lineSequence()
            .firstOrNull { it.contains(WINDOWS_ACCENT_VALUE) }
            ?.substringAfterLast("REG_DWORD")
            ?.let(::parseDword)
            ?: return null
        return Color(
            red = (value and 0xFF).toInt(),
            green = (value shr 8 and 0xFF).toInt(),
            blue = (value shr 16 and 0xFF).toInt(),
        )
    }

    /** `AppleAccentColor` is an index into the six accents System Settings offers; absent is blue. */
    private fun macAccent(): Color? {
        val output = query("defaults", "read", "-g", "AppleAccentColor") ?: return MAC_BLUE
        return when (output.trim().toIntOrNull()) {
            -1 -> null
            0 -> Color(0xFFFF5257)
            1 -> Color(0xFFFF9F0A)
            2 -> Color(0xFFFFD60A)
            3 -> Color(0xFF32D74B)
            4 -> MAC_BLUE
            5 -> Color(0xFFBF5AF2)
            6 -> Color(0xFFFF375F)
            else -> MAC_BLUE
        }
    }

    /** GNOME names its accent instead of numbering it. */
    private fun linuxAccent(): Color? {
        val output = query("gsettings", "get", "org.gnome.desktop.interface", "accent-color")
            ?: return null
        return when (output.trim().trim('\'').lowercase()) {
            "blue" -> Color(0xFF3584E4)
            "teal" -> Color(0xFF2190A4)
            "green" -> Color(0xFF3A944A)
            "yellow" -> Color(0xFFC88800)
            "orange" -> Color(0xFFED5B00)
            "red" -> Color(0xFFE62D42)
            "pink" -> Color(0xFFD56199)
            "purple" -> Color(0xFF9141AC)
            "slate" -> Color(0xFF6F8396)
            else -> null
        }
    }

    /**
     * A command's standard output, or null when it is missing, fails or never answers.
     */
    private fun query(vararg command: String): String? = runCatching {
        val process = ProcessBuilder(*command)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        if (!process.waitFor(QUERY_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return null
        }
        if (process.exitValue() == 0) output else null
    }.getOrNull()

    /** `reg` prints a DWORD as `0x` and hex digits, which no radix parse accepts as it stands. */
    private fun parseDword(value: String): Long? =
        value.trim().removePrefix("0x").removePrefix("0X").toLongOrNull(16)

    private const val WINDOWS_PERSONALIZE =
        "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"
    private const val WINDOWS_LIGHT_VALUE = "AppsUseLightTheme"
    private const val WINDOWS_DWM = "HKCU\\Software\\Microsoft\\Windows\\DWM"
    private const val WINDOWS_ACCENT_VALUE = "AccentColor"

    /** macOS' default accent, which is also what it uses when the key has never been written. */
    private val MAC_BLUE = Color(0xFF0A84FF)

    /** Long enough for `reg` or `defaults` on a busy machine, short enough not to stall a frame. */
    private const val QUERY_TIMEOUT_SECONDS = 2L
}
