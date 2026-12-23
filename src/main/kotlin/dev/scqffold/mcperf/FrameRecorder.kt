package dev.scqffold.mcperf

/** A frame that took far longer than the ones around it. Times are in nanoseconds unless noted. */
data class Spike(
    val endedAtNanos: Long,
    val durationNanos: Long,
    val baselineNanos: Long,
    /** Garbage collection pause time during the frame, at the JVM's millisecond resolution. */
    val gcMillis: Long,
    val phaseNanos: Map<Phase, Long>,
)

data class FrameSummary(
    val frames: Int,
    val medianNanos: Long,
    val p99Nanos: Long,
    val worstNanos: Long,
    val spikes: Int,
    val spikesWithGc: Int,
    /** Time spent in each phase, added up over all spikes. */
    val spikePhaseNanos: Map<Phase, Long>,
)

/**
 * Keeps the most recent frame times and flags spikes among them.
 *
 * A frame runs from one [onFrameStart] to the next, so it includes any wait for vsync or the FPS limit.
 * Not thread-safe: use it from the client thread only.
 *
 * @param gcPauseMillis total garbage collection pause time so far, in milliseconds
 */
class FrameRecorder(
    private val gcPauseMillis: () -> Long,
    private val capacity: Int = 10_000,
    private val maxSpikes: Int = 100,
) {
    private val durations = LongArray(capacity)
    private var next = 0
    private var size = 0

    private var running = false
    private var lastStart = 0L
    private var lastGcMillis = 0L

    private val phaseNanos = LongArray(Phase.entries.size)
    private var phase = Phase.OTHER
    private var phaseStart = 0L

    // The baseline is the median of a short window, so it follows gradual changes in frame rate.
    private val window = LongArray(BASELINE_WINDOW)
    private var windowFrames = 0
    private var baseline = 0L

    private val spikes = ArrayDeque<Spike>()
    private var totalSpikes = 0
    private var totalSpikesWithGc = 0
    private val totalSpikePhaseNanos = LongArray(Phase.entries.size)

    /** Ends the current frame and starts the next. Returns the ended frame's spike, if it was one. */
    fun onFrameStart(nowNanos: Long): Spike? {
        val gcMillis = gcPauseMillis()
        val duration = nowNanos - lastStart
        val frameGcMillis = gcMillis - lastGcMillis
        val wasRunning = running
        enterPhase(Phase.OTHER, nowNanos)

        running = true
        lastStart = nowNanos
        lastGcMillis = gcMillis
        if (!wasRunning) {
            phaseNanos.fill(0)
            return null
        }

        durations[next] = duration
        next = (next + 1) % capacity
        if (size < capacity) size++

        val spike = if (isSpike(duration)) Spike(nowNanos, duration, baseline, frameGcMillis, byPhase(phaseNanos)) else null
        updateBaseline(duration)
        if (spike != null) {
            totalSpikes++
            if (spike.gcMillis > 0) totalSpikesWithGc++
            for (i in phaseNanos.indices) totalSpikePhaseNanos[i] += phaseNanos[i]
            if (spikes.size == maxSpikes) spikes.removeFirst()
            spikes.addLast(spike)
        }
        phaseNanos.fill(0)
        return spike
    }

    /** Counts time from now on towards [next], and returns the phase that was active until now. */
    fun enterPhase(next: Phase, nowNanos: Long): Phase {
        val previous = phase
        phaseNanos[previous.ordinal] += nowNanos - phaseStart
        phase = next
        phaseStart = nowNanos
        return previous
    }

    /** Drops the current frame and relearns the baseline. Call while frames are not worth measuring. */
    fun interrupt() {
        running = false
        windowFrames = 0
        baseline = 0
    }

    fun reset() {
        interrupt()
        next = 0
        size = 0
        spikes.clear()
        totalSpikes = 0
        totalSpikesWithGc = 0
        totalSpikePhaseNanos.fill(0)
    }

    /** Newest first. */
    fun recentSpikes(limit: Int): List<Spike> = spikes.asReversed().take(limit)

    /** Null until a frame has been recorded. Spike counts cover everything since the last [reset]. */
    fun summary(): FrameSummary? {
        if (size == 0) return null
        val sorted = durations.copyOf(size).apply { sort() }
        return FrameSummary(
            frames = size,
            medianNanos = sorted[size / 2],
            p99Nanos = sorted[(size * 99L / 100).toInt()],
            worstNanos = sorted.last(),
            spikes = totalSpikes,
            spikesWithGc = totalSpikesWithGc,
            spikePhaseNanos = byPhase(totalSpikePhaseNanos),
        )
    }

    private fun byPhase(nanos: LongArray): Map<Phase, Long> = Phase.entries.associateWith { nanos[it.ordinal] }

    private fun isSpike(duration: Long): Boolean =
        baseline > 0 && duration >= baseline * SPIKE_RATIO && duration - baseline >= SPIKE_MIN_EXCESS_NANOS

    private fun updateBaseline(duration: Long) {
        window[windowFrames % BASELINE_WINDOW] = duration
        windowFrames++
        if (windowFrames >= BASELINE_WARMUP && windowFrames % BASELINE_INTERVAL == 0) {
            val count = minOf(windowFrames, BASELINE_WINDOW)
            baseline = window.copyOf(count).apply { sort() }[count / 2]
        }
    }

    private companion object {
        const val BASELINE_WINDOW = 128
        const val BASELINE_WARMUP = 64
        const val BASELINE_INTERVAL = 32
        const val SPIKE_RATIO = 2
        const val SPIKE_MIN_EXCESS_NANOS = 8_000_000L
    }
}
