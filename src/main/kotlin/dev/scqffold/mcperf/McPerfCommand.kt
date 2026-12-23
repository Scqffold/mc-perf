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
 * - `/mcperf recorder <true|false>`
 * - `/mcperf smooth-cleanup <true|false>`
 * - `/mcperf large-buffer-map <true|false>`
 * - `/mcperf log start <label> [seconds]` and `/mcperf log stop`
 * - `/mcperf log fps <true|false>` and `/mcperf log memory <true|false>`
 * - `/mcperf log reloads <true|false>`
 * - `/mcperf stitching <true|false>`, `/mcperf mipmaps <true|false>`, `/mcperf fonts <true|false>`
 *   and `/mcperf skipfade <true|false>`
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
                    .then(option("recorder", "Frame-time recorder") { McPerfConfig.frameRecorder = it })
                    .then(option("smooth-cleanup", "Smooth buffer cleanup") { McPerfConfig.smoothCleanup = it })
                    .then(option("large-buffer-map", "Large buffer map", "restart") { McPerfConfig.largeBufferMap = it })
                    .then(
                        ClientCommands.literal("log")
                            .then(startCommand())
                            .then(ClientCommands.literal("stop").executes(::stop))
                            .then(option("fps", "FPS logging", "run") { McPerfConfig.logFps = it })
                            .then(option("memory", "Memory logging", "run") { McPerfConfig.logMemory = it })
                            .then(option("reloads", "Resource reload logging", "reload") { McPerfConfig.logReloads = it }),
                    )
                    .then(option("stitching", "Fast texture stitching", "reload") { McPerfConfig.fastStitching = it })
                    .then(option("mipmaps", "Parallel mipmaps", "reload") { McPerfConfig.parallelMipmaps = it })
                    .then(option("fonts", "Background font setup", "reload") { McPerfConfig.backgroundFonts = it })
                    .then(option("skipfade", "Skipping the loading fade", "reload") { McPerfConfig.skipLoadingFade = it }),
            )
        }
    }

    private fun showReport(context: CommandContext<FabricClientCommandSource>, recorder: FrameRecorder): Int {
        val lines = if (McPerfConfig.frameRecorder) {
            report(recorder, System.nanoTime())
        } else {
            listOf("MC Perf: the recorder is off. Turn it on with /mcperf recorder true")
        }
        lines.forEach { context.source.sendFeedback(Component.literal(it)) }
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
        appliesTo: String? = null,
        apply: (Boolean) -> Unit,
    ): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommands.literal(name).then(
            ClientCommands.argument("enabled", BoolArgumentType.bool()).executes { context ->
                val enabled = BoolArgumentType.getBool(context, "enabled")
                apply(enabled)
                McPerfConfig.save()
                val note = if (appliesTo != null) " (applies to the next $appliesTo)" else ""
                context.source.sendFeedback(Component.literal("$label: ${if (enabled) "ON" else "OFF"}$note"))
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
        val phases = byParent(spike.phaseNanos)
            .filter { it.value >= PHASE_SHOWN_NANOS }
            .joinToString { "${it.key.label} ${tenths(it.value)}${steps(it.key, spike)}" }
        return "${millis(spike.durationNanos)} (usually ${millis(spike.baselineNanos)}$gc): $phases"
    }

    /** Names the steps that took the time in [parent], such as ` [upload 4.2, buffer move 1.3]`. */
    private fun steps(parent: Phase, spike: Spike): String = spike.phaseNanos.entries
        .filter { it.key.parent == parent && it.value >= PHASE_SHOWN_NANOS }
        .sortedByDescending { it.value }
        .joinToString(prefix = " [", postfix = "]") { "${it.key.label} ${tenths(it.value)}" }
        .takeIf { it != " []" }
        .orEmpty()

    /** Counts each step towards its parent. Longest first. */
    private fun byParent(phaseNanos: Map<Phase, Long>): List<Map.Entry<Phase, Long>> =
        phaseNanos.entries
            .groupingBy { it.key.parent ?: it.key }
            .fold(0L) { total, entry -> total + entry.value }
            .entries
            .sortedByDescending { it.value }

    /** Leaves out the FPS limit, which is idle time. */
    private fun spikeShares(summary: FrameSummary): String? {
        val busy = byParent(summary.spikePhaseNanos).filter { it.key != Phase.FPS_LIMIT }
        val total = busy.sumOf { it.value }
        if (total == 0L) return null
        return busy
            .map { it.key.label to it.value * 100 / total }
            .filter { it.second > 0 }
            .joinToString { "${it.first} ${it.second}%" }
    }

    private fun millis(nanos: Long): String = "${tenths(nanos)} ms"

    private fun tenths(nanos: Long): String = String.format(Locale.ROOT, "%.1f", nanos / 1e6)
}
