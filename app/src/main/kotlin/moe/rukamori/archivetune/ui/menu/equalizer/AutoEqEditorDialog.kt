/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package moe.rukamori.archivetune.ui.menu.equalizer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import com.ariya.music.R
import moe.rukamori.archivetune.autoeq.AutoEqCodec
import moe.rukamori.archivetune.autoeq.AutoEqLimits
import moe.rukamori.archivetune.autoeq.AutoEqProfileDto
import moe.rukamori.archivetune.autoeq.AutoEqSavedProfileDto
import moe.rukamori.archivetune.audiodsp.FilterType
import moe.rukamori.archivetune.audiodsp.ParametricEQ
import moe.rukamori.archivetune.audiodsp.ParametricEQBand

/** Shapes the auto-eq editor uses: the same logarithmic axis the charts draw on. */
private val EDITOR_FREQ_MIN = AutoEqLimits.MIN_FREQUENCY_HZ
private val EDITOR_FREQ_LOG_SPAN = ln(AutoEqLimits.MAX_FREQUENCY_HZ / EDITOR_FREQ_MIN)

internal fun freqToSliderPosition(hz: Double): Float =
    ((ln(hz.coerceAtLeast(1.0)) - ln(EDITOR_FREQ_MIN)) / EDITOR_FREQ_LOG_SPAN).toFloat().coerceIn(0f, 1f)

internal fun sliderPositionToFreq(position: Float): Double =
    (EDITOR_FREQ_MIN * exp(position.toDouble() * EDITOR_FREQ_LOG_SPAN))
        .coerceIn(AutoEqLimits.MIN_FREQUENCY_HZ, AutoEqLimits.MAX_FREQUENCY_HZ)
        .let { (it * 10).roundToInt() / 10.0 }

