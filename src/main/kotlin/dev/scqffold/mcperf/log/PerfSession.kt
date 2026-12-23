package dev.scqffold.mcperf.log

import java.io.BufferedWriter
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What two runs must have in common before their numbers can be compared. */
class Setup(val modVersion: String, val modCount: Int, val backend: String, val vsync: Boolean, val renderDistance: Int)

/**
 * One logging run. Writes a row per second to its own CSV file, and one row for the whole run to
 * `summary.csv`, so that runs can be compared side by side.
 */
class PerfSession(
    private val directory: Path,
    private val label: String,
    private val seconds: Int?,
    private val logFps: Boolean,
    private val logMemory: Boolean,
    private val setup: Setup,
) {
    private val started = LocalDateTime.now()
    private val file: Path = directory.resolve("${started.format(FILE_TIME)}-$label.csv")
    private val writer: BufferedWriter

    private val startNanos = System.nanoTime()
    private var lastFrame = startNanos
    private var lastRow = startNanos

    private val rowFrames = FrameStats()
    private val allFrames = FrameStats()
    private var lowestLimit = Int.MAX_VALUE
    private var throttledFrames = 0

    private val firstMemory = if (logMemory) MemorySample.take() else null
    private var lastMemory = firstMemory
    private var memorySamples = 0
    private var heapUsedTotal = 0L
    private var peakHeapUsed = 0L
    private var peakProcess = 0L

    init {
        Files.createDirectories(directory)
        writer = Files.newBufferedWriter(file, StandardOpenOption.CREATE_NEW)
        writeRow(writer, buildList {
            addAll(listOf("seconds"))
            addAll(if (this@PerfSession.logFps) FPS_COLUMNS else emptyList())
            addAll(if (this@PerfSession.logMemory) MEMORY_COLUMNS else emptyList())
        })
    }

    /**
     * Records a frame. [throttled] means Minecraft lowered the limit by itself, for example because
     * the player was idle. Returns true once the requested time is over.
     */
    fun endFrame(now: Long, framerateLimit: Int, throttled: Boolean): Boolean {
        if (logFps) {
            rowFrames.add(now - lastFrame)
            allFrames.add(now - lastFrame)
            lowestLimit = minOf(lowestLimit, framerateLimit)
            if (throttled) throttledFrames++
        }
        lastFrame = now
        if (now - lastRow >= ROW_NANOS) {
            writeSecond(now, framerateLimit)
            lastRow = now
        }
        return seconds != null && now - startNanos >= seconds * 1_000_000_000L
    }

    private fun writeSecond(now: Long, framerateLimit: Int) {
        val row = mutableListOf(decimal((now - startNanos) / 1e9))
        if (logFps) {
            val stats = rowFrames.summarize()
            row += listOf(decimal(stats.averageFps), decimal(stats.low1Fps), decimal(stats.worstMillis), framerateLimit.toString())
            rowFrames.clear()
        }
        lastMemory?.let { before ->
            val sample = MemorySample.take()
            memorySamples++
            heapUsedTotal += sample.heapUsed
            peakHeapUsed = maxOf(peakHeapUsed, sample.heapUsed)
            peakProcess = maxOf(peakProcess, sample.processCommitted)
            row += listOf(
                megabytes(sample.heapUsed),
                megabytes(sample.heapAfterGc),
                megabytes(sample.heapCommitted),
                megabytes(sample.directBuffers),
                megabytes(sample.processCommitted),
                megabytesPerSecond(sample.allocated - before.allocated, now - lastRow),
                (sample.gcCount - before.gcCount).toString(),
                (sample.gcMillis - before.gcMillis).toString(),
            )
            lastMemory = sample
        }
        writeRow(writer, row)
        writer.flush()
    }

    /** Closes the file, adds the run to the summary and returns lines to show to the player. */
    fun finish(): List<String> {
        writer.close()
        val duration = lastFrame - startNanos
        val lines = mutableListOf(String.format(Locale.ROOT, "Logged '%s' for %.0f s to %s", label, duration / 1e9, file))
        val row = mutableListOf(
            started.format(ROW_TIME), label, decimal(duration / 1e9), setup.modVersion, setup.modCount.toString(),
            setup.backend, setup.vsync.toString(), setup.renderDistance.toString(),
        )

        if (logFps && allFrames.count > 0) {
            val stats = allFrames.summarize()
            row += listOf(
                decimal(stats.averageFps), decimal(stats.low1Fps), decimal(stats.low01Fps), decimal(stats.worstMillis),
                lowestLimit.toString(), throttledFrames.toString(),
            )
            lines += "FPS: ${decimal(stats.averageFps)} average, ${decimal(stats.low1Fps)} 1% low, " +
                "${decimal(stats.low01Fps)} 0.1% low, worst frame ${decimal(stats.worstMillis)} ms"
            if (throttledFrames > 0) {
                lines += "Warning: Minecraft limited itself to as low as $lowestLimit FPS (idle, menu or minimized). Do not compare this run"
            }
        } else {
            row += List(FPS_SUMMARY_COLUMNS.size) { "" }
        }

        val first = firstMemory
        val last = lastMemory
        if (first != null && last != null && memorySamples > 0) {
            val allocationRate = megabytesPerSecond(last.allocated - first.allocated, lastRow - startNanos)
            val averageHeap = megabytes(heapUsedTotal / memorySamples)
            row += listOf(
                averageHeap, megabytes(peakHeapUsed), megabytes(last.heapAfterGc), megabytes(last.directBuffers), megabytes(peakProcess),
                allocationRate, (last.gcCount - first.gcCount).toString(), (last.gcMillis - first.gcMillis).toString(),
            )
            lines += "Memory: heap $averageHeap MB average, ${megabytes(last.heapAfterGc)} MB after GC, " +
                "process peak ${megabytes(peakProcess)} MB, allocating $allocationRate MB/s"
        } else {
            row += List(MEMORY_SUMMARY_COLUMNS.size) { "" }
        }

        val summary = directory.resolve("summary.csv")
        val isNew = Files.notExists(summary)
        Files.newBufferedWriter(summary, StandardOpenOption.CREATE, StandardOpenOption.APPEND).use {
            if (isNew) writeRow(it, buildList {
                addAll(SETUP_COLUMNS)
                addAll(FPS_SUMMARY_COLUMNS)
                addAll(MEMORY_SUMMARY_COLUMNS)
            })
            writeRow(it, row)
        }
        return lines
    }

    fun closeQuietly() {
        try {
            writer.close()
        } catch (_: IOException) {
            // The error that ended the run is already being reported.
        }
    }

    private fun writeRow(target: BufferedWriter, values: List<String>) {
        target.write(values.joinToString(","))
        target.newLine()
    }

    private fun decimal(value: Double): String = String.format(Locale.ROOT, "%.1f", value)

    private fun megabytes(bytes: Long): String = (bytes / BYTES_PER_MB).toString()

    private fun megabytesPerSecond(bytes: Long, nanos: Long): String = decimal(bytes.toDouble() / BYTES_PER_MB / (nanos / 1e9))

    private companion object {
        const val ROW_NANOS = 1_000_000_000L
        const val BYTES_PER_MB = 1024L * 1024L

        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
        val ROW_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

        val FPS_COLUMNS = listOf("fps", "low_1pct_fps", "worst_frame_ms", "fps_limit")
        val MEMORY_COLUMNS = listOf(
            "heap_used_mb", "heap_after_gc_mb", "heap_committed_mb", "direct_buffers_mb", "process_committed_mb",
            "allocated_mb_per_s", "gc_count", "gc_ms",
        )
        val SETUP_COLUMNS = listOf("started", "label", "seconds", "mcperf_version", "mods", "backend", "vsync", "render_distance")
        val FPS_SUMMARY_COLUMNS = listOf("avg_fps", "low_1pct_fps", "low_01pct_fps", "worst_frame_ms", "lowest_fps_limit", "throttled_frames")
        val MEMORY_SUMMARY_COLUMNS = listOf(
            "avg_heap_used_mb", "peak_heap_used_mb", "heap_after_gc_mb", "direct_buffers_mb", "peak_process_committed_mb",
            "allocated_mb_per_s", "gc_count", "gc_ms",
        )
    }
}
