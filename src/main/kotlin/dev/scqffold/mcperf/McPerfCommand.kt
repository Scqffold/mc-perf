package dev.scqffold.mcperf

import com.mojang.brigadier.CommandDispatcher
import net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component
import java.util.Locale

/** `/mcperf` shows recent frame times and spikes; `/mcperf reset` starts over. */
object McPerfCommand {
    private const val SPIKES_SHOWN = 5

    fun register(dispatcher: CommandDispatcher<FabricClientCommandSource>, recorder: FrameRecorder) {
        dispatcher.register(
            literal("mcperf")
                .executes { context ->
                    report(recorder, System.nanoTime()).forEach {
                        context.source.sendFeedback(Component.literal(it))
                    }
                    1
                }
                .then(
                    literal("reset").executes { context ->
                        recorder.reset()
                        context.source.sendFeedback(Component.literal("MC Perf: recording reset"))
                        1
                    },
                ),
        )
    }

    fun report(recorder: FrameRecorder, nowNanos: Long): List<String> {
        val summary = recorder.summary() ?: return listOf("MC Perf: no frames recorded yet")
        return buildList {
            add("MC Perf: last ${summary.frames} frames")
            add(
                "Median ${millis(summary.medianNanos)}, 99% under ${millis(summary.p99Nanos)}, " +
                    "worst ${millis(summary.worstNanos)}",
            )
            add("Spikes since reset: ${summary.spikes} (${summary.spikesWithGc} with GC)")
            recorder.recentSpikes(SPIKES_SHOWN).forEach {
                add("  ${(nowNanos - it.endedAtNanos) / 1_000_000_000}s ago: ${describe(it)}")
            }
        }
    }

    fun describe(spike: Spike): String {
        val gc = if (spike.gcMillis > 0) ", GC paused ${spike.gcMillis} ms" else ""
        return "${millis(spike.durationNanos)} (usually ${millis(spike.baselineNanos)}$gc)"
    }

    private fun millis(nanos: Long): String = String.format(Locale.ROOT, "%.1f ms", nanos / 1e6)
}
