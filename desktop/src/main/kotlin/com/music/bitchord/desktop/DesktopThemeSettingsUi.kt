package com.music.bitchord.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.icons.AriyaIcons

/**
 * Settings → Appearance → Theme: the same three questions Android's appearance page asks.
 *
 * Which theme, what colour the app is built around, and whether dark means black — each writes
 * through [DesktopThemeSettings], which the root of the window collects, so a change here re-tints
 * the whole app without a restart.
 */
@Composable
internal fun DesktopThemeSettingsGroup() {
    val mode by DesktopThemeSettings.mode.collectAsState()
    val accentSource by DesktopThemeSettings.accentSource.collectAsState()
    val customAccent by DesktopThemeSettings.customAccent.collectAsState()
    val pureBlack by DesktopThemeSettings.pureBlack.collectAsState()

    SettingsGroup(DesktopStrings["theme", "Theme"]) {
        DesktopSettingsChoiceRow(
            title = DesktopStrings["d_theme", "Theme"],
            subtitle = DesktopStrings["d_theme_subtitle", "Follow the system, or pick a side"],
            options = DesktopThemeMode.entries,
            selected = mode,
            label = {
                when (it) {
                    DesktopThemeMode.SYSTEM -> DesktopStrings["d_theme_system", "System"]
                    DesktopThemeMode.LIGHT -> DesktopStrings["d_theme_light", "Light"]
                    DesktopThemeMode.DARK -> DesktopStrings["d_theme_dark", "Dark"]
                }
            },
            onSelect = DesktopThemeSettings::setMode,
        )
        SettingsDivider()
        DesktopSettingsChoiceRow(
            title = DesktopStrings["d_accent_colour", "Accent colour"],
            subtitle = DesktopStrings[
                "d_accent_colour_subtitle",
                "The colour selected rows, links and filled buttons are drawn in",
            ],
            options = DesktopAccentSource.entries,
            selected = accentSource,
            label = {
                when (it) {
                    DesktopAccentSource.DEFAULT -> DesktopStrings["d_accent_default", "Ariya"]
                    DesktopAccentSource.SYSTEM -> DesktopStrings["d_accent_system", "System"]
                    DesktopAccentSource.CUSTOM -> DesktopStrings["d_accent_custom", "Custom"]
                    DesktopAccentSource.ARTWORK -> DesktopStrings["d_accent_artwork", "Artwork"]
                }
            },
            onSelect = DesktopThemeSettings::setAccentSource,
        )
        if (accentSource == DesktopAccentSource.CUSTOM) {
            AccentSwatches(customAccent, DesktopThemeSettings::setCustomAccent)
            AccentHexField(customAccent, DesktopThemeSettings::setCustomAccent)
        }
        SettingsDivider()
        SettingsToggle(
            DesktopStrings["pure_black", "Pure black"],
            DesktopStrings[
                "d_pure_black_subtitle",
                if (LocalDesktopPalette.current.isDark) {
                    "Drops the page and the chrome to true black"
                } else {
                    "Only the dark theme has a page dark enough to drop"
                },
            ],
            pureBlack,
            DesktopThemeSettings::setPureBlack,
            // In light mode there is nothing for it to darken, so it must not look like it did.
            enabled = LocalDesktopPalette.current.isDark,
        )
    }
}

/** A row of choices, the way Android draws a segmented setting: chips, the chosen one filled. */
@Composable
private fun <T> DesktopSettingsChoiceRow(
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    if (!settingsRowVisible(title, subtitle)) return
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(title, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
        Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(
                    colors = desktopChipColors(),
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    label = { Text(label(option)) },
                )
            }
        }
    }
}

/** The colours Android offers in its palette picker, as the desktop's quick way to one. */
@Composable
private fun AccentSwatches(selected: Color, onSelect: (Color) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ACCENT_SWATCHES.forEach { swatch ->
            val chosen = desktopColorToHex(swatch) == desktopColorToHex(selected)
            Box(
                Modifier
                    .size(28.dp)
                    .background(swatch, CircleShape)
                    .border(if (chosen) 2.dp else 1.dp, if (chosen) DesktopInk else DesktopCardEdge, CircleShape)
                    .clickable { onSelect(swatch) },
                contentAlignment = Alignment.Center,
            ) {
                if (chosen) {
                    Icon(
                        AriyaIcons.Check,
                        DesktopStrings["selected", "Selected"],
                        tint = desktopOnColor(swatch),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * A colour the swatches do not cover.
 *
 * Typed rather than picked from a colour wheel: a hex value is the one form that can be copied
 * from anywhere else the user already has the colour, and the field only writes through once it
 * holds a whole colour.
 */
@Composable
private fun AccentHexField(selected: Color, onSelect: (Color) -> Unit) {
    var text by remember { mutableStateOf(desktopColorToHex(selected)) }
    // A swatch click has to be reflected in the field, but typing into it must not be rewritten
    // under the caret: only replace the text when it no longer describes the colour in force.
    LaunchedEffect(selected) {
        if (desktopColorFromHex(text)?.toArgb() != selected.toArgb()) {
            text = desktopColorToHex(selected)
        }
    }
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            text = typed
            desktopColorFromHex(typed)?.let(onSelect)
        },
        singleLine = true,
        label = { Text(DesktopStrings["d_accent_hex", "Hex"]) },
        isError = desktopColorFromHex(text) == null,
        supportingText = {
            Text(
                if (desktopColorFromHex(text) == null) {
                    DesktopStrings["d_accent_hex_invalid", "Use six hex digits, as in #4C6FFF"]
                } else {
                    DesktopStrings["d_accent_hex_hint", "The colour is raised or lowered until it reads"]
                },
                style = MaterialTheme.typography.bodySmall,
            )
        },
        modifier = Modifier.width(220.dp).padding(bottom = 8.dp).desktopTypingFocus(),
    )
    Spacer(Modifier.height(4.dp))
}

private val ACCENT_SWATCHES = listOf(
    Color(0xFFED5564),
    Color(0xFFFF9F0A),
    Color(0xFFFFD60A),
    Color(0xFF34C759),
    Color(0xFF00C7BE),
    Color(0xFF32ADE6),
    Color(0xFF007AFF),
    Color(0xFF5856D6),
    Color(0xFFAF52DE),
    Color(0xFFFF2D55),
    Color(0xFF8E8E93),
)
