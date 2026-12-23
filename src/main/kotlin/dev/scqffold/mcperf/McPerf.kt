package dev.scqffold.mcperf

import net.fabricmc.api.ClientModInitializer
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object McPerf : ClientModInitializer {
    const val MOD_ID = "mcperf"

    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)

    override fun onInitializeClient() {
        LOGGER.info("MC Perf initialized")
    }
}
