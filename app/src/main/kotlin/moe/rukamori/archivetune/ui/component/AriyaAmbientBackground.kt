/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

@Composable
fun AriyaAmbientBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val background = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val isDark = background.luminance() < 0.5f
    val brush = remember(isDark, background, primary) {
        if (isDark) {
            Brush.verticalGradient(
                0f to Color(0xFF0B1020),
                0.55f to Color(0xFF0D1226),
                1f to Color(0xFF090D18),
            )
        } else {
            Brush.verticalGradient(
                0f to background,
                1f to primary.copy(alpha = 0.06f).compositeOver(background),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(brush)
            .drawBehind {
                if (isDark) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF6D5DFB).copy(alpha = 0.10f), Color.Transparent),
                            center = Offset(size.width / 2f, size.height * 0.08f),
                            radius = size.maxDimension * 0.55f,
                        ),
                    )
                }
            },
        content = content,
    )
}
