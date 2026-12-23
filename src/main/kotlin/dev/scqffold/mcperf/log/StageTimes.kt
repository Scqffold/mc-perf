package dev.scqffold.mcperf.log

import java.util.concurrent.ConcurrentLinkedQueue

/** Collects how long the pieces of one kind of work took, on any number of threads. */
internal class StageTimes {
    private class Span(val start: Long, val end: Long)

    private val spans = ConcurrentLinkedQueue<Span>()

    val count: Int get() = spans.size

    fun add(startNanos: Long, endNanos: Long) {
        spans.add(Span(startNanos, endNanos))
    }

    /** The time of all pieces added up, as if one thread had done them one after another. */
    fun workerNanos(): Long = spans.sumOf { it.end - it.start }

    /** The time during which at least one thread was busy with a piece. */
    fun wallNanos(): Long {
        var total = 0L
        var coveredUntil = Long.MIN_VALUE
        for (span in spans.sortedBy { it.start }) {
            val start = maxOf(span.start, coveredUntil)
            if (span.end > start) {
                total += span.end - start
                coveredUntil = span.end
            }
        }
        return total
    }
}
