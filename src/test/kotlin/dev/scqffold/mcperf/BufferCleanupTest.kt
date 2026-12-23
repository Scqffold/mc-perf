package dev.scqffold.mcperf

import kotlin.test.Test
import kotlin.test.assertEquals

class BufferCleanupTest {
    private val queue = ArrayDeque<Int>()
    private val large = mutableListOf<Pair<Int, Int>>()
    private val longest = mutableListOf<Long>()
    private var now = 0L
    private val cleanup = BufferCleanup(perFrame = 10, nanoTime = { now }) { entries, frames, longestNanos ->
        large += entries to frames
        longest += longestNanos
    }

    private fun add(count: Int) = repeat(count) { queue += it }

    /** Returns how many entries were cleaned up in the frame. */
    private fun frame(spread: Boolean = true): Int {
        var count = 0
        while (cleanup.next(spread) { queue.removeFirstOrNull() } != null) count++
        return count
    }

    @Test
    fun `spreads a long queue over several frames`() {
        add(25)
        assertEquals(listOf(10, 10, 5, 0), List(4) { frame() })
        assertEquals(listOf(25 to 3), large)
    }

    @Test
    fun `handles small queues at once without reporting them`() {
        repeat(3) {
            add(9)
            assertEquals(9, frame())
        }
        assertEquals(emptyList(), large)
    }

    @Test
    fun `empties the queue in one frame when not spreading`() {
        add(25)
        assertEquals(25, frame(spread = false))
        assertEquals(listOf(25 to 1), large)
    }

    @Test
    fun `can stop spreading halfway`() {
        add(25)
        assertEquals(10, frame())
        assertEquals(15, frame(spread = false))
        assertEquals(listOf(25 to 2), large)
    }

    @Test
    fun `reports the longest frame of each cleanup`() {
        fun timedFrame(nanosPerEntry: Long) {
            while (cleanup.next(spread = true) { queue.removeFirstOrNull() } != null) now += nanosPerEntry
            now += 1_000
        }
        add(25)
        listOf(1L, 3L, 2L).forEach(::timedFrame)
        add(15)
        listOf(1L, 1L).forEach(::timedFrame)
        assertEquals(listOf(30L, 10L), longest)
    }
}
