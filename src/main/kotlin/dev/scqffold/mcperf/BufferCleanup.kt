package dev.scqffold.mcperf

/**
 * Spreads a cleanup that empties a queue every frame, so that a long queue does not hold up a single frame.
 *
 * Not thread-safe: use it from the client thread only.
 *
 * @param perFrame the most entries to take from the queue in one frame
 * @param onLargeCleanup called with the entries and frames it took to empty a queue of more than [perFrame] entries
 */
class BufferCleanup(private val perFrame: Int, private val onLargeCleanup: (entries: Int, frames: Int) -> Unit) {
    private var thisFrame = 0
    private var earlierFrames = 0
    private var frames = 1

    /** Takes the next entry using [poll]. Null ends the cleanup for this frame, as the queue is empty or [spread] is on. */
    fun <T : Any> next(spread: Boolean, poll: () -> T?): T? {
        if (spread && thisFrame >= perFrame) {
            earlierFrames += thisFrame
            thisFrame = 0
            frames++
            return null
        }
        val entry = poll()
        if (entry != null) {
            thisFrame++
            return entry
        }
        val entries = earlierFrames + thisFrame
        if (entries > perFrame) onLargeCleanup(entries, frames)
        thisFrame = 0
        earlierFrames = 0
        frames = 1
        return null
    }
}
