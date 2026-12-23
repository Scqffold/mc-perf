package dev.scqffold.mcperf.log

import dev.scqffold.mcperf.McPerf
import dev.scqffold.mcperf.McPerfConfig
import net.minecraft.server.packs.resources.ReloadInstance
import java.util.Locale
import java.util.function.Consumer

/**
 * Logs one line per resource reload with the time spent on each step of loading textures and fonts.
 * Only active with `-Dmcperf.reloadTimers=true`.
 *
 * Each step has a worker time, which adds up all threads, and a wall time, during which at least one thread was
 * busy with it. Steps overlap each other and other loading work, so they don't add up to the total.
 */
object ReloadTimers {
    enum class Stage(val label: String, val unit: String) {
        /** Turning the bytes of a PNG file into pixels, without reading the file. Includes images for fonts. */
        PNG_DECODE("PNG decoding", "images"),

        /** Placing the textures of an atlas. */
        STITCH("stitching", "atlases"),
        MIPMAPS("mipmaps", "textures"),

        /** The render thread's part of creating atlases and single textures. The GPU may still be busy afterwards. */
        GPU_UPLOAD("GPU upload", "uploads"),

        /** The render thread's part of setting up fonts. */
        FONT_SETUP("font setup", "fonts"),
    }

    private class Reload(val kind: String, val startNanos: Long) {
        val stages = Stage.entries.associateWith { StageTimes() }
    }

    @JvmField
    val ENABLED: Boolean = java.lang.Boolean.getBoolean("mcperf.reloadTimers")

    private var isFirst = true

    /** The reload that is running. Null in between, so that textures loaded while playing are not counted. */
    @Volatile
    private var current: Reload? = null

    /** Called on the render thread. The first reload is the one during startup. */
    @JvmStatic
    fun begin(startNanos: Long) {
        if (!ENABLED) return
        current = Reload(if (isFirst) "startup" else "manual", startNanos)
        isFirst = false
    }

    @JvmStatic
    fun logWhenDone(instance: ReloadInstance) {
        val reload = current ?: return
        instance.done().whenComplete { _, error ->
            val end = System.nanoTime()
            if (current === reload) current = null
            McPerf.LOGGER.info(describe(reload, end, failed = error != null))
        }
    }

    /** Counts the time from [startNanos] until now. */
    @JvmStatic
    fun record(stage: Stage, startNanos: Long) {
        val reload = current ?: return
        reload.stages.getValue(stage).add(startNanos, System.nanoTime())
    }

    /** Returns [action] with each call counted towards [stage], or [action] itself if the timers are off. */
    @JvmStatic
    fun <T> timed(stage: Stage, action: Consumer<T>): Consumer<T> {
        if (!ENABLED) return action
        return Consumer {
            val start = System.nanoTime()
            action.accept(it)
            record(stage, start)
        }
    }

    private fun describe(reload: Reload, endNanos: Long, failed: Boolean): String {
        val stages = reload.stages.entries.joinToString("; ") { (stage, times) ->
            "${stage.label} ${millis(times.workerNanos())} ms worker, ${millis(times.wallNanos())} ms wall, " +
                "${times.count} ${stage.unit}"
        }
        return "Reload timers (${reload.kind}${if (failed) ", failed" else ""}): " +
            "total ${millis(endNanos - reload.startNanos)} ms wall; $stages; " +
            "fast stitching ${onOff(McPerfConfig.fastStitching)}, parallel mipmaps ${onOff(McPerfConfig.parallelMipmaps)}, " +
            "background fonts ${onOff(McPerfConfig.backgroundFonts)}, skip fade ${onOff(McPerfConfig.skipLoadingFade)}"
    }

    private fun onOff(enabled: Boolean): String = if (enabled) "ON" else "OFF"

    private fun millis(nanos: Long): String = String.format(Locale.ROOT, "%.1f", nanos / 1e6)
}
