package dev.scqffold.mcperf.log

import kotlin.test.Test
import kotlin.test.assertEquals

class StageTimesTest {
    private val times = StageTimes()

    private fun check(count: Int, worker: Long, wall: Long) {
        assertEquals(listOf(count.toLong(), worker, wall), listOf(times.count.toLong(), times.workerNanos(), times.wallNanos()))
    }

    @Test
    fun `starts at zero`() = check(count = 0, worker = 0, wall = 0)

    @Test
    fun `counts overlapping work once in the wall time`() {
        times.add(5, 20)
        times.add(0, 10)
        check(count = 2, worker = 25, wall = 20)
    }

    @Test
    fun `leaves gaps out of the wall time`() {
        times.add(-50, -40) // System.nanoTime() may be negative
        times.add(0, 10)
        times.add(10, 15)
        check(count = 3, worker = 25, wall = 25)
    }

    @Test
    fun `handles work inside other work`() {
        times.add(0, 100)
        times.add(10, 20)
        times.add(30, 110)
        check(count = 3, worker = 190, wall = 110)
    }
}
