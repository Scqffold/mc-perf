package dev.scqffold.mcperf

import com.mojang.brigadier.CommandDispatcher
import net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component
import java.util.Locale

/** `/mcperf` shows recent frame times and spikes; `/mcperf reset` starts over. */
object McPerfCommand {
    private const val SPIKES_SHOWN = 5
    private const val PHASE_SHOWN_NANOS = 1_000_000L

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
            spikeShares(summary)?.let { add("Time in spikes: $it") }
            recorder.recentSpikes(SPIKES_SHOWN).forEach {
                add("  ${(nowNanos - it.endedAtNanos) / 1_000_000_000}s ago: ${describe(it)}")
            }
        }
    }

    fun describe(spike: Spike): String {
        val gc = if (spike.gcMillis > 0) ", GC paused ${spike.gcMillis} ms" else ""
        val phases = spike.phaseNanos.entries
            .filter { it.value >= PHASE_SHOWN_NANOS }
            .sortedByDescending { it.value }
            .joinToString { "${it.key.label} ${tenths(it.value)}" }
        return "${millis(spike.durationNanos)} (usually ${millis(spike.baselineNanos)}$gc): $phases"
    }

    /** Leaves out the FPS limit, which is idle time. */
    private fun spikeShares(summary: FrameSummary): String? {
        val busy = summary.spikePhaseNanos.filterKeys { it != Phase.FPS_LIMIT }
        val total = busy.values.sum()
        if (total == 0L) return null
        return busy.entries
            .map { it.key.label to it.value * 100 / total }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .joinToString { "${it.first} ${it.second}%" }
    }

    private fun millis(nanos: Long): String = "${tenths(nanos)} ms"

    private fun tenths(nanos: Long): String = String.format(Locale.ROOT, "%.1f", nanos / 1e6)
}
