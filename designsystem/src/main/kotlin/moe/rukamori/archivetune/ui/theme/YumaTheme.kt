package moe.rukamori.archivetune.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class YumaColorScheme(
    val glassBackground: Color,
    val glassBorder: Color,
    val cardBackgroundOpaque: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val rippleColor: Color,
    val settingsIconTint: Color,
    val settingsGlassBorder: Color,
    val chipSelectedBackground: Color,
    val chipSelectedContent: Color,
    val chipUnselectedBackground: Color,
    val chipUnselectedBorder: Color,
    val chipUnselectedContent: Color,
)

fun lightYumaColorScheme(
    colorScheme: ColorScheme,
    glassBackground: Color = Color.White.copy(alpha = 0.65f),
    glassBorder: Color = colorScheme.primary.copy(alpha = 0.14f),
): YumaColorScheme {
    return YumaColorScheme(
        glassBackground = glassBackground,
        glassBorder = glassBorder,
        cardBackgroundOpaque = colorScheme.surfaceContainerLow,
        textPrimary = colorScheme.onSurface,
        textSecondary = colorScheme.onSurface.copy(alpha = 0.68f),
        rippleColor = colorScheme.onSurface.copy(alpha = 0.12f),
        settingsIconTint = colorScheme.primary,
        settingsGlassBorder = glassBorder,
        chipSelectedBackground = colorScheme.primary,
        chipSelectedContent = colorScheme.onPrimary,
        chipUnselectedBackground = glassBackground,
        chipUnselectedBorder = glassBorder,
        chipUnselectedContent = colorScheme.onSurfaceVariant,
    )
}

fun darkYumaColorScheme(
    colorScheme: ColorScheme,
    glassBackground: Color = colorScheme.onSurface.copy(alpha = 0.08f),
    glassBorder: Color = colorScheme.primary.copy(alpha = 0.10f),
    isAmoled: Boolean = false,
): YumaColorScheme {
    val textPrimary = if (isAmoled) Color.White else colorScheme.onSurface
    val textSecondary = if (isAmoled) Color.White.copy(alpha = 0.72f) else colorScheme.onSurface.copy(alpha = 0.68f)
    return YumaColorScheme(
        glassBackground = glassBackground,
        glassBorder = glassBorder,
        cardBackgroundOpaque = if (isAmoled) Color(0xFF0A0A0D) else colorScheme.surfaceContainerLow,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        rippleColor = textPrimary.copy(alpha = 0.16f),
        settingsIconTint = colorScheme.primary,
        settingsGlassBorder = glassBorder,
        chipSelectedBackground = colorScheme.primary,
        chipSelectedContent = colorScheme.onPrimary,
        chipUnselectedBackground = glassBackground,
        chipUnselectedBorder = glassBorder,
        chipUnselectedContent = if (isAmoled) Color.White.copy(alpha = 0.80f) else colorScheme.onSurfaceVariant,
    )
}

val LocalYumaColors = staticCompositionLocalOf<YumaColorScheme> {
    error("No YumaColorScheme provided. Make sure to wrap content in YumaTheme.")
}

@Composable
fun YumaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    appearanceStyle: AppearanceStyle = AppearanceStyle.FROSTED_GLASS,
    disableAnimations: Boolean = LocalDisableAnimations.current,
    content: @Composable () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val targetAppearance = remember(appearanceStyle, darkTheme, pureBlack, colorScheme) {
        resolveAppearanceSpec(
            style = appearanceStyle,
            darkTheme = darkTheme,
            pureBlack = pureBlack,
            colorScheme = colorScheme,
        )
    }
    val appearance = animateAppearanceSpec(
        target = targetAppearance,
        disableAnimations = disableAnimations,
    )

    val yumaColors = remember(appearance, colorScheme) {
        if (appearance.isDark) {
            darkYumaColorScheme(
                colorScheme = colorScheme,
                glassBackground = appearance.glassBackground,
                glassBorder = appearance.glassBorder,
                isAmoled = appearance.isAmoled,
            )
        } else {
            lightYumaColorScheme(
                colorScheme = colorScheme,
                glassBackground = appearance.glassBackground,
                glassBorder = appearance.glassBorder,
            )
        }
    }

    CompositionLocalProvider(
        LocalYumaColors provides yumaColors,
        LocalYumaAppearance provides appearance,
        content = content
    )
}