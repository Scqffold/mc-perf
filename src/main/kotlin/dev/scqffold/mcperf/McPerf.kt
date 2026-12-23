package dev.scqffold.mcperf

import dev.scqffold.mcperf.log.PerfLogger
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object McPerf : ClientModInitializer {
    const val MOD_ID = "mcperf"

    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)

    override fun onInitializeClient() {
        McPerfConfig.load()
        McPerfCommand.register()
        ClientLifecycleEvents.CLIENT_STOPPING.register { PerfLogger.stop() }
        LOGGER.info("MC Perf initialized")
    }
}
