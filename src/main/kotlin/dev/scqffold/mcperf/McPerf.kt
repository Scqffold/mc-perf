package dev.scqffold.mcperf

import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason
import dev.scqffold.mcperf.log.PerfLogger
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.minecraft.client.Minecraft
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object McPerf : ClientModInitializer {
    const val MOD_ID = "mcperf"

    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)

    private val recorder = FrameRecorder(GcPauses::totalMillis)

    override fun onInitializeClient() {
        McPerfConfig.load()
        McPerfCommand.register(recorder)
        ClientLifecycleEvents.CLIENT_STOPPING.register { PerfLogger.stop() }
        LOGGER.info("MC Perf initialized")
    }

    /** Called at the start of every pass through the client's main loop. */
    @JvmStatic
    fun onFrameStart(minecraft: Minecraft) {
        // Menus, pauses and idle throttling change the frame rate on purpose.
        val measuring = minecraft.level != null &&
            !minecraft.isPaused &&
            minecraft.framerateLimitTracker.throttleReason == FramerateThrottleReason.NONE
        if (!measuring) {
            recorder.interrupt()
            return
        }
        recorder.onFrameStart(System.nanoTime())?.let {
            LOGGER.info("Frame spike: {}", McPerfCommand.describe(it))
        }
    }

    /** Counts time from now on towards [phase], and returns the phase that was active until now. */
    @JvmStatic
    fun enterPhase(phase: Phase): Phase = recorder.enterPhase(phase, System.nanoTime())
}
