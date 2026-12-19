/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.audiodsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Fits a [ParametricEQ] to a desired target frequency-response curve using AutoEq's default
 * 10-band layout: a fixed 105 Hz / Q 0.7 low shelf, eight peaking filters (20 Hz - 10 kHz),
 * and a high shelf (5 - 12 kHz, Q 0.4 - 0.7).
 *
 * Uses damped Levenberg-Marquardt optimization over log-frequency / log-Q / gain parameters
 * with greedy residual initialization, pure JVM (no Android dependencies).
 */
object PeqFitter {
    private const val PEAKS = 8
    private const val MIN_PK_FC = 20.0
    private const val MAX_PK_FC = 10_000.0
    private const val MIN_Q = 0.18248
    private const val MAX_Q = 6.0
    private const val MAX_GAIN = 20.0
    private const val SHELF_FC = 105.0
    private const val SHELF_Q = 0.7
    private const val HS_MIN_FC = 5_000.0
    private const val HS_MAX_FC = 12_000.0
    private const val HS_MIN_Q = 0.4
    private const val HS_MAX_Q = 0.7

    /** 1/12-octave grid from 20 Hz to 20.48 kHz (121 points). */
    val LOG_GRID: DoubleArray = DoubleArray(121) { 20.0 * 2.0.pow(it / 12.0) }

    /**
     * Fits a 10-band parametric EQ to [desiredDb] (evaluated on [grid]) and sets AutoEq-style
     * negative preamp equal to the maximum positive boost on [grid].
     */
    fun fit(
        desiredDb: DoubleArray,
        grid: DoubleArray = LOG_GRID,
        iterations: Int = 80,
    ): ParametricEQ {
        require(desiredDb.size == grid.size) { "curve/grid size mismatch" }
        val weights = DoubleArray(grid.size) { i ->
            when {
                grid[i] > 16_000.0 -> 0.0
                grid[i] > MAX_PK_FC -> 0.35
                else -> 1.0
            }
        }
        var params = initialGuess(desiredDb, grid)
        var lambda = 1e-2
        var error = cost(params, desiredDb, grid, weights)
        repeat(iterations) {
            val residual = residuals(params, desiredDb, grid, weights)
            val jac = jacobian(params, desiredDb, grid, weights, residual)
            val n = params.size
            val jtj = Array(n) { DoubleArray(n) }
            val jtr = DoubleArray(n)
            for (k in grid.indices) {
                for (a in 0 until n) {
                    val ja = jac[k][a]
                    if (ja == 0.0) continue
                    jtr[a] += ja * residual[k]
                    for (b in 0 until n) jtj[a][b] += ja * jac[k][b]
                }
            }
            var improved = false
            var attempts = 0
            while (!improved && attempts < 6) {
                val system = Array(n) { a ->
                    DoubleArray(n) { b ->
                        jtj[a][b] + if (a == b) lambda * (jtj[a][a] + 1e-6) else 0.0
                    }
                }
                val step = solve(system, DoubleArray(n) { -jtr[it] }) ?: break
                val candidate = clampParams(DoubleArray(n) { params[it] + step[it] })
                val candidateError = cost(candidate, desiredDb, grid, weights)
                if (candidateError < error) {
                    params = candidate
                    error = candidateError
                    lambda = (lambda * 0.4).coerceAtLeast(1e-7)
                    improved = true
                } else {
                    lambda = (lambda * 4.0).coerceAtMost(1e6)
                }
                attempts++
            }
            if (!improved) return@repeat
        }
        val bands = toBands(params)
        val eqWithoutPreamp = ParametricEQ(preamp = 0.0, bands = bands)
        return ParametricEQ(
            preamp = autoPreampDb(eqWithoutPreamp, grid),
            bands = bands,
        )
    }

    /** Root-mean-square error (dB, <= 10 kHz) between [eq] and [desiredDb]. */
    fun rmsError(
        eq: ParametricEQ,
        desiredDb: DoubleArray,
        grid: DoubleArray = LOG_GRID,
    ): Double {
        var sum = 0.0
        var count = 0
        for (i in grid.indices) {
            if (grid[i] > MAX_PK_FC) continue
            val d = ParametricEqResponse.bandsDb(eq, grid[i]) - desiredDb[i]
            sum += d * d
            count++
        }
        return sqrt(sum / count.coerceAtLeast(1))
    }

