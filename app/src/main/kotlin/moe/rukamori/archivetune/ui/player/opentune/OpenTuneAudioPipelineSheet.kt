/*
 * Ariya (2026) | by Vicky
 * OpenTune (GPL-3.0) Audio Pipeline (SignalPath) port
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.player.opentune

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ariya.music.R
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.playback.audio.AudioSignalPathState
import moe.rukamori.archivetune.ui.component.YumaPopupSheet
import moe.rukamori.archivetune.ui.haptics.rememberYumaHaptics
import moe.rukamori.archivetune.ui.theme.LocalYumaAppearance
import moe.rukamori.archivetune.ui.theme.LocalYumaColors
import moe.rukamori.archivetune.ui.theme.darkYumaColorScheme
import moe.rukamori.archivetune.ui.theme.resolveAppearanceSpec
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val RAIL_WIDTH = 44.dp
private val NODE_SIZE = 32.dp
private val NODE_CENTER = 30.dp
private const val BEAM_DP_PER_S = 260f
private const val BEAM_REST_MS = 700L
private const val BEAM_FADE = 0.35f

private data class PipelineStage(
    val icon: ImageVector,
    val title: String,
    val rows: List<Pair<String, String>> = emptyList(),
    val content: (@Composable () -> Unit)? = null,
)

/**
 * Interactive OpenTune-style Audio Pipeline sheet showing every stage the live signal traverses:
 * Track Info, Decoder, Resampler, DSP, and Output Device, with an animated beam orbiting each stage ring.
 */