/**
 * Editing the applied correction by hand: preamp, and per band the frequency, gain, Q and shape
 * the lab published, plus muting and adding.
 *
 * A change is written once the listener lets go of a control instead of on every pixel, because
 * each write re-installs the filter chain on the live players and a dragged slider would otherwise
 * rebuild it sixty times a second. The curve being edited is the curve that plays.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AutoEqEditorDialog(
    profile: AutoEqProfileDto?,
    onDismiss: () -> Unit,
    onCommit: (ParametricEQ) -> Unit,
    onSaveAs: (String) -> Unit,
    onResetToLab: () -> Unit,
    onApplySaved: (AutoEqSavedProfileDto) -> Unit,
    saved: List<AutoEqSavedProfileDto>,
) {
    // Resolved here rather than passed in, so the editor starts from exactly the filters the audio
    // path is running - lab text, overrides and all - and not from a second copy of that math.
    val active = profile ?: return
    val resolved = remember(active) { AutoEqCodec.resolve(active) }

    var draft by remember(resolved) { mutableStateOf(resolved.eq) }
    var showSaveDialog by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.auto_eq_editor_title),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                onCommit(draft)
                                onDismiss()
                            },
                        ) {
                            Text(text = stringResource(R.string.auto_eq_done))
                        }
                    },
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                )

                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = active.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    AutoEqResponseChart(eq = draft)

                    // Said while the preamp slider is right there: the room a boost needs is set by
                    // the preamp, and the editor that can fix a clipping curve should say so.
                    if (resolved.problems.isNotEmpty()) {
                        AutoEqProblemPanel(resolved.problems)
                    }

                    AutoEqSliderRow(
                        label = stringResource(R.string.auto_eq_preamp),
                        value = draft.preamp,
                        valueRange = AutoEqLimits.MIN_PREAMP_DB..AutoEqLimits.MAX_PREAMP_DB,
                        step = 0.5,
                        format = { "%.1f dB".format(it) },
                        onValueChange = { draft = draft.copy(preamp = it) },
                        onCommit = { draft = draft.copy(preamp = AutoEqLimits.clampPreamp(draft.preamp)); onCommit(draft) },
                    )

                    if (draft.bands.isEmpty()) {
                        Text(
                            text = stringResource(R.string.auto_eq_no_bands),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    draft.bands.forEachIndexed { index, band ->
                        AutoEqBandCard(
                            index = index,
                            band = band,
                            onUpdate = { updated ->
                                draft = draft.copy(bands = draft.bands.toMutableList().also { it[index] = updated })
                            },
                            onCommitBand = { onCommit(draft) },
                            onToggle = { enabled ->
                                draft = draft.copy(bands = draft.bands.toMutableList().also { it[index] = it[index].copy(enabled = enabled) })
                                onCommit(draft)
                            },
                            onDelete = {
                                draft = draft.copy(bands = draft.bands.filterIndexed { i, _ -> i != index })
                                onCommit(draft)
                            },
                            onTypeChange = { type ->
                                draft = draft.copy(bands = draft.bands.toMutableList().also { it[index] = it[index].copy(filterType = type) })
                                onCommit(draft)
                            },
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val added =
                                ParametricEQBand(
                                    frequency = 1_000.0,
                                    gain = 0.0,
                                    q = 1.0,
                                    filterType = FilterType.PK,
                                )
                            draft = draft.copy(bands = draft.bands + added)
                            onCommit(draft)
                        },
                        enabled = draft.bands.size < AutoEqLimits.MAX_EDITOR_BANDS,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.auto_eq_add_band))
                    }
                    if (draft.bands.size >= AutoEqLimits.MAX_EDITOR_BANDS) {
                        Text(
                            text = stringResource(R.string.auto_eq_band_limit, AutoEqLimits.MAX_EDITOR_BANDS),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    ) {
                        OutlinedButton(
                            onClick = onResetToLab,
                            enabled = active.isCustom,
                        ) {
                            Text(text = stringResource(R.string.auto_eq_reset_lab))
                        }
                        OutlinedButton(onClick = { showSaveDialog = true }) {
                            Text(text = stringResource(R.string.auto_eq_save_as))
                        }
                    }

                    if (saved.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.auto_eq_saved_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        saved.forEach { entry ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(onClick = { onApplySaved(entry) }) {
                                    Text(text = stringResource(R.string.auto_eq_apply))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AutoEqNameDialog(
            title = stringResource(R.string.auto_eq_save_as),
            confirmLabel = stringResource(R.string.save),
            onDismiss = { showSaveDialog = false },
            onSubmit = { name ->
                showSaveDialog = false
                onSaveAs(name)
            },
        )
    }
}

@Composable
private fun AutoEqBandCard(
    index: Int,
    band: ParametricEQBand,
    onUpdate: (ParametricEQBand) -> Unit,
    onCommitBand: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onTypeChange: (FilterType) -> Unit,
) {
    Surface(
        color = if (band.enabled) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.auto_eq_band_title, index + 1),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = band.enabled,
                    onCheckedChange = onToggle,
                    thumbContent = {
                        Icon(
                            painter = painterResource(id = if (band.enabled) R.drawable.check else R.drawable.close),
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    },
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        painter = painterResource(R.drawable.delete),
                        contentDescription = stringResource(R.string.auto_eq_delete_band),
                    )
                }
            }

            AutoEqSliderRow(
                label = stringResource(R.string.auto_eq_frequency),
                value = freqToSliderPosition(band.frequency).toDouble(),
                valueRange = 0.0..1.0,
                step = 0.001,
                format = { "%.0f Hz".format(sliderPositionToFreq(it.toFloat())) },
                onValueChange = { position -> onUpdate(band.copy(frequency = sliderPositionToFreq(position.toFloat()))) },
                onCommit = {
                    onUpdate(band.copy(frequency = AutoEqLimits.clampFrequency(band.frequency)))
                    onCommitBand()
                },
            )

            AutoEqSliderRow(
                label = stringResource(R.string.auto_eq_gain),
                value = band.gain,
                valueRange = AutoEqLimits.MIN_GAIN_DB..AutoEqLimits.MAX_GAIN_DB,
                step = 0.5,
                format = { "%.1f dB".format(it) },
                onValueChange = { onUpdate(band.copy(gain = it)) },
                onCommit = {
                    onUpdate(band.copy(gain = AutoEqLimits.clampGain(band.gain)))
                    onCommitBand()
                },
                // A resonant low- or high-pass has no gain to set, and pretending otherwise would
                // show a number the DSP is not using.
                enabled = band.filterType != FilterType.LPQ && band.filterType != FilterType.HPQ,
            )

            AutoEqSliderRow(
                label = stringResource(R.string.auto_eq_q),
                value = band.q,
                valueRange = AutoEqLimits.MIN_Q..AutoEqLimits.MAX_Q,
                step = 0.05,
                format = { "%.2f".format(it) },
                onValueChange = { onUpdate(band.copy(q = it)) },
                onCommit = {
                    onUpdate(band.copy(q = AutoEqLimits.clampQ(band.q)))
                    onCommitBand()
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AUTO_EQ_FILTER_TYPES.forEach { type ->
                    FilterChip(
                        selected = band.filterType == type,
                        onClick = { onTypeChange(type) },
                        label = { Text(text = type.name) },
                        colors =
                            FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        border = null,
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoEqSliderRow(
    label: String,
    value: Double,
    valueRange: ClosedFloatingPointRange<Double>,
    step: Double,
    format: (Double) -> String,
    onValueChange: (Double) -> Unit,
    onCommit: () -> Unit,
    enabled: Boolean = true,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(84.dp),
            )
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive).toFloat(),
                onValueChange = { onValueChange(snapToStep(it.toDouble(), valueRange, step)) },
                onValueChangeFinished = onCommit,
                valueRange = valueRange.start.toFloat()..valueRange.endInclusive.toFloat(),
                enabled = enabled,
                colors =
                    SliderDefaults.colors(
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surface,
                    ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = format(value),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                modifier = Modifier.width(72.dp),
            )
        }
    }
}

/** Keeps a dragged slider on the step the profile uses, so the number shown is the number stored. */
private fun snapToStep(
    raw: Double,
    range: ClosedFloatingPointRange<Double>,
    step: Double,
): Double {
    if (step <= 0.0) return raw.coerceIn(range.start, range.endInclusive)
    val snapped = (raw / step).roundToInt() * step
    return (snapped * 1000).roundToInt() / 1000.0
}

private val AUTO_EQ_FILTER_TYPES = listOf(FilterType.PK, FilterType.LSC, FilterType.HSC, FilterType.LPQ, FilterType.HPQ)

/** One text box for a name, used by "save this curve as". */
@Composable
internal fun AutoEqNameDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text(text = stringResource(R.string.eq_profile_name)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(value.trim()) },
                enabled = value.isNotBlank(),
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}