    /** Low-shelf bass adjustment at 105 Hz, Q 0.7. */
    fun bassShelfDb(gainDb: Double, frequencyHz: Double): Double =
        ParametricEqResponse.bandDb(
            ParametricEQBand(frequency = SHELF_FC, gain = gainDb, q = SHELF_Q, filterType = FilterType.LSC),
            frequencyHz,
        )

    /** Spectral tilt around 1 kHz in dB/octave. */
    fun tiltDb(dbPerOctave: Double, frequencyHz: Double): Double =
        dbPerOctave * ln(frequencyHz / 1000.0) / ln(2.0)

    fun autoPreampDb(eq: ParametricEQ, grid: DoubleArray = LOG_GRID): Double {
        val peakBoost = grid.maxOfOrNull { f -> ParametricEqResponse.bandsDb(eq, f) } ?: 0.0
        return round1((-peakBoost).coerceIn(-24.0, 0.0))
    }

    private fun toBands(p: DoubleArray): List<ParametricEQBand> = buildList {
        add(ParametricEQBand(frequency = SHELF_FC, gain = round1(p[0]), q = SHELF_Q, filterType = FilterType.LSC))
        for (i in 0 until PEAKS) {
            val base = 4 + i * 3
            add(
                ParametricEQBand(
                    frequency = roundFc(exp(p[base])),
                    gain = round1(p[base + 2]),
                    q = round2(exp(p[base + 1])),
                    filterType = FilterType.PK,
                ),
            )
        }
        add(
            ParametricEQBand(
                frequency = roundFc(exp(p[1])),
                gain = round1(p[3]),
                q = round2(exp(p[2])),
                filterType = FilterType.HSC,
            ),
        )
    }

    private fun responseAt(p: DoubleArray, f: Double): Double {
        var total = ParametricEqResponse.bandDb(
            ParametricEQBand(frequency = SHELF_FC, gain = p[0], q = SHELF_Q, filterType = FilterType.LSC),
            f,
        )
        total += ParametricEqResponse.bandDb(
            ParametricEQBand(frequency = exp(p[1]), gain = p[3], q = exp(p[2]), filterType = FilterType.HSC),
            f,
        )
        for (i in 0 until PEAKS) {
            val base = 4 + i * 3
            total += ParametricEqResponse.bandDb(
                ParametricEQBand(
                    frequency = exp(p[base]),
                    gain = p[base + 2],
                    q = exp(p[base + 1]),
                    filterType = FilterType.PK,
                ),
                f,
            )
        }
        return total
    }

    private fun residuals(p: DoubleArray, desired: DoubleArray, grid: DoubleArray, w: DoubleArray): DoubleArray =
        DoubleArray(grid.size) { i -> if (w[i] == 0.0) 0.0 else (responseAt(p, grid[i]) - desired[i]) * w[i] }

    private fun cost(p: DoubleArray, desired: DoubleArray, grid: DoubleArray, w: DoubleArray): Double =
        residuals(p, desired, grid, w).sumOf { it * it }

    private fun jacobian(
        p: DoubleArray,
        desired: DoubleArray,
        grid: DoubleArray,
        w: DoubleArray,
        base: DoubleArray,
    ): Array<DoubleArray> {
        val n = p.size
        val j = Array(grid.size) { DoubleArray(n) }
        for (a in 0 until n) {
            val h = if (isGain(a)) 1e-3 else 1e-4
            val shifted = p.copyOf()
            shifted[a] += h
            val r = residuals(shifted, desired, grid, w)
            for (k in grid.indices) j[k][a] = (r[k] - base[k]) / h
        }
        return j
    }

    private fun isGain(index: Int): Boolean = index == 0 || index == 3 || (index >= 4 && (index - 4) % 3 == 2)

