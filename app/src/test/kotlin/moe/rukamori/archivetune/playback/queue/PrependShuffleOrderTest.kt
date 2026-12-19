/*
 * Ariya (2026) | by Vicky
 * GPL-3.0 License | Contributors: see git history
 */

package moe.rukamori.archivetune.playback.queue

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrependShuffleOrderTest {
    private fun timeline(
        playOrder: List<Int>,
        windowCount: Int = playOrder.size,
    ): Timeline {
        val timeline = mockk<Timeline>()
        every { timeline.isEmpty } returns playOrder.isEmpty()
        every { timeline.windowCount } returns windowCount
        every { timeline.getFirstWindowIndex(true) } returns (playOrder.firstOrNull() ?: C.INDEX_UNSET)
        every { timeline.getNextWindowIndex(any(), Player.REPEAT_MODE_OFF, true) } answers {
            playOrder.getOrNull(playOrder.indexOf(firstArg<Int>()) + 1) ?: C.INDEX_UNSET
        }
        every { timeline.getNextWindowIndex(any(), Player.REPEAT_MODE_OFF, false) } answers {
            (firstArg<Int>() + 1).takeIf { it < windowCount } ?: C.INDEX_UNSET
        }
        return timeline
    }

    private fun playOrderOf(order: androidx.media3.exoplayer.source.ShuffleOrder): List<Int> {
        val result = mutableListOf<Int>()
        var index = order.firstIndex
        while (index != C.INDEX_UNSET) {
            result += index
            index = order.getNextIndex(index)
        }
        return result
    }

    @Test
    fun prependedSongsJoinTheUnplayedPoolAndOldIndicesShift() {
        val order =
            buildPrependShuffleOrder(
                timeline(listOf(2, 0, 3, 1)),
                prependedCount = 2,
                currentWindowIndex = 2,
                randomSeed = 42L,
            )!!

        val playOrder = playOrderOf(order)
        assertEquals(6, playOrder.size)
        assertEquals(setOf(0, 1, 2, 3, 4, 5), playOrder.toSet())
        assertEquals(4, playOrder.first())
        assertEquals(setOf(2, 5, 3, 0, 1), playOrder.drop(1).toSet())
    }

    @Test
    fun thePlayedPrefixIsKeptBeforeThePrependedSongs() {
        val order =
            buildPrependShuffleOrder(
                timeline(listOf(2, 0, 3, 1)),
                prependedCount = 2,
                currentWindowIndex = 3,
                randomSeed = 42L,
            )!!

        val playOrder = playOrderOf(order)
        assertEquals(listOf(4, 2, 5), playOrder.take(3))
        assertEquals(setOf(3, 0, 1), playOrder.drop(3).toSet())
        assertTrue(playOrder.size == 6)
    }

    @Test
    fun nothingToDoWhenNothingIsPrependedOrTheQueueIsEmpty() {
        assertNull(buildPrependShuffleOrder(timeline(listOf(0, 1)), prependedCount = 0))
        assertNull(buildPrependShuffleOrder(timeline(emptyList(), windowCount = 0), prependedCount = 3))
    }
}
