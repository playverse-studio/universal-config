package io.github.playverse.config

import io.github.playverse.config.api.Config
import io.github.playverse.config.api.ConfigSide
import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.util.concurrent.CopyOnWriteArrayList

internal object UniversalConfig : ModInitializer {

    const val MOD_ID = "universal_config"
    val LOGGER: Logger = LoggerFactory.getLogger(MOD_ID)

    override fun onInitialize() {
        ConfigSync.register()
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ -> ConfigCommand.register(dispatcher) }
        // So that there are files to edit even if nobody has changed anything.
        ServerLifecycleEvents.SERVER_STARTING.register { ConfigRegistry.of(ConfigSide.SERVER).forEach(Config::save) }
    }
}

internal object ConfigRegistry {

    private val configs = CopyOnWriteArrayList<Config>()

    val all: List<Config> get() = configs

    fun of(side: ConfigSide) = configs.filter { it.side == side }

    fun find(modId: String, side: ConfigSide) = configs.find { it.modId == modId && it.side == side }

    @Synchronized
    fun add(config: Config) {
        require(find(config.modId, config.side) == null) { "${config.modId} already has a config for ${config.side}" }
        configs += config
    }
}
