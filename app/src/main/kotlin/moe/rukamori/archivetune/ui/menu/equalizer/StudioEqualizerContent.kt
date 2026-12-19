/*
 * Ariya (2026) | Studio Master Equalizer
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.menu.equalizer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val STUDIO_10_BANDS = listOf(
    "31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz"
)

@Composable
internal fun StudioEqualizerContent(
    eqState: EqualizerState,
    bandLevelsMb: List<Int>,
    onBandLevelChange: (Int, Int) -> Unit,
    onOutputGainChange: (Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onResetFlat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preampDb = (eqState.outputGainMb / 100f).coerceIn(-15f, 15f)
    val accent = Color(0xFF00E5FF) // Studio Cyan

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C1014))
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        // Master Audiophile Specs Strip
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
            color = Color(0xFF141920),
            shape = RoundedCornerShape(16.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "STUDIO MASTER EQ",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    letterSpacing = 1.2.sp,
                                ),
                            )
                            Text(
                                text = "10-Band Precision Parametric DSP • 64-bit Float",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = accent.copy(alpha = 0.8f),
                                ),
                            )
                        }
                    }

                    Switch(
                        checked = eqState.eqEnabled,
                        onCheckedChange = { eqState.setEqEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = accent,
                            checkedTrackColor = accent.copy(alpha = 0.3f),
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Preamp Headroom Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "PREAMP HEADROOM",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.7f),
                        ),
                    )
                    Text(
                        text = "%+.1f dB".format(preampDb),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                        ),
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = preampDb,
                    onValueChange = { newDb ->
                        val mb = (newDb * 100f).roundToInt().coerceIn(-1500, 1500)
                        if (mb != 0 && !eqState.outputGainEnabled) {
                            eqState.setOutputGainEnabled(true)
                        }
                        onOutputGainChange(mb)
                    },
                    valueRange = -15f..15f,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.15f),
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Fader Bank (Scrollable 15 Bands)
        Text(
            text = "FREQUENCY BANDS (ISO SERIES)",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.6f),
                letterSpacing = 1.sp,
            ),
        )

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp)),
            color = Color(0xFF141920),
            shape = RoundedCornerShape(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val bandsToShow = if (bandLevelsMb.isNotEmpty()) bandLevelsMb else List(10) { 0 }
                bandsToShow.forEachIndexed { idx, levelMb ->
                    val freqLabel = STUDIO_10_BANDS.getOrElse(idx) { "${idx + 1}" }
                    val gainDb = levelMb / 100f

                    Column(
                        modifier = Modifier.width(44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // dB Readout
                        Text(
                            text = "%+.1f".format(gainDb),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (gainDb != 0f) accent else Color.White.copy(alpha = 0.4f),
                            ),
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // Vertical Fader Slider
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Slider(
                                value = gainDb,
                                onValueChange = { newDb ->
                                    onBandLevelChange(idx, (newDb * 100f).roundToInt())
                                },
                                valueRange = -15f..15f,
                                modifier = Modifier
                                    .size(width = 160.dp, height = 36.dp)
                                    .graphicsLayer {
                                        rotationZ = 270f
                                    },
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.15f),
                                ),
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Frequency Label
                        Text(
                            text = freqLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.7f),
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Studio Profiles Chips
        Text(
            text = "ACOUSTIC PROFILES",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.6f),
                letterSpacing = 1.sp,
            ),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val presets = listOf("Flat Reference", "Sub-Bass Punch", "Vocal Air", "Acoustic Warmth", "Loudness Monitor")
            presets.forEach { name ->
                FilterChip(
                    selected = false,
                    onClick = {
                        when (name) {
                            "Flat Reference" -> onResetFlat()
                            "Sub-Bass Punch" -> {
                                if (!eqState.eqEnabled) eqState.setEqEnabled(true)
                                onBandLevelChange(0, 600)
                                onBandLevelChange(1, 500)
                                onBandLevelChange(2, 350)
                            }
                            "Vocal Air" -> {
                                if (!eqState.eqEnabled) eqState.setEqEnabled(true)
                                onBandLevelChange(5, 250)
                                onBandLevelChange(6, 400)
                                onBandLevelChange(7, 450)
                            }
                            "Acoustic Warmth" -> {
                                if (!eqState.eqEnabled) eqState.setEqEnabled(true)
                                onBandLevelChange(1, 300)
                                onBandLevelChange(2, 250)
                                onBandLevelChange(4, 150)
                                onBandLevelChange(7, 200)
                            }
                            "Loudness Monitor" -> {
                                if (!eqState.eqEnabled) eqState.setEqEnabled(true)
                                onBandLevelChange(0, 450)
                                onBandLevelChange(1, 300)
                                onBandLevelChange(8, 350)
                                onBandLevelChange(9, 400)
                            }
                        }
                    },
                    label = { Text(name, fontFamily = FontFamily.Monospace, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF141920),
                        labelColor = Color.White.copy(alpha = 0.85f),
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
