/*
 * Ariya (2026) | by Vicky
 * https://github.com/vickyhubhai/Ariya
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.player_0.scoped

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.util.lerp

/**
 * Ð¥Ñ€Ð°Ð½Ð¸Ñ‚ ÑÑÑ‹Ð»ÐºÐ¸, Ð½ÐµÐ¾Ð±Ñ…Ð¾Ð´Ð¸Ð¼Ñ‹Ðµ Ð´Ð»Ñ Ð»ÐµÐ½Ð¸Ð²Ð¾Ð³Ð¾ Ð²Ñ‹Ñ‡Ð¸ÑÐ»ÐµÐ½Ð¸Ñ Ð²Ð¸Ð·ÑƒÐ°Ð»ÑŒÐ½Ñ‹Ñ… ÑÐ²Ð¾Ð¹ÑÑ‚Ð² Ð±Ð¾Ð»ÑŒÑˆÐ¾Ð³Ð¾ Ð¿Ð»ÐµÐµÑ€Ð°.
 *
 * **ÐšÐ»ÑŽÑ‡ÐµÐ²Ð¾Ð¹ Ð´Ð¸Ð·Ð°Ð¹Ð½**: [contentAlpha] Ð¸ [translationY] Ð²Ñ‹Ñ‡Ð¸ÑÐ»ÑÑŽÑ‚ÑÑ Ð¿Ð¾ Ñ‚Ñ€ÐµÐ±Ð¾Ð²Ð°Ð½Ð¸ÑŽ Ñ‡ÐµÑ€ÐµÐ· Ð³ÐµÑ‚Ñ‚ÐµÑ€Ñ‹,
 * ÐºÐ¾Ñ‚Ð¾Ñ€Ñ‹Ðµ Ñ‡Ð¸Ñ‚Ð°ÑŽÑ‚ [Animatable.value]. ÐŸÑ€Ð¸ Ð²Ñ‹Ð·Ð¾Ð²Ðµ Ð²Ð½ÑƒÑ‚Ñ€Ð¸ `graphicsLayer { }` ÑÑ‚Ð¸ Ñ‡Ñ‚ÐµÐ½Ð¸Ñ
 * Ð¿Ñ€Ð¾Ð¸ÑÑ…Ð¾Ð´ÑÑ‚ Ð²Ð¾ Ð²Ñ€ÐµÐ¼Ñ Ñ„Ð°Ð·Ñ‹ Ð¾Ñ‚Ñ€Ð¸ÑÐ¾Ð²ÐºÐ¸ (draw phase) Ð¸ Ð²Ñ‹Ð·Ñ‹Ð²Ð°ÑŽÑ‚ **Ñ‚Ð¾Ð»ÑŒÐºÐ¾ Ð¿ÐµÑ€ÐµÑ€Ð¸ÑÐ¾Ð²ÐºÑƒ**, Ð° Ð½Ðµ Ñ€ÐµÐºÐ¾Ð¼Ð¿Ð¾Ð·Ð¸Ñ†Ð¸ÑŽ.
 * Ð­Ñ‚Ð¾ ÑƒÑÑ‚Ñ€Ð°Ð½ÑÐµÑ‚ Ð¿Ð¾ÐºÐ°Ð´Ñ€Ð¾Ð²ÑƒÑŽ Ñ€ÐµÐºÐ¾Ð¼Ð¿Ð¾Ð·Ð¸Ñ†Ð¸ÑŽ Ñ€Ð¾Ð´Ð¸Ñ‚ÐµÐ»ÑŒÑÐºÐ¾Ð³Ð¾ ÐºÐ¾Ð¼Ð¿Ð¾Ð½ÐµÐ½Ñ‚Ð° Ð²Ð¾ Ð²Ñ€ÐµÐ¼Ñ Ð¶ÐµÑÑ‚Ð¾Ð².
 */
internal class FullPlayerVisualState(
    private val expansionFraction: Animatable<Float, AnimationVector1D>,
    private val initialOffsetY: Float
) {
    /**
     * ÐŸÐ»Ð°Ð²Ð½Ð¾Ðµ Ð¿Ð¾ÑÐ²Ð»ÐµÐ½Ð¸Ðµ Ð±Ð¾Ð»ÑŒÑˆÐ¾Ð³Ð¾ Ð¿Ð»ÐµÐµÑ€Ð°:
     * Ð¿Ð¾Ð»Ð½Ð¾ÑÑ‚ÑŒÑŽ Ð½ÐµÐ²Ð¸Ð´Ð¸Ð¼ Ð´Ð¾ 25% Ñ€Ð°ÑÐºÑ€Ñ‹Ñ‚Ð¸Ñ ÑˆÑ‚Ð¾Ñ€ÐºÐ¸, Ð¿Ð¾Ð»Ð½Ð¾ÑÑ‚ÑŒÑŽ Ð½ÐµÐ¿Ñ€Ð¾Ð·Ñ€Ð°Ñ‡ÐµÐ½ Ð¿Ñ€Ð¸ 100%.
 */
    val contentAlpha: Float
        get() {
            val f = expansionFraction.value
            return (f - 0.25f).coerceIn(0f, 0.75f) / 0.75f
        }

    /** Ð’Ñ‹Ð¿Ð»Ñ‹Ð²Ð°Ð½Ð¸Ðµ ÑÐ»ÐµÐ¼ÐµÐ½Ñ‚Ð¾Ð² ÑÐ½Ð¸Ð·Ñƒ Ð²Ð²ÐµÑ€Ñ…, ÑÐ¸Ð½Ñ…Ñ€Ð¾Ð½Ð¸Ð·Ð¸Ñ€Ð¾Ð²Ð°Ð½Ð½Ð¾Ðµ Ñ [contentAlpha]. */
    val translationY: Float
        get() = lerp(initialOffsetY, 0f, contentAlpha)
}

@Composable
internal fun rememberFullPlayerVisualState(
    expansionFraction: Animatable<Float, AnimationVector1D>,
    initialOffsetY: Float
): FullPlayerVisualState {
    return remember(expansionFraction, initialOffsetY) {
        FullPlayerVisualState(expansionFraction, initialOffsetY)
    }
}

