package dev.scqffold.mcperf.log

import java.lang.management.BufferPoolMXBean
import java.lang.management.ManagementFactory
import java.lang.management.MemoryType

/** One reading of the game's memory use. All sizes are in bytes. */
class MemorySample private constructor(
    /** Java heap in use, including garbage that has not been collected yet. */
    val heapUsed: Long,
    /** Java heap still in use right after the last collection of each heap area. */
    val heapAfterGc: Long,
    /** Java heap reserved from the system. */
    val heapCommitted: Long,
    /** Off-heap memory held by Java's direct buffers. Excludes LWJGL's own allocations. */
    val directBuffers: Long,
    /** Memory reserved by the whole process, including native libraries and the driver. */
    val processCommitted: Long,
    /** Total allocated by all Java threads since the game started. */
    val allocated: Long,
    val gcCount: Long,
    val gcMillis: Long,
) {
    companion object {
        private val memory = ManagementFactory.getMemoryMXBean()
        private val heapPools = ManagementFactory.getMemoryPoolMXBeans().filter { it.type == MemoryType.HEAP }
        private val collectors = ManagementFactory.getGarbageCollectorMXBeans()
        private val directPool = ManagementFactory.getPlatformMXBeans(BufferPoolMXBean::class.java).find { it.name == "direct" }
        private val threads = ManagementFactory.getPlatformMXBean(com.sun.management.ThreadMXBean::class.java)
        private val system = ManagementFactory.getPlatformMXBean(com.sun.management.OperatingSystemMXBean::class.java)

        fun take(): MemorySample {
            val heap = memory.heapMemoryUsage
            return MemorySample(
                heapUsed = heap.used,
                heapAfterGc = heapPools.sumOf { it.collectionUsage?.used ?: 0L },
                heapCommitted = heap.committed,
                directBuffers = directPool?.memoryUsed ?: 0L,
                processCommitted = system.committedVirtualMemorySize,
                allocated = threads.totalThreadAllocatedBytes,
                gcCount = collectors.sumOf { it.collectionCount.coerceAtLeast(0L) },
                gcMillis = collectors.sumOf { it.collectionTime.coerceAtLeast(0L) },
            )
        }
    }
}
