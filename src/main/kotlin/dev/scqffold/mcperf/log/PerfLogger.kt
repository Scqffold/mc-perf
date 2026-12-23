package dev.scqffold.mcperf.log

import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason
import com.mojang.blaze3d.systems.RenderSystem
import dev.scqffold.mcperf.McPerf
import dev.scqffold.mcperf.McPerfConfig
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import java.io.IOException
import java.nio.file.Path

/** Runs at most one [PerfSession] at a time. Used on the render thread only. */
object PerfLogger {
    val directory: Path = FabricLoader.getInstance().gameDir.resolve(McPerf.MOD_ID)

    private var session: PerfSession? = null

    val isRunning: Boolean get() = session != null

    /** Starts logging, and stops by itself after [seconds] unless that is null. */
    fun start(label: String, seconds: Int?) {
        check(session == null) { "Already logging" }
        session = PerfSession(directory, label, seconds, McPerfConfig.logFps, McPerfConfig.logMemory, describeSetup())
    }

    fun stop() {
        val finished = session ?: return
        session = null
        try {
            finished.finish().forEach(::show)
        } catch (e: IOException) {
            fail(e)
        }
    }

    @JvmStatic
    fun endFrame() {
        val current = session ?: return
        val limiter = Minecraft.getInstance().framerateLimitTracker
        val done = try {
            current.endFrame(System.nanoTime(), limiter.framerateLimit, limiter.throttleReason != FramerateThrottleReason.NONE)
        } catch (e: IOException) {
            session = null
            current.closeQuietly()
            fail(e)
            return
        }
        if (done) stop()
    }

    private fun describeSetup(): Setup {
        val options = Minecraft.getInstance().options
        val loader = FabricLoader.getInstance()
        return Setup(
            modVersion = loader.getModContainer(McPerf.MOD_ID).orElseThrow().metadata.version.friendlyString,
            modCount = loader.allMods.size,
            backend = RenderSystem.getDevice().deviceInfo.backendName(),
            vsync = options.enableVsync().get(),
            renderDistance = options.effectiveRenderDistance,
        )
    }

    private fun fail(e: IOException) {
        McPerf.LOGGER.error("Performance logging failed", e)
        show("Performance logging failed: ${e.message}")
    }

    private fun show(line: String) {
        McPerf.LOGGER.info(line)
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(line))
    }
}
