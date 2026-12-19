/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AppearanceStyle {
    FROSTED_GLASS,
    CLEAR_GLASS,
    LIQUID_GLASS,
    MINIMAL,
    DARK_AMOLED,
}

@Immutable
data class YumaAppearanceSpec(
    val style: AppearanceStyle,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val glassBackground: Color,
    val glassBorder: Color,
    val elevatedSurface: Color,
    val navigationBarColor: Color,
    val navigationRailColor: Color,
    val sheetScrimAlpha: Float,
    val blurEnabled: Boolean,
    val blurRadiusMultiplier: Float,
    val hazeTintAlpha: Float,
    val borderStrokeWidth: Dp,
    val borderTopAlpha: Float,
    val borderBottomAlpha: Float,
    val specularTopAlpha: Float,
    val specularBottomAlpha: Float,
    val hasLiquidSheen: Boolean,
    val liquidReflectionColor: Color,
)

fun resolveAppearanceSpec(
    style: AppearanceStyle,
    darkTheme: Boolean,
    pureBlack: Boolean,
    colorScheme: ColorScheme,
): YumaAppearanceSpec {
    val isDark = darkTheme || style == AppearanceStyle.DARK_AMOLED
    val isAmoled = style == AppearanceStyle.DARK_AMOLED || (isDark && pureBlack)

    return when (style) {
        AppearanceStyle.FROSTED_GLASS -> {
            val bg = if (isDark) {
                if (isAmoled) Color(0xFF141418).copy(alpha = 0.72f) else colorScheme.onSurface.copy(alpha = 0.09f)
            } else {
                Color.White.copy(alpha = 0.68f)
            }
            val border = if (isDark) {
                Color.White.copy(alpha = 0.18f)
            } else {
                colorScheme.primary.copy(alpha = 0.18f)
            }
            val elevated = if (isAmoled) {
                Color(0xFF0E0E12).copy(alpha = 0.92f)
            } else if (isDark) {
                colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
            } else {
                colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
            }
            YumaAppearanceSpec(
                style = style,
                isDark = isDark,
                isAmoled = isAmoled,
                glassBackground = bg,
                glassBorder = border,
                elevatedSurface = elevated,
                navigationBarColor = if (isAmoled) Color.Black else colorScheme.surfaceContainer,
                navigationRailColor = if (isAmoled) Color.Black else colorScheme.surfaceContainer,
                sheetScrimAlpha = 0.55f,
                blurEnabled = true,
                blurRadiusMultiplier = 1.0f,
                hazeTintAlpha = if (isAmoled) 0.70f else if (isDark) 0.60f else 0.70f,
                borderStrokeWidth = 0.8.dp,
                borderTopAlpha = if (isDark) 0.24f else 0.45f,
                borderBottomAlpha = 0.06f,
                specularTopAlpha = if (isDark) 0.08f else 0.14f,
                specularBottomAlpha = 0.04f,
                hasLiquidSheen = false,
                liquidReflectionColor = colorScheme.primary,
            )
        }

        AppearanceStyle.CLEAR_GLASS -> {
            val bg = if (isDark) {
                Color.White.copy(alpha = 0.045f)
            } else {
                Color.White.copy(alpha = 0.34f)
            }
            val border = if (isDark) {
                Color.White.copy(alpha = 0.28f)
            } else {
                Color.White.copy(alpha = 0.70f)
            }
            val elevated = if (isAmoled) {
                Color(0xFF0A0A0E).copy(alpha = 0.80f)
            } else if (isDark) {
                colorScheme.surfaceContainer.copy(alpha = 0.76f)
            } else {
                colorScheme.surfaceContainer.copy(alpha = 0.82f)
            }
            YumaAppearanceSpec(
                style = style,
                isDark = isDark,
                isAmoled = isAmoled,
                glassBackground = bg,
                glassBorder = border,
                elevatedSurface = elevated,
                navigationBarColor = if (isAmoled) Color.Black else colorScheme.surfaceContainer,
                navigationRailColor = if (isAmoled) Color.Black else colorScheme.surfaceContainer,
                sheetScrimAlpha = 0.42f,
                blurEnabled = true,
                blurRadiusMultiplier = 0.30f,
                hazeTintAlpha = if (isDark) 0.28f else 0.34f,
                borderStrokeWidth = 1.0.dp,
                borderTopAlpha = if (isDark) 0.36f else 0.75f,
                borderBottomAlpha = 0.14f,
                specularTopAlpha = if (isDark) 0.10f else 0.20f,
                specularBottomAlpha = 0.02f,
                hasLiquidSheen = false,
                liquidReflectionColor = Color.White,
            )
        }

        AppearanceStyle.LIQUID_GLASS -> {
            val bg = if (isDark) {
                colorScheme.primary.copy(alpha = 0.12f).compositeOver(Color.White.copy(alpha = 0.06f))
            } else {
                colorScheme.primary.copy(alpha = 0.09f).compositeOver(Color.White.copy(alpha = 0.54f))
            }
            val border = if (isDark) {
                colorScheme.primary.copy(alpha = 0.42f).compositeOver(Color.White.copy(alpha = 0.22f))
            } else {
                colorScheme.primary.copy(alpha = 0.32f).compositeOver(Color.White.copy(alpha = 0.62f))
            }
            val elevated = if (isAmoled) {
                Color(0xFF0D0E16).copy(alpha = 0.86f)
            } else if (isDark) {
                colorScheme.surfaceContainerHigh.copy(alpha = 0.82f)
            } else {
                colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
            }
            YumaAppearanceSpec(
                style = style,
                isDark = isDark,
                isAmoled = isAmoled,
                glassBackground = bg,
                glassBorder = border,
                elevatedSurface = elevated,
                navigationBarColor = if (isAmoled) Color.Black else colorScheme.surfaceContainer,
                navigationRailColor = if (isAmoled) Color.Black else colorScheme.surfaceContainer,
                sheetScrimAlpha = 0.48f,
                blurEnabled = true,
                blurRadiusMultiplier = 1.25f,
                hazeTintAlpha = if (isDark) 0.44f else 0.50f,
                borderStrokeWidth = 1.15.dp,
                borderTopAlpha = if (isDark) 0.46f else 0.82f,
                borderBottomAlpha = 0.16f,
                specularTopAlpha = if (isDark) 0.14f else 0.24f,
                specularBottomAlpha = 0.05f,
                hasLiquidSheen = true,
                liquidReflectionColor = colorScheme.primary,
            )
        }

        AppearanceStyle.MINIMAL -> {
            val bg = if (isAmoled) Color(0xFF0E0E11) else colorScheme.surfaceContainerLow
            val border = colorScheme.outlineVariant.copy(alpha = if (isDark) 0.30f else 0.45f)
            val elevated = if (isAmoled) Color(0xFF121216) else colorScheme.surfaceContainerHigh
            YumaAppearanceSpec(
                style = style,
                isDark = isDark,
                isAmoled = isAmoled,
                glassBackground = bg,
                glassBorder = border,
                elevatedSurface = elevated,
                navigationBarColor = if (isAmoled) Color.Black else colorScheme.surfaceContainer,
                navigationRailColor = if (isAmoled) Color.Black else colorScheme.surfaceContainer,
                sheetScrimAlpha = 0.52f,
                blurEnabled = false,
                blurRadiusMultiplier = 0f,
                hazeTintAlpha = 1.0f,
                borderStrokeWidth = 0.5.dp,
                borderTopAlpha = 0.25f,
                borderBottomAlpha = 0.25f,
                specularTopAlpha = 0f,
                specularBottomAlpha = 0f,
                hasLiquidSheen = false,
                liquidReflectionColor = colorScheme.outlineVariant,
            )
        }

        AppearanceStyle.DARK_AMOLED -> {
            YumaAppearanceSpec(
                style = style,
                isDark = true,
                isAmoled = true,
                glassBackground = Color(0xFF0A0A0D),
                glassBorder = Color.White.copy(alpha = 0.14f),
                elevatedSurface = Color(0xFF0B0B0F),
                navigationBarColor = Color.Black,
                navigationRailColor = Color.Black,
                sheetScrimAlpha = 0.65f,
                blurEnabled = false,
                blurRadiusMultiplier = 0f,
                hazeTintAlpha = 0.96f,
                borderStrokeWidth = 0.75.dp,
                borderTopAlpha = 0.18f,
                borderBottomAlpha = 0.08f,
                specularTopAlpha = 0f,
                specularBottomAlpha = 0f,
                hasLiquidSheen = false,
                liquidReflectionColor = colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun animateAppearanceSpec(
    target: YumaAppearanceSpec,
    disableAnimations: Boolean,
): YumaAppearanceSpec {
    if (disableAnimations) return target
    val colorSpec = tween<Color>(durationMillis = 320, easing = FastOutSlowInEasing)
    val floatSpec = tween<Float>(durationMillis = 320, easing = FastOutSlowInEasing)
    val dpSpec = tween<Dp>(durationMillis = 320, easing = FastOutSlowInEasing)

    val glassBackground by animateColorAsState(target.glassBackground, colorSpec, label = "appGlassBg")
    val glassBorder by animateColorAsState(target.glassBorder, colorSpec, label = "appGlassBorder")
    val elevatedSurface by animateColorAsState(target.elevatedSurface, colorSpec, label = "appElevatedSurface")
    val navigationBarColor by animateColorAsState(target.navigationBarColor, colorSpec, label = "appNavBar")
    val navigationRailColor by animateColorAsState(target.navigationRailColor, colorSpec, label = "appNavRail")
    val liquidReflectionColor by animateColorAsState(target.liquidReflectionColor, colorSpec, label = "appLiquidReflection")
    val sheetScrimAlpha by animateFloatAsState(target.sheetScrimAlpha, floatSpec, label = "appScrimAlpha")
    val blurRadiusMultiplier by animateFloatAsState(target.blurRadiusMultiplier, floatSpec, label = "appBlurMult")
    val hazeTintAlpha by animateFloatAsState(target.hazeTintAlpha, floatSpec, label = "appHazeTint")
    val borderStrokeWidth by animateDpAsState(target.borderStrokeWidth, dpSpec, label = "appStrokeWidth")
    val borderTopAlpha by animateFloatAsState(target.borderTopAlpha, floatSpec, label = "appBorderTopAlpha")
    val borderBottomAlpha by animateFloatAsState(target.borderBottomAlpha, floatSpec, label = "appBorderBottomAlpha")
    val specularTopAlpha by animateFloatAsState(target.specularTopAlpha, floatSpec, label = "appSpecTop")
    val specularBottomAlpha by animateFloatAsState(target.specularBottomAlpha, floatSpec, label = "appSpecBottom")

    return target.copy(
        glassBackground = glassBackground,
        glassBorder = glassBorder,
        elevatedSurface = elevatedSurface,
        navigationBarColor = navigationBarColor,
        navigationRailColor = navigationRailColor,
        liquidReflectionColor = liquidReflectionColor,
        sheetScrimAlpha = sheetScrimAlpha,
        blurRadiusMultiplier = blurRadiusMultiplier,
        hazeTintAlpha = hazeTintAlpha,
        borderStrokeWidth = borderStrokeWidth,
        borderTopAlpha = borderTopAlpha,
        borderBottomAlpha = borderBottomAlpha,
        specularTopAlpha = specularTopAlpha,
        specularBottomAlpha = specularBottomAlpha,
    )
}

private val DefaultFallbackSpec = YumaAppearanceSpec(
    style = AppearanceStyle.FROSTED_GLASS,
    isDark = true,
    isAmoled = false,
    glassBackground = Color.White.copy(alpha = 0.09f),
    glassBorder = Color.White.copy(alpha = 0.18f),
    elevatedSurface = Color(0xFF1C1B1F).copy(alpha = 0.88f),
    navigationBarColor = Color(0xFF1C1B1F),
    navigationRailColor = Color(0xFF1C1B1F),
    sheetScrimAlpha = 0.55f,
    blurEnabled = true,
    blurRadiusMultiplier = 1.0f,
    hazeTintAlpha = 0.60f,
    borderStrokeWidth = 0.8.dp,
    borderTopAlpha = 0.24f,
    borderBottomAlpha = 0.06f,
    specularTopAlpha = 0.08f,
    specularBottomAlpha = 0.04f,
    hasLiquidSheen = false,
    liquidReflectionColor = Color(0xFFED5564),
)

val LocalYumaAppearance = staticCompositionLocalOf { DefaultFallbackSpec }
