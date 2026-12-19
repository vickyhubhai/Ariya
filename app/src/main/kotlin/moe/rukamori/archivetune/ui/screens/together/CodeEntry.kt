/*
 * Ariya (2026) | by Vicky
 * OpenTune (2026) | Original Together UI implementation
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.together

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import moe.rukamori.archivetune.together.nostr.RoomCode
import kotlin.math.roundToInt

/**
 * Keeps the 12-character room code in shape while someone types or pastes
 * it: non-alphabet characters fall away, invite links collapse to their
 * code, and invalid keystrokes signal [Edit.rejected] so the field can shake.
 */
internal object CodeEntry {
    data class Edit(val raw: String, val rejected: Boolean)

    private val allowed = RoomCode.ALPHABET.toSet()

    /**
     * Turns whatever the field received — one key, a backspace, a pasted
     * code or a whole invite link — into the up-to-12 valid characters to hold.
     */
    fun accept(before: String, incoming: String): Edit {
        if (incoming.length <= before.length && incoming.all { it.uppercaseChar() in allowed || it == '-' || it == ' ' }) {
            val trimmed = clean(incoming)
            return Edit(trimmed, rejected = false)
        }
        val fromLink = RoomCode.find(incoming) ?: RoomCode.parse(incoming)
        if (fromLink != null) return Edit(fromLink.raw, rejected = false)

        val filtered = clean(incoming)
        val addedNothingValid = filtered == clean(before) && incoming.length > before.length
        return Edit(filtered, rejected = addedNothingValid)
    }

    private fun clean(s: String): String =
        s.uppercase().filter { it in allowed }.take(RoomCode.LENGTH)

    /** What sits in box [index] (0..11), or ' ' when empty. */
    fun cell(raw: String, index: Int): Char = raw.getOrNull(index) ?: ' '

    /** Index of the box the next typed character will fill, 0..11, or 12 when full. */
    fun active(raw: String): Int = raw.length.coerceAtMost(RoomCode.LENGTH)

    const val GROUP = 4

    fun dashBefore(index: Int): Boolean = index > 0 && index % GROUP == 0

    fun pretty(raw: String): String = raw.chunked(GROUP).joinToString("-")

    fun code(raw: String): RoomCode? = RoomCode.parse(raw)
}

/**
 * Twelve rounded boxes in three groups of four for typing or pasting a room
 * code. Held over a hidden text field so keyboards, paste and autofill all
 * behave naturally while the user sees evenly spaced, readable characters.
 */
@Composable
internal fun CodeField(
    raw: String,
    onChange: (String) -> Unit,
    onGo: () -> Unit,
    shake: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    var localShake by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }

    val totalShake = shake + localShake
    LaunchedEffect(totalShake) {
        if (totalShake == 0) return@LaunchedEffect
        shakeOffset.snapTo(0f)
        shakeOffset.animateTo(
            0f,
            keyframes {
                durationMillis = 360
                (-10f) at 60 using FastOutSlowInEasing
                10f at 130 using FastOutSlowInEasing
                (-7f) at 200 using FastOutSlowInEasing
                7f at 260 using FastOutSlowInEasing
                (-3f) at 310 using FastOutSlowInEasing
            },
        )
    }

    val errorTint = remember { Animatable(0f) }
    LaunchedEffect(totalShake) {
        if (totalShake == 0) return@LaunchedEffect
        errorTint.snapTo(1f)
        errorTint.animateTo(0f, tween(450))
    }

    val blink = if (focused && enabled) {
        val t = rememberInfiniteTransition(label = "caret")
        val a by t.animateFloat(1f, 0f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "caretA")
        a
    } else {
        0f
    }

    val active = if (focused && enabled) CodeEntry.active(raw) else -1

    Box(
        modifier = modifier
            .fillMaxWidth()
            .offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
    ) {
        BasicTextField(
            value = raw,
            onValueChange = { incoming ->
                val edit = CodeEntry.accept(raw, incoming)
                if (edit.rejected) localShake++
                if (edit.raw != raw) onChange(edit.raw)
            },
            enabled = enabled,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            cursorBrush = SolidColor(Color.Transparent),
            decorationBox = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .focusRequester(requester)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Room code, 12 characters" },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                ) {
                    requester.requestFocus()
                    keyboard?.show()
                },
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until RoomCode.LENGTH) {
                if (CodeEntry.dashBefore(i)) {
                    Text(
                        "-",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        color = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = 1.dp),
                    )
                }
                val ch = CodeEntry.cell(raw, i)
                val filled = ch != ' '
                val isCurrent = i == active
                val baseBorder = when {
                    isCurrent -> scheme.primary
                    filled -> scheme.outlineVariant.copy(alpha = 0.85f)
                    else -> scheme.outlineVariant.copy(alpha = 0.4f)
                }
                val borderColor by animateColorAsState(
                    targetValue = lerp(baseBorder, scheme.error, errorTint.value),
                    animationSpec = tween(160),
                    label = "cellBorder",
                )
                val bg = when {
                    isCurrent -> scheme.primaryContainer.copy(alpha = 0.45f)
                    filled -> scheme.surfaceContainerHighest.copy(alpha = 0.7f)
                    else -> scheme.surfaceContainerLow.copy(alpha = 0.7f)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(0.76f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .border(if (isCurrent) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (filled) {
                        Text(
                            ch.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            ),
                            color = scheme.onSurface,
                        )
                    } else if (isCurrent) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .height(16.dp)
                                .background(scheme.primary.copy(alpha = blink), RoundedCornerShape(1.dp)),
                        )
                    }
                }
            }
        }
    }
}

private fun lerp(a: Color, b: Color, t: Float): Color =
    Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = a.alpha + (b.alpha - a.alpha) * t,
    )
