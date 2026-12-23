package dev.scqffold.mcperf

import net.fabricmc.loader.api.FabricLoader
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.Properties

/**
 * Settings stored in `config/mcperf.properties`.
 *
 * `-Dmcperf.fastStitching=false`, `-Dmcperf.parallelMipmaps=false`, `-Dmcperf.backgroundFonts=false` and
 * `-Dmcperf.skipLoadingFade=false` start the game with that optimization off, without changing the stored setting. Commands can still turn it on.
 */
object McPerfConfig {
    private const val LOG_FPS = "logFps"
    private const val LOG_MEMORY = "logMemory"
    private const val FRAME_RECORDER = "frameRecorder"
    private const val SMOOTH_CLEANUP = "smoothCleanup"
    private const val LARGE_BUFFER_MAP = "largeBufferMap"
    private const val LOG_RELOADS = "logReloads"
    private const val FAST_STITCHING = "fastStitching"
    private const val PARALLEL_MIPMAPS = "parallelMipmaps"
    private const val BACKGROUND_FONTS = "backgroundFonts"
    private const val SKIP_LOADING_FADE = "skipLoadingFade"

    private val SYSTEM_PROPERTIES = listOf(FAST_STITCHING, PARALLEL_MIPMAPS, BACKGROUND_FONTS, SKIP_LOADING_FADE)

    /** Settings that a system property turned off, but that are on in the file. */
    private var onInFile: Set<String> = emptySet()

    private val path: Path = FabricLoader.getInstance().configDir.resolve("${McPerf.MOD_ID}.properties")

    var logFps: Boolean = true
    var logMemory: Boolean = true

    /** Records frame times and logs spikes. */
    var frameRecorder: Boolean = true

    /** Spreads the cleanup of old chunk buffers over several frames. */
    var smoothCleanup: Boolean = true

    /** Creates Sodium's map of tracked buffers at a size that rarely has to change. Read once, when Sodium creates it. */
    @JvmField
    @Volatile
    var largeBufferMap: Boolean = false

    @Volatile
    var logReloads: Boolean = true

    /** Skip full areas when placing textures in an atlas. Read by resource loading threads. */
    @JvmField
    @Volatile
    var fastStitching: Boolean = true

    /** Generate the mipmaps of an atlas on several threads. Read by resource loading threads. */
    @JvmField
    @Volatile
    var parallelMipmaps: Boolean = true

    /** Sort the glyphs of a font while it loads instead of on the render thread. Read by resource loading threads. */
    @JvmField
    @Volatile
    var backgroundFonts: Boolean = true

    /** Show the game as soon as loading is done, without the loading and title screen fades. */
    @JvmField
    var skipLoadingFade: Boolean = true

    fun load() {
        readFile()
        applySystemProperties()
    }

    private fun readFile() {
        if (!Files.exists(path)) return
        try {
            val properties = Files.newBufferedReader(path).use { reader -> Properties().apply { load(reader) } }
            logFps = properties.flag(LOG_FPS)
            logMemory = properties.flag(LOG_MEMORY)
            frameRecorder = properties.flag(FRAME_RECORDER)
            smoothCleanup = properties.flag(SMOOTH_CLEANUP)
            largeBufferMap = properties.flag(LARGE_BUFFER_MAP, default = false)
            logReloads = properties.flag(LOG_RELOADS)
            fastStitching = properties.flag(FAST_STITCHING)
            parallelMipmaps = properties.flag(PARALLEL_MIPMAPS)
            backgroundFonts = properties.flag(BACKGROUND_FONTS)
            skipLoadingFade = properties.flag(SKIP_LOADING_FADE)
        } catch (e: IOException) {
            McPerf.LOGGER.warn("Could not read {}", path, e)
        } catch (e: IllegalArgumentException) {
            McPerf.LOGGER.warn("Could not parse {}", path, e)
        }
    }

    private fun applySystemProperties() {
        val off = SYSTEM_PROPERTIES.filter { System.getProperty("${McPerf.MOD_ID}.$it") == "false" }
        onInFile = off.filterTo(mutableSetOf()) {
            when (it) {
                FAST_STITCHING -> fastStitching
                PARALLEL_MIPMAPS -> parallelMipmaps
                BACKGROUND_FONTS -> backgroundFonts
                else -> skipLoadingFade
            }
        }
        if (FAST_STITCHING in off) fastStitching = false
        if (PARALLEL_MIPMAPS in off) parallelMipmaps = false
        if (BACKGROUND_FONTS in off) backgroundFonts = false
        if (SKIP_LOADING_FADE in off) skipLoadingFade = false
    }

    fun save() {
        val properties = Properties().apply {
            setProperty(LOG_FPS, logFps.toString())
            setProperty(LOG_MEMORY, logMemory.toString())
            setProperty(FRAME_RECORDER, frameRecorder.toString())
            setProperty(SMOOTH_CLEANUP, smoothCleanup.toString())
            setProperty(LARGE_BUFFER_MAP, largeBufferMap.toString())
            setProperty(LOG_RELOADS, logReloads.toString())
            setProperty(FAST_STITCHING, (fastStitching || FAST_STITCHING in onInFile).toString())
            setProperty(PARALLEL_MIPMAPS, (parallelMipmaps || PARALLEL_MIPMAPS in onInFile).toString())
            setProperty(BACKGROUND_FONTS, (backgroundFonts || BACKGROUND_FONTS in onInFile).toString())
            setProperty(SKIP_LOADING_FADE, (skipLoadingFade || SKIP_LOADING_FADE in onInFile).toString())
        }
        try {
            Files.createDirectories(path.parent)
            Files.newBufferedWriter(path).use { properties.store(it, null) }
        } catch (e: IOException) {
            McPerf.LOGGER.warn("Could not write {}", path, e)
        }
    }

    private fun Properties.flag(key: String, default: Boolean = true): Boolean =
        getProperty(key)?.toBooleanStrictOrNull() ?: default
}
