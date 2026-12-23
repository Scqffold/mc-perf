package dev.scqffold.mcperf.log

import it.unimi.dsi.fastutil.longs.LongArrayList

/** Collects frame times in nanoseconds. */
class FrameStats {
    private val frames = LongArrayList()

    val count: Int get() = frames.size

    fun add(nanos: Long) {
        frames.add(nanos)
    }

    fun clear() = frames.clear()

    fun summarize(): Summary {
        if (frames.isEmpty) return Summary(0.0, 0.0, 0.0, 0.0)
        val sorted = frames.toLongArray().apply { sort() }
        return Summary(
            averageFps = fps(sorted, sorted.size),
            low1Fps = fps(sorted, sorted.size / 100),
            low01Fps = fps(sorted, sorted.size / 1000),
            worstMillis = sorted.last() / 1e6,
        )
    }

    /** Average FPS over the [slowest] slowest frames, using at least one frame. */
    private fun fps(sorted: LongArray, slowest: Int): Double {
        val used = slowest.coerceAtLeast(1)
        var total = 0L
        for (i in sorted.size - used until sorted.size) total += sorted[i]
        return used * 1e9 / total
    }

    /** [low1Fps] and [low01Fps] are the average FPS of the slowest 1% and 0.1% of frames. */
    class Summary(val averageFps: Double, val low1Fps: Double, val low01Fps: Double, val worstMillis: Double)
}
