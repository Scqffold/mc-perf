package dev.scqffold.mcperf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FrameRecorderTest {
    private var now = -5_000_000_000L // System.nanoTime() may be negative
    private var gcMillis = 0L
    private val recorder = FrameRecorder({ gcMillis }, capacity = 200, maxSpikes = 3)

    private fun frame(millis: Long): Spike? {
        now += millis * 1_000_000
        return recorder.onFrameStart(now)
    }

    private fun warmUp(millis: Long = 10) {
        recorder.onFrameStart(now)
        repeat(100) { assertNull(frame(millis)) }
    }

    @Test
    fun `no summary before the first complete frame`() {
        recorder.onFrameStart(now)
        assertNull(recorder.summary())
    }

    @Test
    fun `summarizes frame times`() {
        recorder.onFrameStart(now)
        for (millis in 1L..100L) frame(millis)
        val summary = assertNotNull(recorder.summary())
        assertEquals(100, summary.frames)
        assertEquals(51_000_000, summary.medianNanos)
        assertEquals(100_000_000, summary.p99Nanos)
        assertEquals(100_000_000, summary.worstNanos)
    }

    @Test
    fun `old frames fall out of the buffer`() {
        recorder.onFrameStart(now)
        frame(500)
        repeat(200) { frame(10) }
        val summary = assertNotNull(recorder.summary())
        assertEquals(200, summary.frames)
        assertEquals(10_000_000, summary.worstNanos)
    }

    @Test
    fun `flags a spike and the garbage collection inside it`() {
        warmUp()
        gcMillis += 22
        val spike = assertNotNull(frame(74))
        assertEquals(74_000_000, spike.durationNanos)
        assertEquals(10_000_000, spike.baselineNanos)
        assertEquals(22, spike.gcMillis)
        assertEquals(0, assertNotNull(frame(50)).gcMillis)

        val summary = assertNotNull(recorder.summary())
        assertEquals(2, summary.spikes)
        assertEquals(1, summary.spikesWithGc)
    }

    @Test
    fun `ignores slow frames that are not far off the baseline`() {
        warmUp(10)
        assertNull(frame(19)) // under twice the baseline
        recorder.reset()
        warmUp(2)
        assertNull(frame(9)) // over twice the baseline, but only 7 ms longer
    }

    @Test
    fun `a lasting slowdown becomes the new baseline`() {
        warmUp(10)
        repeat(128) { frame(40) }
        assertNull(frame(40))
    }

    @Test
    fun `an interruption is not recorded as a frame`() {
        warmUp()
        recorder.interrupt()
        gcMillis += 50
        assertNull(frame(60_000))
        assertNull(frame(10))
        val summary = assertNotNull(recorder.summary())
        assertEquals(101, summary.frames)
        assertEquals(10_000_000, summary.worstNanos)
    }

    @Test
    fun `keeps only the newest spikes but counts them all`() {
        warmUp()
        for (millis in listOf(50L, 60L, 70L, 80L)) frame(millis)
        assertEquals(listOf(80L, 70L, 60L), recorder.recentSpikes(10).map { it.durationNanos / 1_000_000 })
        assertEquals(4, assertNotNull(recorder.summary()).spikes)
    }

    @Test
    fun `splits a spike into phases that add up to the whole frame`() {
        warmUp()
        val start = now
        recorder.enterPhase(Phase.PREPARE, start + 1_000_000)
        val outer = recorder.enterPhase(Phase.CHUNKS, start + 3_000_000)
        recorder.enterPhase(outer, start + 33_000_000)
        recorder.enterPhase(Phase.RENDER, start + 36_000_000)
        val spike = assertNotNull(frame(40))
        val expected = mapOf(Phase.OTHER to 1L, Phase.PREPARE to 5L, Phase.CHUNKS to 30L, Phase.RENDER to 4L)
        assertEquals(expected, spike.phaseNanos.filterValues { it > 0 }.mapValues { it.value / 1_000_000 })
        assertEquals(spike.durationNanos, spike.phaseNanos.values.sum())
        assertEquals(spike.phaseNanos, assertNotNull(recorder.summary()).spikePhaseNanos)

        // Nothing carries over into the next frame.
        assertEquals(50_000_000, assertNotNull(frame(50)).phaseNanos[Phase.OTHER])
    }

    @Test
    fun `report describes spikes`() {
        warmUp()
        gcMillis += 22
        recorder.enterPhase(Phase.CHUNKS, now + 14_000_000)
        recorder.enterPhase(Phase.FPS_LIMIT, now + 70_000_000)
        frame(74)
        assertEquals(
            listOf(
                "MC Perf: last 101 frames",
                "Median 10.0 ms, 99% under 10.0 ms, worst 74.0 ms",
                "Spikes since reset: 1 (1 with GC)",
                "Time in spikes: chunks 80%, other 20%",
                "  3s ago: 74.0 ms (usually 10.0 ms, GC paused 22 ms): chunks 56.0, other 14.0, FPS limit 4.0",
            ),
            McPerfCommand.report(recorder, now + 3_000_000_000),
        )
    }

    @Test
    fun `describes the steps inside a phase and counts them towards it`() {
        warmUp()
        val start = now
        recorder.enterPhase(Phase.CHUNKS, start)
        val chunks = recorder.enterPhase(Phase.CHUNK_UPLOAD, start + 2_000_000)
        val upload = recorder.enterPhase(Phase.CHUNK_BUFFER_MOVE, start + 5_000_000)
        recorder.enterPhase(upload, start + 45_000_000)
        recorder.enterPhase(chunks, start + 46_000_000)
        recorder.enterPhase(Phase.RENDER, start + 46_500_000)
        val spike = assertNotNull(frame(50))
        assertEquals(
            "50.0 ms (usually 10.0 ms): chunks 46.5 [buffer move 40.0, upload 4.0], render 3.5",
            McPerfCommand.describe(spike),
        )
        assertEquals("Time in spikes: chunks 93%, render 7%", McPerfCommand.report(recorder, now)[3])
    }
}
