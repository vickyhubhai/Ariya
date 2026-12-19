/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings.appearance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariya.music.R
import moe.rukamori.archivetune.constants.LyricsAnimationStyle
import moe.rukamori.archivetune.constants.QuickPicksDisplayMode

@Composable
fun QuickPicksModePreviewSelector(
    selected: QuickPicksDisplayMode,
    onSelect: (QuickPicksDisplayMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            text = stringResource(R.string.quick_picks_display_mode),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Text(
            text = "Choose how recommendation shelves and song cards render on Home",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(QuickPicksDisplayMode.entries) { mode ->
                val isSelected = mode == selected
                val accent = MaterialTheme.colorScheme.primary
                val ringColor by animateColorAsState(if (isSelected) accent else Color.White.copy(alpha = 0.1f), label = "qpRing")
                val scale by animateFloatAsState(if (isSelected) 1f else 0.95f, spring(0.7f, 500f), label = "qpScale")

                Column(
                    modifier = Modifier
                        .width(130.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelect(mode) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Preview Card Graphic
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .border(2.dp, ringColor, RoundedCornerShape(14.dp))
                            .padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (mode) {
                            QuickPicksDisplayMode.HERO -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(accent.copy(alpha = 0.6f)),
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(modifier = Modifier.width(50.dp).height(5.dp).background(Color.White.copy(alpha = 0.4f), CircleShape))
                                }
                            }
                            QuickPicksDisplayMode.CARD -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.25f)).padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)).background(accent))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Box(modifier = Modifier.width(44.dp).height(6.dp).background(Color.White.copy(alpha = 0.7f), CircleShape))
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(modifier = Modifier.width(28.dp).height(4.dp).background(Color.White.copy(alpha = 0.4f), CircleShape))
                                    }
                                }
                            }
                            QuickPicksDisplayMode.LIST -> {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    repeat(3) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.3f)))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(modifier = Modifier.width(70.dp).height(4.dp).background(Color.White.copy(alpha = 0.5f), CircleShape))
                                        }
                                    }
                                }
                            }
                            QuickPicksDisplayMode.AURORA -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.35f), Color(0xFF6750A4).copy(alpha = 0.2f))))
                                        .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                        .padding(6.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .shadow(6.dp, CircleShape, spotColor = accent)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(accent),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column {
                                            Box(modifier = Modifier.width(55.dp).height(5.dp).background(Color.White, CircleShape))
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Box(modifier = Modifier.width(35.dp).height(4.dp).background(Color.White.copy(alpha = 0.6f), CircleShape))
                                        }
                                    }
                                }
                            }
                        }

                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when (mode) {
                            QuickPicksDisplayMode.HERO -> stringResource(R.string.quick_picks_display_mode_hero)
                            QuickPicksDisplayMode.CARD -> stringResource(R.string.quick_picks_display_mode_card)
                            QuickPicksDisplayMode.LIST -> stringResource(R.string.quick_picks_display_mode_list)
                            QuickPicksDisplayMode.AURORA -> stringResource(R.string.quick_picks_display_mode_aurora)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun LyricsAnimationPreviewSelector(
    selected: LyricsAnimationStyle,
    onSelect: (LyricsAnimationStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayStyles = listOf(
        LyricsAnimationStyle.FLUID,
        LyricsAnimationStyle.GLOW,
        LyricsAnimationStyle.FADE,
        LyricsAnimationStyle.BOUNCE,
        LyricsAnimationStyle.KARAOKE,
        LyricsAnimationStyle.ZOOM,
    )

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            text = stringResource(R.string.lyrics_animation_style),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Text(
            text = "Active line and word-by-word animation behavior on the Lyrics sheet",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(displayStyles) { style ->
                val isSelected = style == selected
                val accent = MaterialTheme.colorScheme.primary

                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(style) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) accent else Color.White.copy(alpha = 0.1f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = when (style) {
                                LyricsAnimationStyle.FLUID -> stringResource(R.string.lyrics_animation_style_fluid)
                                LyricsAnimationStyle.GLOW -> stringResource(R.string.lyrics_animation_style_glow)
                                LyricsAnimationStyle.FADE -> stringResource(R.string.lyrics_animation_style_fade)
                                LyricsAnimationStyle.BOUNCE -> stringResource(R.string.lyrics_animation_style_bounce)
                                LyricsAnimationStyle.KARAOKE -> stringResource(R.string.lyrics_animation_style_karaoke)
                                LyricsAnimationStyle.ZOOM -> stringResource(R.string.lyrics_animation_style_zoom)
                                else -> style.name
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
