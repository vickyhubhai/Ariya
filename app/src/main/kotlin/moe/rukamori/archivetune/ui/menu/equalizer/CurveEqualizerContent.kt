/*
 * Ariya (2026) | Interactive Response Curve Equalizer
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.menu.equalizer

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val CURVE_10_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

@Composable
internal fun CurveEqualizerContent(
    eqState: EqualizerState,
    bandLevelsMb: List<Int>,
    onBandLevelChange: (Int, Int) -> Unit,
    onResetFlat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val bands = remember(bandLevelsMb) {
        if (bandLevelsMb.isNotEmpty()) bandLevelsMb else List(10) { 0 }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        // Top Switch & Reset
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Dynamic Curve",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Interactive 10-Band ISO Response Curve",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onResetFlat) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Flat")
                    }
                    Switch(
                        checked = eqState.eqEnabled,
                        onCheckedChange = { eqState.setEqEnabled(it) },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Large Interactive Response Curve Canvas
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp)),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            shape = RoundedCornerShape(20.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .pointerInput(bands) {
                        detectDragGestures { change, _ ->
                            val width = size.width.toFloat()
                            val height = size.height.toFloat()
                            val x = change.position.x.coerceIn(0f, width)
                            val y = change.position.y.coerceIn(0f, height)

                            val bandIndex = ((x / width) * bands.size).toInt().coerceIn(0, bands.lastIndex)
                            val normalizedGain = 1f - (y / height) // 0..1
                            val gainDb = (normalizedGain - 0.5f) * 30f // -15 dB .. +15 dB
                            onBandLevelChange(bandIndex, (gainDb * 100f).roundToInt())
                        }
                    }
                    .pointerInput(bands) {
                        detectTapGestures { offset ->
                            val width = size.width.toFloat()
                            val height = size.height.toFloat()
                            val x = offset.x.coerceIn(0f, width)
                            val y = offset.y.coerceIn(0f, height)

                            val bandIndex = ((x / width) * bands.size).toInt().coerceIn(0, bands.lastIndex)
                            val normalizedGain = 1f - (y / height)
                            val gainDb = (normalizedGain - 0.5f) * 30f
                            onBandLevelChange(bandIndex, (gainDb * 100f).roundToInt())
                        }
                    },
            ) {
                val width = size.width
                val height = size.height
                val midY = height / 2f

                // Zero line
                drawLine(
                    color = Color.White.copy(alpha = 0.2f),
                    start = Offset(0f, midY),
                    end = Offset(width, midY),
                    strokeWidth = 1.dp.toPx(),
                )

                // Grid lines (-10dB, +10dB)
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, midY - height * 0.33f),
                    end = Offset(width, midY - height * 0.33f),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, midY + height * 0.33f),
                    end = Offset(width, midY + height * 0.33f),
                    strokeWidth = 1.dp.toPx(),
                )

                val lastIdx = (bands.size - 1).coerceAtLeast(1)
                val points = bands.indices.map { idx ->
                    val x = (idx.toFloat() / lastIdx) * width
                    val gainDb = (bands.getOrElse(idx) { 0 } / 100f).coerceIn(-15f, 15f)
                    val y = midY - (gainDb / 15f) * (height / 2.2f)
                    Offset(x, y)
                }

                // Smooth cubic bezier path
                val curvePath = Path().apply {
                    moveTo(points[0].x, points[0].y)
                    for (i in 0 until points.size - 1) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }

                // Fill gradient under curve
                val fillPath = Path().apply {
                    addPath(curvePath)
                    lineTo(width, height)
                    lineTo(0f, height)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accent.copy(alpha = 0.35f), Color.Transparent),
                        startY = 0f,
                        endY = height,
                    ),
                )

                // Stroke curve
                drawPath(
                    path = curvePath,
                    color = accent,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )

                // Draw points on each band
                points.forEach { pt ->
                    drawCircle(
                        color = Color.White,
                        radius = 4.dp.toPx(),
                        center = pt,
                    )
                    drawCircle(
                        color = accent,
                        radius = 2.dp.toPx(),
                        center = pt,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Signature Presets
        Text(
            text = "PRESET CURVES",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val presets = listOf("Signature", "Hi-Fi Clarity", "Late Night", "Bass Boom", "Vocal Pop")
            presets.forEach { name ->
                FilterChip(
                    selected = false,
                    onClick = {
                        if (!eqState.eqEnabled) eqState.setEqEnabled(true)
                        when (name) {
                            "Signature" -> {
                                onBandLevelChange(0, 450); onBandLevelChange(1, 350); onBandLevelChange(2, 200)
                                onBandLevelChange(5, -100); onBandLevelChange(6, 100); onBandLevelChange(8, 350)
                            }
                            "Hi-Fi Clarity" -> {
                                onBandLevelChange(0, 200); onBandLevelChange(3, -150); onBandLevelChange(7, 300); onBandLevelChange(9, 400)
                            }
                            "Late Night" -> {
                                onBandLevelChange(0, 300); onBandLevelChange(1, 200); onBandLevelChange(8, -300); onBandLevelChange(9, -400)
                            }
                            "Bass Boom" -> {
                                onBandLevelChange(0, 700); onBandLevelChange(1, 600); onBandLevelChange(2, 450)
                            }
                            "Vocal Pop" -> {
                                onBandLevelChange(5, 300); onBandLevelChange(6, 450); onBandLevelChange(7, 400)
                            }
                        }
                    },
                    label = { Text(name) },
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Interactive Faders
        Text(
            text = "FINE-TUNE BANDS",
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
            shape = RoundedCornerShape(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                bands.indices.forEach { idx ->
                    val gainMb = bands.getOrElse(idx) { 0 }
                    val gainDb = gainMb / 100f
                    val label = CURVE_10_LABELS.getOrElse(idx) { "${idx + 1}" }

                    Column(
                        modifier = Modifier.width(42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "%+.1f".format(gainDb),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (gainDb != 0f) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(140.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Slider(
                                value = gainDb,
                                onValueChange = { newDb ->
                                    onBandLevelChange(idx, (newDb * 100f).roundToInt())
                                },
                                valueRange = -15f..15f,
                                modifier = Modifier
                                    .size(width = 140.dp, height = 32.dp)
                                    .graphicsLayer { rotationZ = 270f },
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
