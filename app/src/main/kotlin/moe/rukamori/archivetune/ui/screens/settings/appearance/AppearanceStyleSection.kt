/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.screens.settings.appearance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariya.music.R
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.ui.component.PreferenceGroupTitle
import moe.rukamori.archivetune.ui.screens.settings.AppearanceUiActions
import moe.rukamori.archivetune.ui.screens.settings.AppearanceUiState
import moe.rukamori.archivetune.ui.settings.SettingsDimensions
import moe.rukamori.archivetune.ui.theme.AppearanceStyle
import moe.rukamori.archivetune.ui.theme.LocalYumaAppearance
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.yumaClickable
import moe.rukamori.archivetune.ui.theme.yumaGlassCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceStyleSection(
    state: AppearanceUiState,
    actions: AppearanceUiActions,
    modifier: Modifier = Modifier,
) {
    AppearanceStyleSection(
        selectedStyle = state.appearanceStyle,
        useDarkTheme = state.useDarkTheme,
        onStyleSelected = actions.onAppearanceStyleChange,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceStyleSection(
    selectedStyle: AppearanceStyle,
    useDarkTheme: Boolean,
    onStyleSelected: (AppearanceStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYumaColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        PreferenceGroupTitle(
            title = stringResource(R.string.appearance_customization_title),
        )

        Text(
            text = stringResource(R.string.appearance_customization_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(
                start = SettingsDimensions.SectionHeaderHorizontalPadding,
                end = SettingsDimensions.SectionHeaderHorizontalPadding,
                bottom = 10.dp,
            ),
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWideLayout = maxWidth >= 600.dp
            val styles = AppearanceStyle.entries

            if (isWideLayout) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    styles.forEach { style ->
                        AppearanceStylePreviewCard(
                            style = style,
                            isSelected = selectedStyle == style,
                            useDarkTheme = useDarkTheme,
                            onClick = { onStyleSelected(style) },
                            modifier = Modifier.width(168.dp),
                        )
                    }
                }
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(styles, key = { it.name }) { style ->
                        AppearanceStylePreviewCard(
                            style = style,
                            isSelected = selectedStyle == style,
                            useDarkTheme = useDarkTheme,
                            onClick = { onStyleSelected(style) },
                            modifier = Modifier.width(156.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceStylePreviewCard(
    style: AppearanceStyle,
    isSelected: Boolean,
    useDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val disableAnimations = LocalAnimationsDisabled.current
    val appearance = LocalYumaAppearance.current
    val yumaColors = LocalYumaColors.current
    val accent = MaterialTheme.colorScheme.primary

    val targetScale = if (isSelected) 1.0f else 0.98f
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (disableAnimations) snap() else tween(220),
        label = "appearanceCardScale",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) accent else appearance.glassBorder,
        animationSpec = if (disableAnimations) snap() else tween(220),
        label = "appearanceCardBorder",
    )

    val title = when (style) {
        AppearanceStyle.FROSTED_GLASS -> stringResource(R.string.appearance_style_frosted_glass)
        AppearanceStyle.CLEAR_GLASS -> stringResource(R.string.appearance_style_clear_glass)
        AppearanceStyle.LIQUID_GLASS -> stringResource(R.string.appearance_style_liquid_glass)
        AppearanceStyle.MINIMAL -> stringResource(R.string.appearance_style_minimal)
        AppearanceStyle.DARK_AMOLED -> stringResource(R.string.appearance_style_dark_amoled)
    }

    val subtitle = when (style) {
        AppearanceStyle.FROSTED_GLASS -> stringResource(R.string.appearance_style_frosted_glass_desc)
        AppearanceStyle.CLEAR_GLASS -> stringResource(R.string.appearance_style_clear_glass_desc)
        AppearanceStyle.LIQUID_GLASS -> stringResource(R.string.appearance_style_liquid_glass_desc)
        AppearanceStyle.MINIMAL -> stringResource(R.string.appearance_style_minimal_desc)
        AppearanceStyle.DARK_AMOLED -> stringResource(R.string.appearance_style_dark_amoled_desc)
    }

    val cardShape = RoundedCornerShape(20.dp)

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics { selected = isSelected }
            .yumaClickable(pressedScale = 0.96f, onClick = onClick)
            .yumaGlassCard(
                shape = cardShape,
                backgroundColor = yumaColors.glassBackground,
                borderColor = borderColor,
                strokeWidth = if (isSelected) 2.dp else appearance.borderStrokeWidth,
            )
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(14.dp)),
        ) {
            StyleMiniatureScene(
                style = style,
                useDarkTheme = useDarkTheme,
                accentColor = accent,
                modifier = Modifier.fillMaxSize(),
            )

            if (isSelected) {
                Surface(
                    shape = CircleShape,
                    color = accent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.appearance_style_selected),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) accent else yumaColors.textPrimary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(3.dp))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = yumaColors.textSecondary,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StyleMiniatureScene(
    style: AppearanceStyle,
    useDarkTheme: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val isDarkPreview = useDarkTheme || style == AppearanceStyle.DARK_AMOLED

    val backdropBrush = when (style) {
        AppearanceStyle.DARK_AMOLED -> Brush.verticalGradient(
            listOf(Color.Black, Color(0xFF040406)),
        )
        AppearanceStyle.MINIMAL -> Brush.verticalGradient(
            if (isDarkPreview) {
                listOf(Color(0xFF17171B), Color(0xFF121216))
            } else {
                listOf(Color(0xFFF3F3F7), Color(0xFFE9E9EF))
            },
        )
        AppearanceStyle.LIQUID_GLASS -> Brush.linearGradient(
            colors = if (isDarkPreview) {
                listOf(
                    accentColor.copy(alpha = 0.45f),
                    Color(0xFF1A2238),
                    accentColor.copy(alpha = 0.28f),
                )
            } else {
                listOf(
                    accentColor.copy(alpha = 0.30f),
                    Color(0xFFE7EEFF),
                    accentColor.copy(alpha = 0.22f),
                )
            },
            start = Offset.Zero,
            end = Offset(300f, 300f),
        )
        AppearanceStyle.CLEAR_GLASS -> Brush.linearGradient(
            colors = if (isDarkPreview) {
                listOf(Color(0xFF233044), Color(0xFF141821))
            } else {
                listOf(Color(0xFFDCE7FF), Color(0xFFF2F6FF))
            },
        )
        AppearanceStyle.FROSTED_GLASS -> Brush.verticalGradient(
            colors = if (isDarkPreview) {
                listOf(accentColor.copy(alpha = 0.25f), Color(0xFF15161B))
            } else {
                listOf(accentColor.copy(alpha = 0.20f), Color(0xFFECEEF6))
            },
        )
    }

    val cardBg = when (style) {
        AppearanceStyle.FROSTED_GLASS -> if (isDarkPreview) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.72f)
        AppearanceStyle.CLEAR_GLASS -> if (isDarkPreview) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.34f)
        AppearanceStyle.LIQUID_GLASS -> if (isDarkPreview) accentColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.56f)
        AppearanceStyle.MINIMAL -> if (isDarkPreview) Color(0xFF222228) else Color.White
        AppearanceStyle.DARK_AMOLED -> Color(0xFF0A0A0D)
    }

    val cardBorder = when (style) {
        AppearanceStyle.FROSTED_GLASS -> Color.White.copy(alpha = if (isDarkPreview) 0.22f else 0.55f)
        AppearanceStyle.CLEAR_GLASS -> Color.White.copy(alpha = if (isDarkPreview) 0.38f else 0.85f)
        AppearanceStyle.LIQUID_GLASS -> accentColor.copy(alpha = 0.55f)
        AppearanceStyle.MINIMAL -> if (isDarkPreview) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)
        AppearanceStyle.DARK_AMOLED -> Color.White.copy(alpha = 0.15f)
    }

    val barLineColor = if (isDarkPreview) Color.White.copy(alpha = 0.82f) else Color(0xFF1E1E24)
    val subLineColor = if (isDarkPreview) Color.White.copy(alpha = 0.42f) else Color(0xFF1E1E24).copy(alpha = 0.42f)

    Box(
        modifier = modifier
            .background(backdropBrush)
            .padding(8.dp),
    ) {
        // Decorative ambient glow for glass styles
        if (style == AppearanceStyle.LIQUID_GLASS || style == AppearanceStyle.FROSTED_GLASS || style == AppearanceStyle.CLEAR_GLASS) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .align(Alignment.TopEnd)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = if (style == AppearanceStyle.CLEAR_GLASS) 0.42f else 0.28f)),
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Mock Top Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(barLineColor),
                )
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                )
            }

            // Mock Content Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(cardBg)
                    .then(
                        if (style == AppearanceStyle.LIQUID_GLASS) {
                            Modifier.background(
                                Brush.linearGradient(
                                    0.0f to Color.White.copy(alpha = 0.22f),
                                    0.5f to accentColor.copy(alpha = 0.10f),
                                    1.0f to Color.Transparent,
                                ),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .border(BorderStroke(0.8.dp, cardBorder), RoundedCornerShape(9.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .size(width = 58.dp, height = 5.dp)
                            .clip(CircleShape)
                            .background(barLineColor),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 40.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(subLineColor),
                    )
                }
            }

            // Mock Mini-Player Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(cardBg)
                    .border(BorderStroke(0.8.dp, cardBorder), RoundedCornerShape(11.dp))
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(accentColor),
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 34.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(barLineColor),
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = barLineColor,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}
