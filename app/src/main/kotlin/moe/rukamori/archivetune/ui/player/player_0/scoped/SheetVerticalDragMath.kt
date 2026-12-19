/*
 * Ariya (2026) | by Vicky
 * https://github.com/vickyhubhai/Ariya
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.player_0.scoped

import androidx.compose.animation.core.Spring
import androidx.compose.ui.util.lerp
import moe.rukamori.archivetune.ui.state.PlayerSheetState
import kotlin.math.abs

/**
 * Ð¥Ñ€Ð°Ð½Ð¸Ñ‚ ÑÐ½Ð¸Ð¼Ð¾Ðº ÑÐ¾ÑÑ‚Ð¾ÑÐ½Ð¸Ñ ÑˆÑ‚Ð¾Ñ€ÐºÐ¸ Ð² ÐºÐ¾Ð½ÐºÑ€ÐµÑ‚Ð½Ñ‹Ð¹ ÐºÐ°Ð´Ñ€ Ð¿ÐµÑ€ÐµÑ‚Ð°ÑÐºÐ¸Ð²Ð°Ð½Ð¸Ñ Ð¿Ð°Ð»ÑŒÑ†ÐµÐ¼.
 */
internal data class SheetVerticalDragFrame(
    val translationY: Float,
    val expansionFraction: Float
)

/**
 * Ð’Ñ‹Ñ‡Ð¸ÑÐ»ÑÐµÑ‚ Ð½Ð¾Ð²Ñ‹Ðµ ÐºÐ¾Ð¾Ñ€Ð´Ð¸Ð½Ð°Ñ‚Ñ‹ Ð¸ Ð¿Ñ€Ð¾Ð³Ñ€ÐµÑÑ Ñ€Ð°ÑÐºÑ€Ñ‹Ñ‚Ð¸Ñ ÑˆÑ‚Ð¾Ñ€ÐºÐ¸ Ð½Ð° Ð¾ÑÐ½Ð¾Ð²Ðµ ÑÐ´Ð²Ð¸Ð³Ð° Ð¿Ð°Ð»ÑŒÑ†Ð°.
 * Ð¡Ð¾Ð´ÐµÑ€Ð¶Ð¸Ñ‚ Ð»Ð¾Ð³Ð¸ÐºÑƒ "Ñ€ÐµÐ·Ð¸Ð½Ð¾Ð²Ð¾Ð³Ð¾" ÑÐ¾Ð¿Ñ€Ð¾Ñ‚Ð¸Ð²Ð»ÐµÐ½Ð¸Ñ (overscroll), ÐµÑÐ»Ð¸ Ñ‚ÑÐ½ÑƒÑ‚ÑŒ ÑˆÑ‚Ð¾Ñ€ÐºÑƒ Ð·Ð° Ð¿Ñ€ÐµÐ´ÐµÐ»Ñ‹ ÑÐºÑ€Ð°Ð½Ð°.
 */
internal fun computeSheetVerticalDragFrame(
    currentTranslationY: Float,
    dragAmount: Float,
    expandedY: Float,
    collapsedY: Float,
    miniHeightPx: Float,
    initialFractionOnDragStart: Float,
    initialYOnDragStart: Float
): SheetVerticalDragFrame {
    val newY = (currentTranslationY + dragAmount)
        .coerceIn(
            expandedY - miniHeightPx * 0.2f,
            collapsedY + miniHeightPx * 0.2f
        )

    val denominator = (collapsedY - expandedY).coerceAtLeast(1f)

    val dragRatio = (initialYOnDragStart - newY) / denominator

    val newFraction = (initialFractionOnDragStart + dragRatio).coerceIn(0f, 1f)

    return SheetVerticalDragFrame(
        translationY = newY,
        expansionFraction = newFraction
    )
}
/**
 * ÐžÐ¿Ñ€ÐµÐ´ÐµÐ»ÑÐµÑ‚, ÐºÑƒÐ´Ð° Ð´Ð¾Ð»Ð¶Ð½Ð° Ð¿Ñ€Ð¸Ð¼Ð°Ð³Ð½Ð¸Ñ‚Ð¸Ñ‚ÑŒÑÑ ÑˆÑ‚Ð¾Ñ€ÐºÐ° (ÑÐ²ÐµÑ€Ð½ÑƒÑ‚ÑŒÑÑ Ð¸Ð»Ð¸ Ñ€Ð°Ð·Ð²ÐµÑ€Ð½ÑƒÑ‚ÑŒÑÑ)
 * Ð¿Ð¾ÑÐ»Ðµ Ñ‚Ð¾Ð³Ð¾, ÐºÐ°Ðº Ð¿Ð¾Ð»ÑŒÐ·Ð¾Ð²Ð°Ñ‚ÐµÐ»ÑŒ Ð¾Ñ‚Ð¿ÑƒÑÑ‚Ð¸Ð» Ð¿Ð°Ð»ÐµÑ†.
 */
internal fun resolveVerticalSheetTargetState(
    currentSheetContentState: PlayerSheetState,
    accumulatedDragY: Float,
    minDragThresholdPx: Float,
    verticalVelocity: Float,
    velocityThreshold: Float,
    currentFraction: Float
): PlayerSheetState {

    if (currentSheetContentState == PlayerSheetState.COLLAPSED && accumulatedDragY > 0) {
        return PlayerSheetState.COLLAPSED
    }

    if (currentSheetContentState == PlayerSheetState.EXPANDED && accumulatedDragY <= 0f) {
        return PlayerSheetState.EXPANDED
    }

    if (abs(accumulatedDragY) <= minDragThresholdPx) {
        return currentSheetContentState
    }

    if (abs(verticalVelocity) > velocityThreshold) {
        return if (verticalVelocity < 0) PlayerSheetState.EXPANDED else PlayerSheetState.COLLAPSED
    }

    return if (currentSheetContentState == PlayerSheetState.EXPANDED) {
        if (currentFraction > 0.75f) PlayerSheetState.EXPANDED else PlayerSheetState.COLLAPSED
    } else {
        if (currentFraction > 0.25f) PlayerSheetState.EXPANDED else PlayerSheetState.COLLAPSED
    }
}

internal fun collapseSpringDampingForFraction(currentFraction: Float): Float {
    return lerp(
        start = Spring.DampingRatioNoBouncy,
        stop = Spring.DampingRatioLowBouncy,
        fraction = currentFraction
    )
}

internal fun collapseInitialSquashForFraction(currentFraction: Float): Float {
    return lerp(1.0f, 0.97f, currentFraction)
}