    private fun clampParams(p: DoubleArray): DoubleArray {
        val out = p.copyOf()
        out[0] = out[0].coerceIn(-MAX_GAIN, MAX_GAIN)
        out[1] = out[1].coerceIn(ln(HS_MIN_FC), ln(HS_MAX_FC))
        out[2] = out[2].coerceIn(ln(HS_MIN_Q), ln(HS_MAX_Q))
        out[3] = out[3].coerceIn(-MAX_GAIN, MAX_GAIN)
        for (i in 0 until PEAKS) {
            val b = 4 + i * 3
            out[b] = out[b].coerceIn(ln(MIN_PK_FC), ln(MAX_PK_FC))
            out[b + 1] = out[b + 1].coerceIn(ln(MIN_Q), ln(MAX_Q))
            out[b + 2] = out[b + 2].coerceIn(-MAX_GAIN, MAX_GAIN)
        }
        return out
    }

    private fun initialGuess(desired: DoubleArray, grid: DoubleArray): DoubleArray {
        val p = DoubleArray(4 + PEAKS * 3)
        val lowIdx = grid.indices.filter { grid[it] <= 60.0 }
        p[0] = (lowIdx.map { desired[it] }.average().takeIf { it.isFinite() } ?: 0.0).coerceIn(-12.0, 12.0)
        p[1] = ln(10_000.0)
        p[2] = ln(0.7)
        val highIdx = grid.indices.filter { grid[it] in 11_000.0..16_000.0 }
        p[3] = (highIdx.map { desired[it] }.average().takeIf { it.isFinite() } ?: 0.0).coerceIn(-12.0, 12.0)
        val current = DoubleArray(grid.size) { i -> responseAt(p, grid[i]) }
        for (i in 0 until PEAKS) {
            var bestIndex = -1
            var bestValue = 0.0
            for (k in grid.indices) {
                if (grid[k] < MIN_PK_FC || grid[k] > MAX_PK_FC) continue
                val r = desired[k] - current[k]
                if (abs(r) > abs(bestValue)) {
                    bestValue = r
                    bestIndex = k
                }
            }
            val b = 4 + i * 3
            if (bestIndex < 0 || abs(bestValue) < 0.05) {
                p[b] = ln(1000.0 * (i + 1))
                p[b + 1] = ln(1.0)
                p[b + 2] = 0.0
                continue
            }
            p[b] = ln(grid[bestIndex])
            p[b + 1] = ln(1.4)
            p[b + 2] = bestValue.coerceIn(-MAX_GAIN, MAX_GAIN)
            val added = ParametricEQBand(frequency = grid[bestIndex], gain = p[b + 2], q = 1.4, filterType = FilterType.PK)
            for (k in grid.indices) current[k] += ParametricEqResponse.bandDb(added, grid[k])
        }
        return clampParams(p)
    }

    /** Gaussian elimination with partial pivoting; null when singular. */
    private fun solve(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { a[it].copyOf() }
        val v = b.copyOf()
        for (col in 0 until n) {
            var pivot = col
            for (row in col + 1 until n) if (abs(m[row][col]) > abs(m[pivot][col])) pivot = row
            if (abs(m[pivot][col]) < 1e-12) return null
            if (pivot != col) {
                val t = m[pivot]
                m[pivot] = m[col]
                m[col] = t
                val tv = v[pivot]
                v[pivot] = v[col]
                v[col] = tv
            }
            for (row in col + 1 until n) {
                val factor = m[row][col] / m[col][col]
                if (factor == 0.0) continue
                for (k in col until n) m[row][k] -= factor * m[col][k]
                v[row] -= factor * v[col]
            }
        }
        val x = DoubleArray(n)
        for (row in n - 1 downTo 0) {
            var sum = v[row]
            for (k in row + 1 until n) sum -= m[row][k] * x[k]
            x[row] = sum / m[row][row]
        }
        return x
    }

    private fun roundTo(value: Double, step: Double): Double = floor(value / step + 0.5) * step
    private fun round1(v: Double) = roundTo(v, 0.1)
    private fun round2(v: Double) = roundTo(v, 0.01)
    private fun roundFc(v: Double) = roundTo(v, 1.0)
}
