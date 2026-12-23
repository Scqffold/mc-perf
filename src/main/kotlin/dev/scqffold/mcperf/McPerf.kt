package dev.scqffold.mcperf

import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.minecraft.client.Minecraft
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object McPerf : ClientModInitializer {
    const val MOD_ID = "mcperf"

    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)

    private val recorder = FrameRecorder(GcPauses::totalMillis)

    override fun onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            McPerfCommand.register(dispatcher, recorder)
        }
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
