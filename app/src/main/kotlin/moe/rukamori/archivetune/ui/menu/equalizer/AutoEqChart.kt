/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.ui.menu.equalizer

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import com.ariya.music.R
import moe.rukamori.archivetune.autoeq.AutoEqMeasurement
import moe.rukamori.archivetune.audiodsp.ParametricEQ
import moe.rukamori.archivetune.audiodsp.ParametricEqResponse

/** Lowest frequency the plot draws; below this the correction is not meaningful on a phone. */
internal const val AUTO_EQ_PLOT_START_HZ = 20.0

private const val PLOT_POINTS_PER_OCTAVE = 10

/**
 * The numbers a chart needs, computed away from the render loop.
 *
 * Kept as a plain function because the claim being tested is the important one: the line drawn for
 * a profile is the response of the filters the DSP would install, sampled from the same math the
 * audio thread uses.
 */
internal data class AutoEqPlot(
    val frequencies: DoubleArray,
    val correctionDb: DoubleArray,
    val measurementFrequencies: DoubleArray,
    val measurementDb: DoubleArray,
    /** Half-height of the plot in dB, padded so the curve never touches the frame. */
    val dbLimit: Double,
    val topHz: Double,
) {
    val hasCorrection: Boolean
        get() = correctionDb.isNotEmpty()

    val hasMeasurement: Boolean
        get() = measurementDb.isNotEmpty() && measurementDb.size == measurementFrequencies.size
}

internal fun buildAutoEqPlot(
    eq: ParametricEQ,
    measurement: AutoEqMeasurement?,
    sampleRateHz: Int,
): AutoEqPlot {
    val topHz = min(AUTO_EQ_PLOT_MAX_HZ, sampleRateHz / 2.0)
    val grid =
        ParametricEqResponse.logGrid(
            sampleRate = sampleRateHz,
            startHz = AUTO_EQ_PLOT_START_HZ,
            endHz = topHz,
            pointsPerOctave = PLOT_POINTS_PER_OCTAVE,
        )
    val correction = ParametricEqResponse.bandsCurve(eq, grid, sampleRateHz)

    // Only points inside the drawn band are kept: AutoEq's CSVs run a little past 20 kHz, and a
    // line that stops at the axis looks like a measurement that stopped, not like a clip.
    val pairs = mutableListOf<Pair<Double, Double>>()
    if (measurement != null) {
        for (index in measurement.frequencies.indices) {
            val frequency = measurement.frequencies[index]
            val db = measurement.raw.getOrNull(index) ?: continue
            if (!frequency.isFinite() || !db.isFinite()) continue
            if (frequency < AUTO_EQ_PLOT_START_HZ || frequency > topHz) continue
            pairs += frequency to db
        }
        pairs.sortBy { it.first }
    }
    val measurementFrequencies = pairs.map { it.first }.toDoubleArray()
    val measurementDb = pairs.map { it.second }.toDoubleArray()

    val peak =
        (correction.toList() + measurementDb.toList())
            .filter { it.isFinite() }
            .maxOfOrNull { abs(it) }
            ?: 0.0
    // Round the frame to a whole 6 dB so the gridline labels stay readable while a slider moves.
    val dbLimit = max(6.0, ceil((peak + 1.0) / 6.0) * 6.0)

    return AutoEqPlot(
        frequencies = grid,
        correctionDb = correction,
        measurementFrequencies = measurementFrequencies,
        measurementDb = measurementDb,
        dbLimit = dbLimit,
        topHz = topHz,
    )
}

/**
 * Frequency response of an AutoEq correction, on the log-frequency axis the project's own charts
 * use. When [measurement] is the lab's raw curve it is drawn behind the correction for context.
 */
