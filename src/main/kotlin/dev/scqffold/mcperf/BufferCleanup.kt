package dev.scqffold.mcperf

/**
 * Spreads a cleanup that empties a queue every frame, so that a long queue does not hold up a single frame.
 *
 * Not thread-safe: use it from the client thread only.
 *
 * @param perFrame the most entries to take from the queue in one frame
 * @param nanoTime the current time in nanoseconds
 * @param onLargeCleanup called when a queue of more than [perFrame] entries is empty
 */
class BufferCleanup(
    private val perFrame: Int,
    private val nanoTime: () -> Long = System::nanoTime,
    private val onLargeCleanup: OnLargeCleanup,
) {
    fun interface OnLargeCleanup {
        /** [longestNanos] is the most time that the cleanup took in one of the [frames]. */
        fun accept(entries: Int, frames: Int, longestNanos: Long)
    }

    private var thisFrame = 0
    private var frameStart = 0L
    private var entries = 0
    private var frames = 1
    private var longestNanos = 0L

    /** Takes the next entry using [poll]. Null ends the cleanup for this frame, as the queue is empty or [spread] is on. */
    fun <T : Any> next(spread: Boolean, poll: () -> T?): T? {
        if (thisFrame == 0) frameStart = nanoTime()
        if (spread && thisFrame >= perFrame) {
            endFrame()
            frames++
            return null
        }
        val entry = poll()
        if (entry != null) {
            thisFrame++
            return entry
        }
        endFrame()
        if (entries > perFrame) onLargeCleanup.accept(entries, frames, longestNanos)
        entries = 0
        frames = 1
        longestNanos = 0
        return null
    }

    private fun endFrame() {
        longestNanos = maxOf(longestNanos, nanoTime() - frameStart)
        entries += thisFrame
        thisFrame = 0
    }
}
