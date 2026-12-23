package dev.scqffold.mcperf

import java.lang.management.ManagementFactory

/** Reads how long the JVM has been paused for garbage collection. */
object GcPauses {
    // ZGC and Shenandoah also report whole "Cycles", which run alongside the game and don't stop it.
    private val collectors = ManagementFactory.getGarbageCollectorMXBeans()
        .filterNot { it.name.endsWith("Cycles") }

    fun totalMillis(): Long {
        var total = 0L
        for (collector in collectors) total += collector.collectionTime.coerceAtLeast(0)
        return total
    }
}
