package dev.scqffold.mcperf

import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason
import dev.scqffold.mcperf.log.PerfLogger
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.minecraft.client.Minecraft
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.Locale
import java.util.function.Supplier

object McPerf : ClientModInitializer {
    const val MOD_ID = "mcperf"
    private const val BUFFERS_PER_FRAME = 500

    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)

    private val recorder = FrameRecorder(GcPauses::totalMillis)

    private val bufferCleanup = BufferCleanup(BUFFERS_PER_FRAME) { buffers, frames, longestNanos ->
        if (McPerfConfig.frameRecorder) {
            LOGGER.info(
                "Cleaned up {} old chunk buffers over {} frame(s), longest {} ms",
                buffers,
                frames,
                "%.2f".format(Locale.ROOT, longestNanos / 1e6),
            )
        }
    }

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
        val measuring = McPerfConfig.frameRecorder &&
            minecraft.level != null &&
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

    /** Takes the next old chunk buffer from Sodium's queue, or null to stop for this frame. */
    @JvmStatic
    fun <T : Any> nextBufferToClean(poll: Supplier<T?>): T? =
        bufferCleanup.next(spread = McPerfConfig.smoothCleanup, poll = poll::get)
}
