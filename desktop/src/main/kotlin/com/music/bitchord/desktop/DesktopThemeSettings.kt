package com.music.bitchord.desktop

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/** Which theme the window draws in. */
internal enum class DesktopThemeMode(val id: String) {
    /** Follow the system: Windows' app theme, macOS' appearance, GNOME's colour scheme. */
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun stored(value: String): DesktopThemeMode = entries.firstOrNull { it.id == value } ?: DARK
    }
}

/** Where the accent — Android's "seed colour" — comes from. */
internal enum class DesktopAccentSource(val id: String) {
    /** The monochrome identity the app has always had: white on dark, near-black on light. */
    DEFAULT("default"),
    /** Whatever the operating system is theming its own controls with. */
    SYSTEM("system"),
    /** One colour the user picked. */
    CUSTOM("custom"),
    /** The dominant colour of the playing track's artwork, as Android's dynamic colour does. */
    ARTWORK("artwork"),
    ;

    companion object {
        fun stored(value: String): DesktopAccentSource =
            entries.firstOrNull { it.id == value } ?: DEFAULT
    }
}

/**
 * Android's own default seed. Picking "Custom" for the first time lands on the colour the phone app
 * is built around rather than on an arbitrary swatch.
 */
private val ARIYA_SEED = Color(0xFFED5564)

/**
 * The theme the window is drawn in, remembered across launches.
 *
 * Android keeps the same choices in `AppearanceSettings` and rebuilds a Material colour scheme from
 * the seed each time one changes. The desktop resolves them into [DesktopPalette] instead, and the
 * root of the window collects this object so that a change re-tints everything at once.
 *
 * The defaults are the look the app shipped with — dark, monochrome — so an existing installation
 * keeps its appearance until somebody asks for something else.
 */
internal object DesktopThemeSettings {

    private val preferences = DesktopPersistence()

    private val _mode = MutableStateFlow(DesktopThemeMode.stored(preferences.string(KEY_MODE)))
    private val _accentSource = MutableStateFlow(
        DesktopAccentSource.stored(preferences.string(KEY_ACCENT_SOURCE)),
    )
    private val _customAccent = MutableStateFlow(
        desktopColorFromHex(preferences.string(KEY_CUSTOM_ACCENT)) ?: ARIYA_SEED,
    )
    private val _pureBlack = MutableStateFlow(preferences.boolean(KEY_PURE_BLACK, false))

    val mode: StateFlow<DesktopThemeMode> = _mode
    val accentSource: StateFlow<DesktopAccentSource> = _accentSource
    val customAccent: StateFlow<Color> = _customAccent

    /** True black behind the whole window. Only dark mode has a page dark enough to drop. */
    val pureBlack: StateFlow<Boolean> = _pureBlack

    fun setMode(value: DesktopThemeMode) {
        preferences.saveString(KEY_MODE, value.id)
        _mode.value = value
    }

    fun setAccentSource(value: DesktopAccentSource) {
        preferences.saveString(KEY_ACCENT_SOURCE, value.id)
        _accentSource.value = value
    }

    fun setCustomAccent(value: Color) {
        preferences.saveString(KEY_CUSTOM_ACCENT, desktopColorToHex(value))
        _customAccent.value = value
    }

    fun setPureBlack(value: Boolean) {
        preferences.saveBoolean(KEY_PURE_BLACK, value)
        _pureBlack.value = value
    }

    private const val KEY_MODE = "theme_mode"
    private const val KEY_ACCENT_SOURCE = "theme_accent_source"
    private const val KEY_CUSTOM_ACCENT = "theme_custom_accent"
    private const val KEY_PURE_BLACK = "theme_pure_black"
}

/**
 * `#RRGGBB`, the form a colour is stored and shown in.
 *
 * Rounded rather than truncated: a channel is held as `byte / 255f`, and multiplying that back can
 * land a hair under the integer it came from, which would write `#ED5563` for `#ED5564`.
 */
internal fun desktopColorToHex(color: Color): String {
    val red = (color.red * 255f).roundToInt().coerceIn(0, 255)
    val green = (color.green * 255f).roundToInt().coerceIn(0, 255)
    val blue = (color.blue * 255f).roundToInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(red, green, blue)
}

/** A stored `#RRGGBB`, or null when the value is not one. */
internal fun desktopColorFromHex(value: String): Color? {
    val digits = value.trim().removePrefix("#")
    if (digits.length != 6 || digits.any { it.digitToIntOrNull(16) == null }) return null
    return Color(OPAQUE or digits.toInt(16))
}

/** The alpha byte that makes a parsed `#RRGGBB` opaque. */
private const val OPAQUE = 0xFF000000.toInt()
