package dev.scqffold.mcperf

import net.fabricmc.loader.api.FabricLoader
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/** Settings stored in `config/mcperf.properties`. */
object McPerfConfig {
    private const val LOG_FPS = "logFps"
    private const val LOG_MEMORY = "logMemory"
    private const val SMOOTH_CLEANUP = "smoothCleanup"

    private val path: Path = FabricLoader.getInstance().configDir.resolve("${McPerf.MOD_ID}.properties")

    var logFps: Boolean = true
    var logMemory: Boolean = true

    /** Spreads the cleanup of old chunk buffers over several frames. */
    var smoothCleanup: Boolean = true

    fun load() {
        if (!Files.exists(path)) return
        try {
            val properties = Files.newBufferedReader(path).use { reader -> Properties().apply { load(reader) } }
            logFps = properties.flag(LOG_FPS)
            logMemory = properties.flag(LOG_MEMORY)
            smoothCleanup = properties.flag(SMOOTH_CLEANUP)
        } catch (e: IOException) {
            McPerf.LOGGER.warn("Could not read {}", path, e)
        } catch (e: IllegalArgumentException) {
            McPerf.LOGGER.warn("Could not parse {}", path, e)
        }
    }

    fun save() {
        val properties = Properties().apply {
            setProperty(LOG_FPS, logFps.toString())
            setProperty(LOG_MEMORY, logMemory.toString())
            setProperty(SMOOTH_CLEANUP, smoothCleanup.toString())
        }
        try {
            Files.createDirectories(path.parent)
            Files.newBufferedWriter(path).use { properties.store(it, null) }
        } catch (e: IOException) {
            McPerf.LOGGER.warn("Could not write {}", path, e)
        }
    }

    private fun Properties.flag(key: String): Boolean = getProperty(key)?.toBooleanStrictOrNull() ?: true
}