@Composable
internal fun AutoEqResponseChart(
    eq: ParametricEQ,
    modifier: Modifier = Modifier,
    measurement: AutoEqMeasurement? = null,
    sampleRateHz: Int = ParametricEqResponse.DEFAULT_PLOT_SAMPLE_RATE,
) {
    val correctionColor = MaterialTheme.colorScheme.primary
    val measurementColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelSizePx = with(LocalDensity.current) { 10.sp.toPx() }

    val plot = remember(eq, measurement, sampleRateHz) { buildAutoEqPlot(eq, measurement, sampleRateHz) }
    val labelPaint =
        remember(labelColor, labelSizePx) {
            Paint().apply {
                isAntiAlias = true
                textSize = labelSizePx
                color = labelColor.toArgb()
            }
        }

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Canvas(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp),
            ) {
                val width = size.width
                val height = size.height
                val midY = height / 2f
                val nyquist = plot.topHz
                val span = log10(nyquist / AUTO_EQ_PLOT_START_HZ)

                fun xOf(hz: Double): Float = (width * (log10(hz / AUTO_EQ_PLOT_START_HZ) / span)).toFloat()

                fun yOf(db: Double): Float = (midY - (db.toFloat() / plot.dbLimit.toFloat()) * midY).coerceIn(0f, height)

                // Frame: the 0 dB line the correction is measured against, plus the decade ticks.
                drawLine(
                    color = gridColor.copy(alpha = 0.7f),
                    start = Offset(0f, midY),
                    end = Offset(width, midY),
                    strokeWidth = 1.dp.toPx(),
                )
                for (decade in AUTO_EQ_DECADE_HZ) {
                    if (decade < AUTO_EQ_PLOT_START_HZ || decade > nyquist) continue
                    drawLine(
                        color = gridColor.copy(alpha = 0.35f),
                        start = Offset(xOf(decade), 0f),
                        end = Offset(xOf(decade), height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                if (plot.hasMeasurement) {
                    drawPolyline(
                        path = polyline(plot.measurementFrequencies.size) { i ->
                            Offset(xOf(plot.measurementFrequencies[i]), yOf(plot.measurementDb[i]))
                        },
                        color = measurementColor.copy(alpha = 0.55f),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }

                if (plot.hasCorrection) {
                    drawPolyline(
                        path = polyline(plot.frequencies.size) { i ->
                            Offset(xOf(plot.frequencies[i]), yOf(plot.correctionDb[i]))
                        },
                        color = correctionColor,
                        strokeWidth = 2.5.dp.toPx(),
                    )
                }

                drawIntoCanvas { canvas ->
                    for (decade in AUTO_EQ_DECADE_HZ) {
                        if (decade < AUTO_EQ_PLOT_START_HZ || decade > nyquist) continue
                        val label = if (decade >= 1000) "${(decade / 1000).toInt()}k" else decade.toInt().toString()
                        canvas.nativeCanvas.drawText(label, xOf(decade) - labelPaint.textSize / 2f, height - 2f, labelPaint)
                    }
                    canvas.nativeCanvas.drawText("+%.0f dB".format(plot.dbLimit), 2f, labelPaint.textSize + 2f, labelPaint)
                    canvas.nativeCanvas.drawText("-%.0f dB".format(plot.dbLimit), 2f, height - labelPaint.textSize - 8f, labelPaint)
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AutoEqChartLegend(
                color = correctionColor,
                label = stringResource(R.string.auto_eq_legend_correction),
            )
            if (measurement != null) {
                AutoEqChartLegend(
                    color = measurementColor.copy(alpha = 0.55f),
                    label = stringResource(R.string.auto_eq_legend_measurement),
                )
            }
        }
    }
}

@Composable
private fun AutoEqChartLegend(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            color = color,
            shape = CircleShape,
            modifier = Modifier.size(9.dp),
        ) {}
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val AUTO_EQ_PLOT_MAX_HZ = 20_000.0

private val AUTO_EQ_DECADE_HZ = doubleArrayOf(100.0, 1_000.0, 10_000.0)

/** Connects [count] points laid out by [point] into one unbroken line. */
private inline fun polyline(
    count: Int,
    point: (Int) -> Offset,
): Path {
    val path = Path()
    if (count <= 0) return path
    val first = point(0)
    path.moveTo(first.x, first.y)
    for (i in 1 until count) {
        val next = point(i)
        path.lineTo(next.x, next.y)
    }
    return path
}

private fun DrawScope.drawPolyline(
    path: Path,
    color: Color,
    strokeWidth: Float,
) {
    if (path.isEmpty) return
    drawPath(path, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
}
