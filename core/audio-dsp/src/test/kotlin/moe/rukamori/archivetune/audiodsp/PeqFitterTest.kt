/*
 * Ariya (2026) | Ported from LastWave-Native (GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.audiodsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeqFitterTest {

    @Test
    fun `fit reproduces simple target curve with low rms error`() {
        val grid = PeqFitter.LOG_GRID
        val desired = DoubleArray(grid.size) { i ->
            PeqFitter.bassShelfDb(3.5, grid[i]) + PeqFitter.tiltDb(-0.6, grid[i])
        }

        val fitted = PeqFitter.fit(desired, grid)
        val rms = PeqFitter.rmsError(fitted, desired, grid)

        assertEquals(10, fitted.bands.size)
        assertTrue("Expected low fit RMS error, got $rms dB", rms < 0.5)
        assertTrue("Preamp should be <= 0 when boosting, got ${fitted.preamp}", fitted.preamp <= 0.0)
    }

    @Test
    fun `fit handles flat curve cleanly`() {
        val grid = PeqFitter.LOG_GRID
        val flat = DoubleArray(grid.size) { 0.0 }

        val fitted = PeqFitter.fit(flat, grid)
        val rms = PeqFitter.rmsError(fitted, flat, grid)

        assertEquals(10, fitted.bands.size)
        assertTrue("Expected near-zero RMS on flat target, got $rms", rms < 0.05)
    }
}
