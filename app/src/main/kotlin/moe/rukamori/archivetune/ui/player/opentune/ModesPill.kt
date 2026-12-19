/*
 * Ariya (2026) | by Vicky
 * Opentune (reference) | Original work by OpenTune contributors
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.player.opentune

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.player.player_0.buttons.PlayerAction
import moe.rukamori.archivetune.ui.state.PlayerUiState

private val PillHeight = 52.dp
private val SegmentWidth = 60.dp
private val DividerHeight = 30.dp

private enum class SegmentMotion { WIGGLE, SPIN, PULSE }

/**
 * Shuffle and repeat in one glass pill, split by a hairline. Each has a feel of its
 * own under the finger and a small motion of its own as it changes.
 *
 * Adapted from Opentune's [ModesPill] for Ariya's [PlayerUiState] / [PlayerAction].
 */
@Composable
fun OtModesPill(
    state: PlayerUiState,
    onAction: (PlayerAction) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = rememberYumaHaptics()
    val shape = RoundedCornerShape(30.dp)

    val shuffleActive = state.shuffleState != "off"
    val repeatOne = state.repeatState == "one"
    val repeatAll = state.repeatState != "off" && !repeatOne

    Row(
        Modifier
            .then(modifier)
            .height(PillHeight)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OtPillSegment(
            icon = Icons.Rounded.Shuffle,
            label = "Shuffle",
            active = shuffleActive,
            motion = SegmentMotion.WIGGLE,
            badge = if (state.shuffleState == "smart") Icons.Rounded.AutoAwesome else null,
            enabled = enabled,
            onClick = {
                haptics.click()
                onAction(PlayerAction.Shuffle)
            },
        )
        VerticalDivider(Modifier.height(DividerHeight), color = Color.White.copy(alpha = 0.18f))
        OtPillSegment(
            icon = if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            label = when {
                repeatOne -> "Repeat one"
                repeatAll -> "Repeat all"
                else -> "Repeat off"
            },
            active = repeatOne || repeatAll,
            motion = SegmentMotion.SPIN,
            enabled = enabled,
            onClick = {
                haptics.click()
                onAction(PlayerAction.Repeat)
            },
        )
    }
}

/** A single segment inside the modes pill. */
@Composable
private fun OtPillSegment(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    motion: SegmentMotion,
    badge: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (active) Color.White.copy(alpha = 0.20f) else Color.Transparent, label = "seg")
    val fg by animateColorAsState(if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, label = "segFg")
    val kick = remember { Animatable(0f) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        kick.snapTo(0f)
        kick.animateTo(1f, tween(if (motion == SegmentMotion.SPIN) 520 else 420, easing = FastOutSlowInEasing))
        kick.snapTo(0f)
    }
    Box(
        Modifier
            .fillMaxHeight()
            .width(SegmentWidth)
            .clickable(enabled = enabled) { taps++; onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, label, tint = fg,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    val k = kick.value
                    val wave = kotlin.math.sin(Math.PI.toFloat() * k)
                    when (motion) {
                        SegmentMotion.WIGGLE -> {
                            rotationZ = kotlin.math.sin(k * 3f * 2f * Math.PI.toFloat()) * 14f * (1f - k)
                            translationX = wave * 2.dp.toPx()
                        }
                        SegmentMotion.SPIN -> {
                            rotationZ = 360f * k
                            val sc = 1f - 0.15f * wave
                            scaleX = sc
                            scaleY = sc
                        }
                        SegmentMotion.PULSE -> {
                            val sc = 1f + 0.28f * wave
                            scaleX = sc
                            scaleY = sc
                        }
                    }
                },
        )
        if (badge != null) {
            Icon(badge, null, tint = fg, modifier = Modifier.align(Alignment.Center).padding(start = 22.dp, bottom = 20.dp).size(13.dp))
        }
    }
}
