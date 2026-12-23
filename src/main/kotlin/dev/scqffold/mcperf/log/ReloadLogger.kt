package dev.scqffold.mcperf.log

import dev.scqffold.mcperf.McPerf
import dev.scqffold.mcperf.McPerfConfig
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.PackResources
import net.minecraft.server.packs.resources.ReloadInstance
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong

/**
 * Logs how long each resource reload took, and how much of it went into placing atlas textures and
 * generating their mipmaps.
 * Every reload adds a row to `reloads.csv`. The time does not include the loading screen's fade.
 */
object ReloadLogger {
    private class Stitch(val atlas: String, val textures: Int, val nanos: Long)

    private val ROW_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val COLUMNS = listOf(
        "finished", "seconds", "fast_stitching", "stitch_total_ms", "atlases",
        "slowest_atlas", "slowest_atlas_textures", "slowest_atlas_ms",
        "parallel_mipmaps", "slowest_mipmaps_ms", "packs",
    )

    /** Atlases are stitched in parallel on worker threads. */
    private val stitches = ConcurrentLinkedQueue<Stitch>()

    /** Atlases also generate their mipmaps at the same time, so the slowest one is what the reload waits for. */
    private val slowestMipmaps = AtomicLong()

    @JvmStatic
    fun beginReload() {
        stitches.clear()
        slowestMipmaps.set(0)
    }

    @JvmStatic
    fun recordStitch(atlas: Identifier, textures: Int, nanos: Long) {
        stitches.add(Stitch(atlas.path.substringAfterLast('/').removeSuffix(".png"), textures, nanos))
    }

    @JvmStatic
    fun recordMipmaps(nanos: Long) {
        slowestMipmaps.accumulateAndGet(nanos, ::maxOf)
    }

    @JvmStatic
    fun logWhenDone(reload: ReloadInstance, packs: List<PackResources>, startNanos: Long) {
        // Built-in and mod packs are always there, so only the ones the player added are listed.
        val userPacks = packs.map { it.packId() }.filter { it.startsWith("file/") }.map { it.removePrefix("file/") }
        reload.done().thenRun {
            if (McPerfConfig.logReloads) log(System.nanoTime() - startNanos, userPacks)
        }
    }

    private fun log(reloadNanos: Long, packs: List<String>) {
        val all = stitches.toList()
        val slowest = all.maxByOrNull { it.nanos } ?: return
        val seconds = String.format(Locale.ROOT, "%.2f", reloadNanos / 1e9)
        val total = millis(all.sumOf { it.nanos })
        val fast = McPerfConfig.fastStitching
        val parallel = McPerfConfig.parallelMipmaps
        val mipmaps = millis(slowestMipmaps.get())

        show(
            "Resources loaded in $seconds s. Fast stitching ${if (fast) "ON" else "OFF"}: $total ms for ${all.size} atlases, " +
                "slowest ${slowest.atlas} with ${slowest.textures} textures in ${millis(slowest.nanos)} ms. " +
                "Parallel mipmaps ${if (parallel) "ON" else "OFF"}: slowest atlas $mipmaps ms",
        )
        try {
            Csv.append(
                PerfLogger.directory.resolve("reloads.csv"),
                COLUMNS,
                listOf(
                    LocalDateTime.now().format(ROW_TIME), seconds, fast.toString(), total, all.size.toString(),
                    slowest.atlas, slowest.textures.toString(), millis(slowest.nanos),
                    parallel.toString(), mipmaps, packs.joinToString("; "),
                ),
            )
        } catch (e: IOException) {
            McPerf.LOGGER.error("Could not write reloads.csv", e)
        }
    }

    private fun millis(nanos: Long): String = String.format(Locale.ROOT, "%.1f", nanos / 1e6)

    private fun show(line: String) {
        McPerf.LOGGER.info(line)
        val minecraft = Minecraft.getInstance()
        minecraft.execute { minecraft.player?.sendSystemMessage(Component.literal(line)) }
    }
}