@Composable
fun OpenTuneAudioPipelineSheet(
    visible: Boolean,
    signalPath: AudioSignalPathState,
    accentColor: Color,
    containerColor: Color,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolvedAccent =
        remember(accentColor) {
            if (accentColor == Color.Transparent) Color.White else accentColor
        }
    val appearance = LocalYumaAppearance.current
    val sheetSurfaceColor =
        remember(containerColor, resolvedAccent, appearance.isAmoled, appearance.elevatedSurface) {
            when {
                appearance.isAmoled -> Color(0xFF0A0A0D)
                containerColor == Color.Transparent -> appearance.elevatedSurface
                else -> lerp(containerColor, Color(0xFF141418), 0.35f).copy(alpha = 1f)
            }
        }
    val darkScheme =
        remember(resolvedAccent) {
            darkColorScheme(primary = resolvedAccent)
        }
    val darkSpec = remember(appearance.style, appearance.isAmoled, darkScheme) {
        resolveAppearanceSpec(appearance.style, darkTheme = true, pureBlack = appearance.isAmoled, colorScheme = darkScheme)
    }

    YumaPopupSheet(
        visible = visible,
        onDismiss = onDismiss,
        modifier = modifier,
        containerColor = sheetSurfaceColor,
        contentColor = Color.White,
    ) {
        MaterialTheme(colorScheme = darkScheme) {
            CompositionLocalProvider(
                LocalContentColor provides Color.White,
                LocalYumaColors provides darkYumaColorScheme(
                    colorScheme = darkScheme,
                    glassBackground = darkSpec.glassBackground,
                    glassBorder = darkSpec.glassBorder,
                    isAmoled = darkSpec.isAmoled,
                ),
            ) {
                OpenTuneAudioPipelineContent(
                    signalPath = signalPath,
                    accentColor = resolvedAccent,
                    onDone = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun OpenTuneAudioPipelineContent(
    signalPath: AudioSignalPathState,
    accentColor: Color,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }
    var streamVolume by remember {
        mutableIntStateOf(
            runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull() ?: -1,
        )
    }
    val maxStreamVolume = remember(audioManager) {
        runCatching { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrNull() ?: -1
    }

    DisposableEffect(context, audioManager) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    ctx: Context?,
                    intent: Intent?,
                ) {
                    val v = runCatching { audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull()
                    if (v != null) streamVolume = v
                }
            }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        runCatching {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val stages = buildPipelineStages(
        signalPath = signalPath,
        streamVolume = streamVolume,
        maxStreamVolume = maxStreamVolume,
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.audio_pipeline_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.audio_pipeline_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 14.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
        ) {
            PipelineTimeline(
                stages = stages,
                beamColor = lerp(Color.White, accentColor, 0.3f),
            )
        }

        Spacer(Modifier.height(14.dp))
        PipelineDoneButton(
            text = stringResource(R.string.audio_pipeline_done),
            accentColor = accentColor,
            onClick = onDone,
        )
    }
}

@Composable
private fun buildPipelineStages(
    signalPath: AudioSignalPathState,
    streamVolume: Int,
    maxStreamVolume: Int,
): List<PipelineStage> {
    val source = signalPath.source
    val decoder = signalPath.decoder
    val resampler = signalPath.resampler
    val dsp = signalPath.dsp
    val output = signalPath.output

    val sourceSpecs = buildList {
        if (source.codec.isNotBlank()) add(source.codec)
        if (source.isLossless && source.bitsPerSample > 0) add("${source.bitsPerSample}-bit")
        if (source.sampleRateHz > 0) add(formatKhz(source.sampleRateHz))
        if (source.bitrateBps > 0) add("${source.bitrateBps / 1000} kbps")
        if (source.channels > 0) add(formatChannelLabel(source.channels))
    }

    val trackRate = resampler.inputSampleRateHz.takeIf { it > 0 }
        ?: decoder.sampleRateHz.takeIf { it > 0 }
        ?: source.sampleRateHz.takeIf { it > 0 }
    val targetRate = resampler.outputSampleRateHz.takeIf { it > 0 }
        ?: output.mixerSampleRateHz.takeIf { it > 0 }
        ?: trackRate

    val resamplerTypeLabel = when (resampler.resamplerType) {
        AudioSignalPathState.ResamplerType.SINC -> stringResource(R.string.signal_path_resampler_sinc)
        AudioSignalPathState.ResamplerType.ANDROID_MIXER -> stringResource(R.string.signal_path_resampler_android)
        AudioSignalPathState.ResamplerType.NONE -> stringResource(R.string.signal_path_none)
    }
    val resamplerCutoff = when {
        resampler.resamplerType != AudioSignalPathState.ResamplerType.SINC -> "—"
        resampler.filterTaps > 0 ->
            buildString {
                append(resampler.filterTaps).append("-tap Kaiser")
                if (resampler.stopbandDb > 0) append(", ").append(resampler.stopbandDb).append(" dB")
            }
        else -> stringResource(R.string.signal_path_unmeasured)
    }

    val audibleEffects = dsp.activeProcessors
        .filter { it != AudioSignalPathState.DspProcessor.NORMALIZATION }
        .map { processorLabel(it) }

    val tempoText =
        if (kotlin.math.abs(dsp.speed - 1f) < 0.005f && kotlin.math.abs(dsp.pitch - 1f) < 0.005f) {
            "1.00x"
        } else {
            String.format(Locale.ROOT, "%.2fx speed, %.2fx pitch", dsp.speed, dsp.pitch)
        }

    val loudnessText = when {
        !dsp.isNormalizationEnabled -> stringResource(R.string.signal_path_off)
        dsp.loudnessGainDb != null -> String.format(Locale.ROOT, "%+.1f dB", dsp.loudnessGainDb)
        else -> stringResource(R.string.signal_path_unmeasured)
    }

    val outputIcon = when {
        output.isCasting -> Icons.Rounded.Cast
        output.deviceKind == AudioSignalPathState.OutputDeviceKind.USB_DAC -> Icons.Rounded.Usb
        output.deviceKind == AudioSignalPathState.OutputDeviceKind.BLUETOOTH -> Icons.Rounded.BluetoothAudio
        output.deviceKind == AudioSignalPathState.OutputDeviceKind.WIRED -> Icons.Rounded.Headphones
        else -> Icons.Rounded.Speaker
    }
    val fallbackDeviceName = when (output.deviceKind) {
        AudioSignalPathState.OutputDeviceKind.USB_DAC -> stringResource(R.string.signal_path_device_usb)
        AudioSignalPathState.OutputDeviceKind.WIRED -> stringResource(R.string.signal_path_device_wired)
        AudioSignalPathState.OutputDeviceKind.BLUETOOTH -> stringResource(R.string.signal_path_device_bluetooth)
        AudioSignalPathState.OutputDeviceKind.HDMI -> stringResource(R.string.signal_path_device_hdmi)
        AudioSignalPathState.OutputDeviceKind.SPEAKER -> stringResource(R.string.signal_path_device_speaker)
    }
    val deviceName =
        if (output.isCasting) {
            output.castDeviceName.ifBlank { "Cast" }
        } else {
            output.deviceName.ifBlank { fallbackDeviceName }
        }
    val audioTrackRate = output.sampleRateHz.takeIf { it > 0 } ?: trackRate
    val audioTrackSpec = listOfNotNull(
        output.audioTrackEncodingLabel.takeIf { it.isNotBlank() } ?: dsp.pcmFormatLabel,
        audioTrackRate?.let(::formatKhz),
    ).joinToString(" / ")

    return listOf(
        PipelineStage(
            icon = Icons.Rounded.Description,
            title = stringResource(R.string.signal_path_stage_track_info),
            content = {
                TrackInfoStageContent(
                    sourceProvider = source.sourceProvider.ifBlank { stringResource(R.string.signal_path_waiting_stream) },
                    specs = sourceSpecs,
                    pcmKbps = source.pcmKbps,
                )
            },
        ),
        PipelineStage(
            icon = Icons.Rounded.Memory,
            title = stringResource(R.string.signal_path_stage_decoder),
            rows = listOfNotNull(
                stringResource(R.string.signal_path_label_decoder_name) to
                    decoder.decoderName.ifBlank {
                        if (decoder.isOffload) "Hardware offload" else stringResource(R.string.signal_path_starting)
                    },
                decoder.decoderOutputLabel.takeIf { it.isNotBlank() }?.let {
                    stringResource(R.string.signal_path_label_format) to it
                },
            ),
        ),
        PipelineStage(
            icon = Icons.Rounded.Tune,
            title = stringResource(R.string.signal_path_stage_resampler),
            rows = listOf(
                stringResource(R.string.signal_path_label_io_rate) to
                    if (trackRate != null && targetRate != null) {
                        "${formatKhz(trackRate)} → ${formatKhz(targetRate)}"
                    } else {
                        stringResource(R.string.signal_path_unknown)
                    },
                stringResource(R.string.signal_path_label_type) to resamplerTypeLabel,
                stringResource(R.string.signal_path_label_cutoff) to resamplerCutoff,
                stringResource(R.string.signal_path_label_quality) to
                    if (resampler.isActive) {
                        stringResource(R.string.signal_path_resampled)
                    } else {
                        stringResource(R.string.signal_path_passthrough)
                    },
            ),
        ),
        PipelineStage(
            icon = Icons.Rounded.GraphicEq,
            title = stringResource(R.string.signal_path_stage_dsp),
            rows = listOfNotNull(
                stringResource(R.string.signal_path_label_pcm_format) to dsp.pcmFormatLabel,
                stringResource(R.string.signal_path_label_effects) to
                    if (audibleEffects.isEmpty()) {
                        stringResource(R.string.signal_path_bypassed)
                    } else {
                        audibleEffects.joinToString(", ")
                    },
                stringResource(R.string.signal_path_label_tempo) to tempoText,
                stringResource(R.string.signal_path_label_loudness) to loudnessText,
                stringResource(R.string.signal_path_label_dither) to
                    if (dsp.isDithered) {
                        stringResource(R.string.signal_path_dither_tpdf)
                    } else {
                        stringResource(R.string.signal_path_dither_bypassed)
                    },
                stringResource(R.string.signal_path_label_system_effects) to
                    if (dsp.isSystemEffectsOpen) {
                        stringResource(R.string.signal_path_open)
                    } else {
                        stringResource(R.string.signal_path_closed)
                    },
                dsp.bufferMs.takeIf { it > 0 }?.let { ms ->
                    val frameText = if (dsp.bufferFrames > 0) " (${dsp.bufferFrames} frames)" else ""
                    stringResource(R.string.signal_path_label_buffer) to "$ms ms$frameText"
                },
            ),
        ),
        PipelineStage(
            icon = outputIcon,
            title = stringResource(R.string.signal_path_stage_output_short),
            rows = listOfNotNull(
                stringResource(R.string.signal_path_label_device) to deviceName,
                stringResource(R.string.signal_path_label_audiotrack) to audioTrackSpec,
                output.mixerSampleRateHz.takeIf { it > 0 }?.let { rate ->
                    stringResource(R.string.signal_path_label_system) to "AudioFlinger mixer, ${formatKhz(rate)}"
                },
                if (output.isBitPerfect) {
                    val bitLabel = output.bitDepth.takeIf { it > 0 }?.let { "$it-bit" } ?: ""
                    val rateLabel = output.sampleRateHz.takeIf { it > 0 }?.let(::formatKhz) ?: ""
                    stringResource(R.string.signal_path_bit_perfect) to
                        listOf(deviceName, rateLabel, bitLabel).filter { it.isNotBlank() }.joinToString(", ")
                } else {
                    null
                },
                if (streamVolume >= 0 && maxStreamVolume > 0) {
                    stringResource(R.string.signal_path_label_volume) to "$streamVolume of $maxStreamVolume"
                } else {
                    null
                },
            ),
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackInfoStageContent(
    sourceProvider: String,
    specs: List<String>,
    pcmKbps: Long,
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = sourceProvider,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
        if (specs.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                specs.forEach { spec ->
                    Text(
                        text = spec,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.onSurface.copy(alpha = 0.08f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
        if (pcmKbps > 0L) {
            Text(
                text = stringResource(R.string.signal_path_pcm_kbps_decoded, pcmKbps),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PipelineTimeline(
    stages: List<PipelineStage>,
    beamColor: Color,
) {
    val animationsDisabled = LocalAnimationsDisabled.current
    val clock = remember { mutableLongStateOf(-1L) }
    if (!animationsDisabled) {
        LaunchedEffect(Unit) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { clock.longValue = it - start }
            }
        }
    } else {
        clock.longValue = -1L
    }

    val nodeY = remember { mutableStateMapOf<Int, Float>() }
    val boxRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val railColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onPlaced { boxRef[0] = it }
            .drawWithContent {
                val centres = stages.indices.map { nodeY[it] ?: return@drawWithContent drawContent() }
                val cx = RAIL_WIDTH.toPx() / 2f
                val r = NODE_SIZE.toPx() / 2f
                for (i in 0 until centres.lastIndex) {
                    drawLine(
                        color = railColor.copy(alpha = 0.26f),
                        start = Offset(cx, centres[i] + r),
                        end = Offset(cx, centres[i + 1] - r),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
                drawContent()

                val t = clock.longValue
                val path = PipelineBeamPath(centres, cx, r, lead = 26.dp.toPx())
                val head =
                    if (t < 0L || animationsDisabled) {
                        -1f
                    } else {
                        val runMs = (path.length / (BEAM_DP_PER_S * density) * 1000f).toLong().coerceAtLeast(1L)
                        val inRun = t % (runMs + BEAM_REST_MS)
                        if (inRun > runMs) -1f else inRun / runMs.toFloat() * path.length
                    }
                val falloff = 30.dp.toPx()
                centres.forEachIndexed { i, cy ->
                    val (from, to) = path.orbit(i)
                    val off =
                        when {
                            head < 0f -> Float.MAX_VALUE
                            head < from -> from - head
                            head > to -> head - to
                            else -> 0f
                        }
                    val act = (1f - off / falloff).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                    drawStageRing(beamColor, Offset(cx, cy), r, act)
                }
                if (head >= 0f) {
                    drawStageBeam(
                        path = path,
                        head = head,
                        ink = beamColor,
                        fade = (path.remaining(head) / BEAM_FADE).coerceIn(0f, 1f),
                    )
                }
            },
    ) {
        Column {
            stages.forEachIndexed { i, stage ->
                PipelineStageRow(
                    stage = stage,
                    last = i == stages.lastIndex,
                    reportNodeY = { node ->
                        val parent = boxRef[0]
                        if (parent != null && parent.isAttached && node.isAttached) {
                            nodeY[i] = parent.localPositionOf(node, Offset(node.size.width / 2f, node.size.height / 2f)).y
                        }
                    },
                )
            }
        }
    }
}

private class PipelineBeamPath(
    private val centres: List<Float>,
    private val cx: Float,
    private val r: Float,
    lead: Float,
) {
    private fun halfTurns(i: Int) = if (i == centres.lastIndex) 2 else 3
    private fun orbitLen(i: Int) = halfTurns(i) * PI.toFloat() * r
    private val orbitStart = FloatArray(centres.size)
    private val startY = (centres.first() - r - lead).coerceAtLeast(0f)
    val length: Float

    init {
        var d = 0f
        var y = startY
        centres.forEachIndexed { i, cy ->
            d += (cy - r) - y
            orbitStart[i] = d
            d += orbitLen(i)
            y = cy + r
        }
        length = d
    }

    fun orbit(i: Int) = orbitStart[i] to orbitStart[i] + orbitLen(i)

    fun remaining(d: Float): Float {
        val s = orbitStart.last()
        return if (d <= s) 1f else (1f - (d - s) / orbitLen(centres.lastIndex)).coerceIn(0f, 1f)
    }

    fun at(d: Float): Offset {
        centres.forEachIndexed { i, cy ->
            val s = orbitStart[i]
            if (d < s) return Offset(cx, (cy - r) - (s - d))
            if (d <= s + orbitLen(i) || i == centres.lastIndex) {
                val angle = (-PI / 2 + (d - s).coerceAtMost(orbitLen(i)) / orbitLen(i) * halfTurns(i) * PI).toFloat()
                return Offset(cx + r * cos(angle), cy + r * sin(angle))
            }
        }
        return Offset(cx, centres.last() - r)
    }
}

private fun DrawScope.drawStageRing(
    ink: Color,
    center: Offset,
    radius: Float,
    act: Float,
) {
    if (act > 0f) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(ink.copy(alpha = 0.30f * act), ink.copy(alpha = 0f)),
                center = center,
                radius = radius + 10.dp.toPx(),
            ),
            radius = radius + 10.dp.toPx(),
            center = center,
            blendMode = BlendMode.Plus,
        )
        drawCircle(ink.copy(alpha = 0.22f * act), radius + 1.2.dp.toPx(), center, style = Stroke(2.dp.toPx()))
    }
    drawCircle(ink.copy(alpha = 0.35f + 0.6f * act), radius, center, style = Stroke(1.2.dp.toPx()))
}

private fun DrawScope.drawStageBeam(
    path: PipelineBeamPath,
    head: Float,
    ink: Color,
    fade: Float = 1f,
) {
    if (fade <= 0f) return
    val tail = 40.dp.toPx()
    val steps = 22
    for (k in steps downTo 0) {
        val d = head - tail * k / steps
        if (d < 0f) continue
        val f = 1f - k / steps.toFloat()
        val p = path.at(d)
        drawCircle(ink.copy(alpha = 0.10f * f * f * fade), 5.dp.toPx(), p, blendMode = BlendMode.Plus)
        drawCircle(ink.copy(alpha = 0.95f * f * f * fade), 1.3.dp.toPx(), p)
    }
    val h = path.at(head)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(ink.copy(alpha = 0.55f * fade), ink.copy(alpha = 0f)),
            center = h,
            radius = 8.dp.toPx(),
        ),
        radius = 8.dp.toPx(),
        center = h,
        blendMode = BlendMode.Plus,
    )
    drawCircle(Color.White.copy(alpha = fade), 2.dp.toPx(), h)
}

@Composable
private fun PipelineStageRow(
    stage: PipelineStage,
    last: Boolean,
    reportNodeY: (LayoutCoordinates) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column {
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.width(RAIL_WIDTH)) {
                Box(
                    modifier = Modifier
                        .padding(top = NODE_CENTER - NODE_SIZE / 2)
                        .align(Alignment.TopCenter)
                        .onGloballyPositioned { reportNodeY(it) }
                        .size(NODE_SIZE)
                        .clip(CircleShape)
                        .background(Color(0xFF131315)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = stage.icon,
                        contentDescription = null,
                        tint = colors.onSurface.copy(alpha = 0.9f),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            Column(Modifier.padding(start = 10.dp, top = 20.dp, bottom = 16.dp)) {
                Text(
                    text = stage.title.uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                stage.content?.invoke()
                stage.rows.forEach { (label, value) ->
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.onSurface)) {
                                append("$label: ")
                            }
                            withStyle(SpanStyle(color = colors.onSurface.copy(alpha = 0.92f))) {
                                append(value)
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
        if (!last) {
            HorizontalDivider(
                modifier = Modifier.padding(start = RAIL_WIDTH + 10.dp),
                color = colors.outlineVariant.copy(alpha = 0.5f),
            )
        }
    }
}

@Composable
private fun PipelineDoneButton(
    text: String,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val haptics = rememberYumaHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val animationsDisabled = LocalAnimationsDisabled.current
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !animationsDisabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "pipelineDonePress",
    )
    val fill = lerp(Color.White.copy(alpha = 0.14f), accentColor.copy(alpha = 0.28f), 0.5f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(CircleShape)
            .background(fill)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.click()
                    onClick()
                },
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun processorLabel(processor: AudioSignalPathState.DspProcessor): String = when (processor) {
    AudioSignalPathState.DspProcessor.CUSTOM_EQ -> stringResource(R.string.signal_path_dsp_eq)
    AudioSignalPathState.DspProcessor.STAGE -> stringResource(R.string.signal_path_dsp_stage)
    AudioSignalPathState.DspProcessor.SPATIAL -> stringResource(R.string.signal_path_dsp_spatial)
    AudioSignalPathState.DspProcessor.REVERB -> stringResource(R.string.signal_path_dsp_reverb)
    AudioSignalPathState.DspProcessor.LOUDNESS -> stringResource(R.string.signal_path_dsp_loudness)
    AudioSignalPathState.DspProcessor.EIGHT_D -> stringResource(R.string.signal_path_dsp_eight_d)
    AudioSignalPathState.DspProcessor.CROSSMIX -> stringResource(R.string.signal_path_dsp_crossmix)
    AudioSignalPathState.DspProcessor.NORMALIZATION -> stringResource(R.string.signal_path_dsp_normalization)
}

@Composable
private fun formatChannelLabel(channels: Int): String = when (channels) {
    1 -> stringResource(R.string.signal_path_channels_mono)
    2 -> stringResource(R.string.signal_path_channels_stereo)
    else -> stringResource(R.string.signal_path_channels_multi, channels)
}

internal fun formatKhz(sampleRateHz: Int): String {
    val formatted = String.format(Locale.ROOT, "%.1f", sampleRateHz / 1000.0).removeSuffix(".0")
    return "$formatted kHz"
}
