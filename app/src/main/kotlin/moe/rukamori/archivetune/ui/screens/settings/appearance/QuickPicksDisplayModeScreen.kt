/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.screens.settings.appearance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.ariya.music.R
import moe.rukamori.archivetune.constants.QuickPicksDisplayMode
import moe.rukamori.archivetune.constants.QuickPicksDisplayModeKey
import moe.rukamori.archivetune.ui.screens.settings.components.YumaSettingsScaffold
import moe.rukamori.archivetune.ui.utils.backToMain
import moe.rukamori.archivetune.utils.rememberEnumPreference

@Composable
fun QuickPicksDisplayModeScreen(navController: NavController) {
    val (selected, onSelect) = rememberEnumPreference(
        QuickPicksDisplayModeKey,
        defaultValue = QuickPicksDisplayMode.HERO,
    )

    YumaSettingsScaffold(
        title = { Text(stringResource(R.string.quick_picks_display_mode)) },
        onBackClick = navController::navigateUp,
        onBackLongClick = navController::backToMain,
        scrollable = false,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // ── Live Preview (top ~42%) ──────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                QuickPicksModePreviewCard(selected = selected)
            }

            // ── Divider label ────────────────────────────────────────────
            Text(
                text = stringResource(R.string.select_a_style),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            // ── Option List ──────────────────────────────────────────────
            LazyColumn(
                modifier = Modifier.weight(0.58f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(QuickPicksDisplayMode.entries) { mode ->
                    QuickPicksModeOptionRow(
                        mode = mode,
                        isSelected = mode == selected,
                        onClick = { onSelect(mode) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPicksModePreviewCard(selected: QuickPicksDisplayMode) {
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Header label
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Top,
        ) {
            Text(
                text = "Quick Picks",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))

            when (selected) {
                QuickPicksDisplayMode.HERO -> {
                    // Large hero artwork cards in a row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        repeat(3) { idx ->
                            Column(
                                modifier = Modifier.width(85.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = if (idx == 0) 0.75f else 0.3f + idx * 0.1f)),
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(Modifier.width(60.dp).height(5.dp).background(Color.White.copy(alpha = 0.5f), CircleShape))
                                Spacer(Modifier.height(3.dp))
                                Box(Modifier.width(40.dp).height(4.dp).background(Color.White.copy(alpha = 0.3f), CircleShape))
                            }
                        }
                    }
                }
                QuickPicksDisplayMode.CARD -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(3) { idx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = if (idx == 0) 0.2f else 0.08f))
                                    .border(1.dp, accent.copy(alpha = if (idx == 0) 0.5f else 0.1f), RoundedCornerShape(10.dp))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = 0.6f + idx * 0.1f)))
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Box(Modifier.width(90.dp).height(5.dp).background(Color.White.copy(alpha = 0.7f), CircleShape))
                                    Spacer(Modifier.height(4.dp))
                                    Box(Modifier.width(60.dp).height(4.dp).background(Color.White.copy(alpha = 0.4f), CircleShape))
                                }
                            }
                        }
                    }
                }
                QuickPicksDisplayMode.LIST -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(4) { idx ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.White.copy(alpha = 0.15f + idx * 0.05f)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Box(Modifier.width(100.dp).height(5.dp).background(Color.White.copy(alpha = 0.6f), CircleShape))
                                    Spacer(Modifier.height(3.dp))
                                    Box(Modifier.width(65.dp).height(4.dp).background(Color.White.copy(alpha = 0.35f), CircleShape))
                                }
                            }
                        }
                    }
                }
                QuickPicksDisplayMode.AURORA -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(3) { idx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                accent.copy(alpha = 0.18f - idx * 0.03f),
                                                Color(0xFF6750A4).copy(alpha = 0.1f),
                                            ),
                                        ),
                                    )
                                    .border(1.dp, accent.copy(alpha = 0.4f - idx * 0.08f), RoundedCornerShape(12.dp))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .shadow(4.dp, RoundedCornerShape(8.dp), spotColor = accent)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(accent.copy(alpha = 0.65f + idx * 0.1f)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Box(Modifier.width(85.dp).height(5.dp).background(Color.White, CircleShape))
                                    Spacer(Modifier.height(3.dp))
                                    Box(Modifier.width(55.dp).height(4.dp).background(Color.White.copy(alpha = 0.55f), CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPicksModeOptionRow(
    mode: QuickPicksDisplayMode,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val bgColor by animateColorAsState(
        if (isSelected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        animationSpec = tween(200),
        label = "qp_bg",
    )
    val scale by animateFloatAsState(
        if (isSelected) 1f else 0.98f,
        spring(0.7f, 400f),
        label = "qp_scale",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(
                1.5.dp,
                if (isSelected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = when (mode) {
                    QuickPicksDisplayMode.HERO -> stringResource(R.string.quick_picks_display_mode_hero)
                    QuickPicksDisplayMode.CARD -> stringResource(R.string.quick_picks_display_mode_card)
                    QuickPicksDisplayMode.LIST -> stringResource(R.string.quick_picks_display_mode_list)
                    QuickPicksDisplayMode.AURORA -> stringResource(R.string.quick_picks_display_mode_aurora)
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = when (mode) {
                    QuickPicksDisplayMode.HERO -> "Large artwork cards in a horizontal shelf"
                    QuickPicksDisplayMode.CARD -> "Compact cards with artwork and metadata"
                    QuickPicksDisplayMode.LIST -> "Minimal vertical list view"
                    QuickPicksDisplayMode.AURORA -> "Gradient glass cards with aura glow effects"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
