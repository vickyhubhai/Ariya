/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings.appearance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.ariya.music.R
import moe.rukamori.archivetune.constants.LyricsAnimationStyle
import moe.rukamori.archivetune.constants.LyricsAnimationStyleKey
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.rememberEnumPreference

private val PREVIEW_LINES = listOf("Lost in the rhythm", "Of a song that feels like you", "Every note echoes", "Through the quiet night")

@Composable
fun LyricsAnimationStyleScreen(navController: NavController) {
    val (selected, onSelect) = rememberEnumPreference(
        LyricsAnimationStyleKey,
        defaultValue = LyricsAnimationStyle.FLUID,
    )

    val displayStyles = remember {
        listOf(
            LyricsAnimationStyle.FLUID,
            LyricsAnimationStyle.GLOW,
            LyricsAnimationStyle.FADE,
            LyricsAnimationStyle.BOUNCE,
            LyricsAnimationStyle.KARAOKE,
            LyricsAnimationStyle.SLIDE,
            LyricsAnimationStyle.ZOOM,
        )
    }

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.lyrics_animation_style)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        scrollable = false,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // ── Live Preview ─────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                LyricsAnimPreviewCard(selected = selected)
            }

            Text(
                text = stringResource(R.string.select_a_style),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            LazyColumn(
                modifier = Modifier.weight(0.58f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(displayStyles) { style ->
                    LyricsAnimOptionRow(
                        style = style,
                        isSelected = style == selected,
                        onClick = { onSelect(style) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LyricsAnimPreviewCard(selected: LyricsAnimationStyle) {
    val accent = MaterialTheme.colorScheme.primary
    val infiniteTransition = rememberInfiniteTransition(label = "lyrics_anim")

    // Cycling active line index (0..3)
    val rawProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = PREVIEW_LINES.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(PREVIEW_LINES.size * 1800, easing = LinearEasing), RepeatMode.Restart),
        label = "line_progress",
    )
    val activeLineIdx = rawProgress.toInt().coerceIn(0, PREVIEW_LINES.lastIndex)

    // Word-level progress for KARAOKE
    val wordProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "word_progress",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.Start,
            modifier = Modifier.fillMaxWidth(),
        ) {
            PREVIEW_LINES.forEachIndexed { idx, line ->
                val isActive = idx == activeLineIdx

                val alpha by animateFloatAsState(
                    targetValue = if (isActive) 1f else when (selected) {
                        LyricsAnimationStyle.FADE -> 0.25f
                        else -> 0.45f
                    },
                    animationSpec = tween(400),
                    label = "line_alpha_$idx",
                )

                val scale by animateFloatAsState(
                    targetValue = if (isActive) when (selected) {
                        LyricsAnimationStyle.BOUNCE -> 1.08f
                        LyricsAnimationStyle.FLUID -> 1.04f
                        else -> 1.0f
                    } else 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
                    label = "line_scale_$idx",
                )

                val glowAlpha by animateFloatAsState(
                    targetValue = if (isActive && selected == LyricsAnimationStyle.GLOW) 0.5f else 0f,
                    animationSpec = tween(300),
                    label = "glow_$idx",
                )

                val slideOffset by animateFloatAsState(
                    targetValue = if (isActive && selected == LyricsAnimationStyle.SLIDE) 0f else if (!isActive && selected == LyricsAnimationStyle.SLIDE) 8f else 0f,
                    animationSpec = tween(350, easing = FastOutSlowInEasing),
                    label = "slide_$idx",
                )

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            this.alpha = alpha
                            scaleX = scale
                            scaleY = scale
                            translationY = slideOffset
                        },
                ) {
                    if (selected == LyricsAnimationStyle.GLOW && isActive && glowAlpha > 0f) {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = accent.copy(alpha = glowAlpha),
                            modifier = Modifier.blur(8.dp),
                        )
                    }

                    if (selected == LyricsAnimationStyle.KARAOKE && isActive) {
                        // Simulate word-by-word reveal with a split text approach
                        val words = line.split(" ")
                        val revealedCount = (wordProgress * words.size).toInt().coerceIn(0, words.size)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            words.forEachIndexed { wi, word ->
                                Text(
                                    text = "$word ",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (wi < revealedCount) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                                )
                            }
                        }
                    } else {
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (isActive) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsAnimOptionRow(
    style: LyricsAnimationStyle,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val bgColor by animateColorAsState(
        if (isSelected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        animationSpec = tween(200),
        label = "la_bg",
    )
    val scale by animateFloatAsState(if (isSelected) 1f else 0.98f, spring(0.7f, 400f), label = "la_scale")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.5.dp, if (isSelected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = when (style) {
                    LyricsAnimationStyle.FLUID -> stringResource(R.string.lyrics_animation_style_fluid)
                    LyricsAnimationStyle.GLOW -> stringResource(R.string.lyrics_animation_style_glow)
                    LyricsAnimationStyle.FADE -> stringResource(R.string.lyrics_animation_style_fade)
                    LyricsAnimationStyle.BOUNCE -> stringResource(R.string.lyrics_animation_style_bounce)
                    LyricsAnimationStyle.KARAOKE -> stringResource(R.string.lyrics_animation_style_karaoke)
                    LyricsAnimationStyle.SLIDE -> "Slide"
                    else -> style.name.lowercase().replaceFirstChar { it.uppercase() }
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = when (style) {
                    LyricsAnimationStyle.FLUID -> "Spring physics scale with smooth transitions"
                    LyricsAnimationStyle.GLOW -> "Active line glows with accent color bloom"
                    LyricsAnimationStyle.FADE -> "Inactive lines fade to near-transparent"
                    LyricsAnimationStyle.BOUNCE -> "Active line bounces with spring scale"
                    LyricsAnimationStyle.KARAOKE -> "Word-by-word reveal with color sweep"
                    LyricsAnimationStyle.SLIDE -> "Lines slide in from offset"
                    else -> "Custom lyrics animation"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier.size(24.dp).clip(CircleShape).background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
            }
        }
    }
}
