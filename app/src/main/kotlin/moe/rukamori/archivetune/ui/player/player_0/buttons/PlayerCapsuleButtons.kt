package moe.rukamori.archivetune.ui.player.player_0.buttons

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ariya.music.R
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.state.PlayerUiState

// =================================================================
// Ð‘Ð›ÐžÐš ÐÐÐ¡Ð¢Ð ÐžÐ•Ðš: ÐœÐ•ÐÐ¯Ð™ Ð¦Ð˜Ð¤Ð Ð« Ð¢Ð£Ð¢, Ð˜ Ð’Ð¡Ð¯ ÐšÐÐŸÐ¡Ð£Ð›Ð ÐŸÐ•Ð Ð•ÐŸÐ˜Ð¨Ð•Ð¢Ð¡Ð¯ Ð¡ÐÐœÐ
// =================================================================
private val CapsuleHeight = 52.dp             // Ð’Ñ‹ÑÐ¾Ñ‚Ð° Ð²ÑÐµÐ¹ Ñ‚Ð°Ð±Ð»ÐµÑ‚ÐºÐ¸
private val CapsuleHorizontalPadding = 8.dp  // Ð’Ð½ÑƒÑ‚Ñ€ÐµÐ½Ð½Ð¸Ðµ Ð±Ð¾ÐºÐ¾Ð²Ñ‹Ðµ Ð¾Ñ‚ÑÑ‚ÑƒÐ¿Ñ‹ ÐºÐ°Ð¿ÑÑƒÐ»Ñ‹
private val ButtonClickAreaSize = 48.dp       // Ð Ð°Ð·Ð¼ÐµÑ€ ÐºÐ»Ð¸ÐºÐ°Ð±ÐµÐ»ÑŒÐ½Ð¾Ð¹ Ð·Ð¾Ð½Ñ‹ ÐºÐ½Ð¾Ð¿Ð¾Ðº
private val ButtonIconSize = 26.dp           // Ð Ð°Ð·Ð¼ÐµÑ€ ÑÐ°Ð¼Ð¾Ð¹ Ð¸ÐºÐ¾Ð½ÐºÐ¸ Ð²Ð½ÑƒÑ‚Ñ€Ð¸ ÐºÐ½Ð¾Ð¿ÐºÐ¸
private val SpaceBetweenButtons = 6.dp        // Ð Ð°ÑÑÑ‚Ð¾ÑÐ½Ð¸Ðµ Ð¼ÐµÐ¶Ð´Ñƒ ÐºÐ½Ð¾Ð¿ÐºÐ°Ð¼Ð¸ Ð²Ð½ÑƒÑ‚Ñ€Ð¸
private val InactiveButtonColor = Color.White.copy(alpha = 0.8f)

@Composable
fun PlayerControlCapsule(
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit, /* ÐžÐ´Ð½Ð° Ð»ÑÐ¼Ð±Ð´Ð° Ð²Ð¼ÐµÑÑ‚Ð¾ ÐºÑƒÑ‡Ð¸ Ð¿Ñ€Ð¾Ð±Ñ€Ð¾ÑÐ¾Ð² */
    modifier: Modifier = Modifier
) {
    val haptics = rememberYumaHaptics()
    var lastLikeClickTime by remember { mutableLongStateOf(0L) }

    val heartColor by animateColorAsState(
        targetValue = if (state.isLiked) Color(state.vibrantColor) else InactiveButtonColor,
        animationSpec = tween(300),
        label = "HeartColorAnimation"
    )

    val repeatIcon = when (state.repeatState) {
        "one" -> R.drawable.ic_repeat_one
        else -> R.drawable.ic_repeat
    }

    val shuffleColor = if (state.shuffleState != "off") Color(0xFF1DB954) else InactiveButtonColor
    val repeatColor = if (state.repeatState != "off") Color(0xFF1DB954) else InactiveButtonColor

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        val capsuleShape = RoundedCornerShape(50)

        Row(
            modifier = Modifier
                .height(CapsuleHeight)
                .clip(capsuleShape)
                .background(Color(0x14FFFFFF))
                .border(BorderStroke(1.dp, Color(0x22FFFFFF)), capsuleShape)
                .padding(horizontal = CapsuleHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // 1. Ð¨ÐÐ¤Ð›
            CapsuleIconButton(
                iconRes = R.drawable.ic_shuffle,
                tint = shuffleColor,
                onClick = {
                    haptics.click()
                    onAction(PlayerAction.Shuffle)
                }
            )

            Spacer(modifier = Modifier.width(SpaceBetweenButtons))

            // 2. SHARE
            CapsuleIconButton(
                iconRes = R.drawable.ic_share,
                tint = InactiveButtonColor,
                onClick = {
                    haptics.click()
                    onAction(PlayerAction.Share)
                }
            )

            Spacer(modifier = Modifier.width(SpaceBetweenButtons))

            // 3. LIKE
            CapsuleIconButton(
                iconRes = if (state.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline,
                tint = heartColor,
                onClick = {
                    val now = System.currentTimeMillis()
                    if (now - lastLikeClickTime > 450L) {
                        lastLikeClickTime = now
                        haptics.click()
                        onAction(PlayerAction.Like)
                    }
                }
            )

            Spacer(modifier = Modifier.width(SpaceBetweenButtons))

            // 4. LYRICS
            CapsuleIconButton(
                iconRes = R.drawable.ic_lyrics,
                tint = InactiveButtonColor,
                onClick = {
                    haptics.click()
                    onAction(PlayerAction.Lyrics)
                }
            )

            Spacer(modifier = Modifier.width(SpaceBetweenButtons))

            // 5. ÐŸÐžÐ’Ð¢ÐžÐ 
            CapsuleIconButton(
                iconRes = repeatIcon,
                tint = repeatColor,
                onClick = {
                    haptics.click()
                    onAction(PlayerAction.Repeat)
                }
            )
        }
    }
}

@Composable
private fun CapsuleIconButton(
    iconRes: Int,
    tint: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "CapsuleButtonBounce"
    )

    Box(
        modifier = Modifier
            .size(ButtonClickAreaSize) // Ð˜ÑÐ¿Ð¾Ð»ÑŒÐ·ÑƒÐµÐ¼ ÐºÐ¾Ð½ÑÑ‚Ð°Ð½Ñ‚Ñƒ
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(ButtonIconSize) // Ð˜ÑÐ¿Ð¾Ð»ÑŒÐ·ÑƒÐµÐ¼ ÐºÐ¾Ð½ÑÑ‚Ð°Ð½Ñ‚Ñƒ
        )
    }
}

