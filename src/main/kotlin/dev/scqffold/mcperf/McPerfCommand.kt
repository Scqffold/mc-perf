package dev.scqffold.mcperf

import com.mojang.brigadier.arguments.BoolArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import dev.scqffold.mcperf.log.PerfLogger
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component
import java.io.IOException
import java.util.Locale

/**
 * - `/mcperf` shows recent frame times and spikes, and `/mcperf reset` starts over
 * - `/mcperf log start <label> [seconds]` and `/mcperf log stop`
 * - `/mcperf log fps <true|false>` and `/mcperf log memory <true|false>`
 */
object McPerfCommand {
    private const val SPIKES_SHOWN = 5
    private const val PHASE_SHOWN_NANOS = 1_000_000L

    fun register(recorder: FrameRecorder) {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            dispatcher.register(
                ClientCommands.literal(McPerf.MOD_ID)
                    .executes { showReport(it, recorder) }
                    .then(ClientCommands.literal("reset").executes { reset(it, recorder) })
                    .then(
                        ClientCommands.literal("log")
                            .then(startCommand())
                            .then(ClientCommands.literal("stop").executes(::stop))
                            .then(option("fps", "FPS logging") { McPerfConfig.logFps = it })
                            .then(option("memory", "Memory logging") { McPerfConfig.logMemory = it }),
                    ),
            )
        }
    }

    private fun showReport(context: CommandContext<FabricClientCommandSource>, recorder: FrameRecorder): Int {
        report(recorder, System.nanoTime()).forEach { context.source.sendFeedback(Component.literal(it)) }
        return 1
    }

    private fun reset(context: CommandContext<FabricClientCommandSource>, recorder: FrameRecorder): Int {
        recorder.reset()
        context.source.sendFeedback(Component.literal("MC Perf: recording reset"))
        return 1
    }

    private fun startCommand(): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommands.literal("start").then(
            ClientCommands.argument("label", StringArgumentType.word())
                .executes { start(it, null) }
                .then(
                    ClientCommands.argument("seconds", IntegerArgumentType.integer(1))
                        .executes { start(it, IntegerArgumentType.getInteger(it, "seconds")) },
                ),
        )

    private fun start(context: CommandContext<FabricClientCommandSource>, seconds: Int?): Int {
        val problem = when {
            PerfLogger.isRunning -> "Already logging. Use /mcperf log stop first."
            !McPerfConfig.logFps && !McPerfConfig.logMemory -> "Both FPS and memory logging are off."
            else -> null
        }
        if (problem != null) {
            context.source.sendError(Component.literal(problem))
            return 0
        }

        val label = StringArgumentType.getString(context, "label")
        try {
            PerfLogger.start(label, seconds)
        } catch (e: IOException) {
            McPerf.LOGGER.error("Could not start performance logging", e)
            context.source.sendError(Component.literal("Could not start logging: ${e.message}"))
            return 0
        }
        context.source.sendFeedback(Component.literal("Logging '$label'" + if (seconds != null) " for $seconds s" else ""))
        return 1
    }

    private fun stop(context: CommandContext<FabricClientCommandSource>): Int {
        if (!PerfLogger.isRunning) {
            context.source.sendError(Component.literal("Not logging."))
            return 0
        }
        PerfLogger.stop()
        return 1
    }

    private fun option(
        name: String,
        label: String,
        apply: (Boolean) -> Unit,
    ): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommands.literal(name).then(
            ClientCommands.argument("enabled", BoolArgumentType.bool()).executes { context ->
                val enabled = BoolArgumentType.getBool(context, "enabled")
                apply(enabled)
                McPerfConfig.save()
                context.source.sendFeedback(Component.literal("$label: ${if (enabled) "ON" else "OFF"} (applies to the next run)"))
                1
            },
        )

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
