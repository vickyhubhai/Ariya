/*
 * Ariya (2026) | by Vicky
 * https://github.com/vickyhubhai/Ariya
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.player_0

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import moe.rukamori.archivetune.constants.BlurNavBarKey
import moe.rukamori.archivetune.constants.DisableBlurKey
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.AppearanceStyle
import moe.rukamori.archivetune.ui.theme.LocalYumaAppearance
import moe.rukamori.archivetune.utils.rememberPreference

@Composable
internal fun rememberMiniHazeStyle(
    pureBlack: Boolean,
    blurRadius: Float,
    gradientColor: Int = 0,
): HazeBlurStyle {
    val appearance = LocalYumaAppearance.current
    val effectivePureBlack = pureBlack || appearance.isAmoled
    val defaultContainer = MaterialTheme.colorScheme.surfaceContainer
    val tintColor = remember(effectivePureBlack, gradientColor, defaultContainer) {
        if (effectivePureBlack) Color.Black
        else if (gradientColor != 0) Color(gradientColor)
        else defaultContainer
    }
    val fixedTintAlpha = if (effectivePureBlack) SettingsDimensions.HazePureBlackTintAlpha else appearance.hazeTintAlpha
    val effectiveBlurRadius = (blurRadius * appearance.blurRadiusMultiplier).coerceAtLeast(1f)

    return remember(tintColor, effectiveBlurRadius, effectivePureBlack, defaultContainer, fixedTintAlpha, appearance.blurEnabled) {
        val tintEffect = HazeColorEffect.tint(tintColor.copy(alpha = fixedTintAlpha))
        HazeBlurStyle {
            blurEnabled(appearance.blurEnabled)
            backgroundColor(if (effectivePureBlack) Color.Black else defaultContainer)
            colorEffects(listOf(tintEffect))
            fallbackColorEffect(tintEffect)
            blurRadius(effectiveBlurRadius.dp)
            noiseFactor(SettingsDimensions.HazeNoiseFactor)
        }
    }
}

@Composable
internal fun rememberBackgroundGradient(gradientColor: Int): Brush {
    val defaultContainer = MaterialTheme.colorScheme.surfaceContainer
    val color = remember(gradientColor, defaultContainer) {
        if (gradientColor != 0) Color(gradientColor) else defaultContainer
    }

    return remember(color) {
        Brush.verticalGradient(
            colors = listOf(color, color)
        )
    }
}

@OptIn(ExperimentalHazeApi::class)
internal fun Modifier.playerSheetBackdrop(
    hazeState: HazeState?,
    hazeStyle: HazeBlurStyle,
    backgroundBrush: Brush,
    pureBlack: Boolean = false,
    blurNavBar: Boolean? = null,
    expansionFractionProvider: () -> Float = { 0f },
): Modifier = this.composed {
    val (blurNavBarPref) = rememberPreference(BlurNavBarKey, defaultValue = true)
    val (disableBlur) = rememberPreference(DisableBlurKey, defaultValue = false)
    val appearance = LocalYumaAppearance.current
    val effectivePureBlack = pureBlack || appearance.isAmoled
    val effectiveBlurNavBar = blurNavBar ?: blurNavBarPref

    val baseBackground = when {
        effectivePureBlack -> Modifier.background(Color.Black)
        appearance.style == AppearanceStyle.MINIMAL -> Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
        else -> Modifier.background(backgroundBrush)
    }

    if (hazeState != null && effectiveBlurNavBar && !disableBlur && appearance.blurEnabled) {
        val currentProvider by rememberUpdatedState(expansionFractionProvider)
        val isBlurEnabled by remember {
            derivedStateOf { currentProvider() < 0.99f }
        }
        val dynamicStyle = remember(hazeStyle, isBlurEnabled, effectivePureBlack) {
            hazeStyle.then {
                blurEnabled(isBlurEnabled)
                if (effectivePureBlack) {
                    val pureBlackTint = HazeColorEffect.tint(
                        Color.Black.copy(alpha = SettingsDimensions.HazePureBlackTintAlpha),
                    )
                    backgroundColor(Color.Black)
                    colorEffects(listOf(pureBlackTint))
                    fallbackColorEffect(pureBlackTint)
                }
            }
        }
        if (isBlurEnabled) {
            Modifier.hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = dynamicStyle,
                performanceMode = HazePerformanceMode.Fixed(SettingsDimensions.HazeQualityFraction),
            )
        } else {
            baseBackground
        }
    } else {
        baseBackground
    }
}

internal fun Modifier.playerSheetGlassBorder(
    expansionFractionProvider: () -> Float,
    density: Density,
): Modifier = this.composed {
    val appearance = LocalYumaAppearance.current
    val strokeWidthDp = appearance.borderStrokeWidth
    val topAlpha = appearance.borderTopAlpha
    val bottomAlpha = appearance.borderBottomAlpha
    val topBorderColor = appearance.glassBorder

    this.drawWithCache {
        val strokeWidthPx = strokeWidthDp.toPx()
        val halfStroke = strokeWidthPx / 2f
        val borderBrush = Brush.verticalGradient(
            0.0f to topBorderColor.copy(alpha = topAlpha),
            1.0f to Color.Black.copy(alpha = bottomAlpha)
        )

        onDrawWithContent {
            val fraction = expansionFractionProvider()
            drawContent()

            if (strokeWidthPx > 0f && fraction < SettingsDimensions.FullyExpandedThreshold) {
                val borderFade = (1f - (fraction / SettingsDimensions.ExpansionThresholdFraction)).coerceIn(0f, 1f)
                if (borderFade > 0f) {
                    val radiusPx = with(density) {
                        androidx.compose.ui.unit.lerp(32.dp, 0.dp, fraction.coerceIn(0f, 1f)).toPx()
                    }
                    drawRoundRect(
                        brush = borderBrush,
                        alpha = borderFade,
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(size.width - strokeWidthPx, size.height - strokeWidthPx),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(width = strokeWidthPx)
                    )
                }
            }
        }
    }
}

@Composable
internal fun rememberPlayerSheetPillShape(
    density: Density,
    expansionFraction: Animatable<Float, *>,
    isDocked: Boolean = true,
): Shape = remember(density, isDocked) {
    object : Shape {
        override fun createOutline(
            size: Size,
            layoutDirection: LayoutDirection,
            density: Density
        ): Outline {
            if (size.width <= 0f || size.height <= 0f) return Outline.Rectangle(Rect.Zero)
            val fraction = expansionFraction.value
            if (fraction >= 0.99f) return Outline.Rectangle(Rect(0f, 0f, size.width, size.height))
            val topRadiusPx = with(density) {
                androidx.compose.ui.unit.lerp(32.dp, 0.dp, fraction.coerceIn(0f, 1f)).toPx()
            }
            val bottomCornerDp = if (isDocked) 10.dp else 28.dp
            val bottomRadiusPx = with(density) {
                androidx.compose.ui.unit.lerp(bottomCornerDp, 0.dp, fraction.coerceIn(0f, 1f)).toPx()
            }
            val topCorner = CornerRadius(topRadiusPx, topRadiusPx)
            val bottomCorner = CornerRadius(bottomRadiusPx, bottomRadiusPx)
            return Outline.Rounded(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    topLeftCornerRadius = topCorner,
                    topRightCornerRadius = topCorner,
                    bottomRightCornerRadius = bottomCorner,
                    bottomLeftCornerRadius = bottomCorner
                )
            )
        }
    }
}

