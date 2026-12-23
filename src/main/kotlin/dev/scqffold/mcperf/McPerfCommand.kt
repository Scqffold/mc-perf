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

/**
 * - `/mcperf log start <label> [seconds]` and `/mcperf log stop`
 * - `/mcperf log fps <true|false>` and `/mcperf log memory <true|false>`
 * - `/mcperf log reloads <true|false>`
 * - `/mcperf stitching <true|false>`, `/mcperf mipmaps <true|false>` and `/mcperf skipfade <true|false>`
 */
object McPerfCommand {
    fun register() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            dispatcher.register(
                ClientCommands.literal(McPerf.MOD_ID)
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
                    .then(option("skipfade", "Skipping the loading fade", "reload") { McPerfConfig.skipLoadingFade = it }),
            )
        }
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
        appliesTo: String,
        apply: (Boolean) -> Unit,
    ): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommands.literal(name).then(
            ClientCommands.argument("enabled", BoolArgumentType.bool()).executes { context ->
                val enabled = BoolArgumentType.getBool(context, "enabled")
                apply(enabled)
                McPerfConfig.save()
                context.source.sendFeedback(Component.literal("$label: ${if (enabled) "ON" else "OFF"} (applies to the next $appliesTo)"))
                1
            },
        )
}
