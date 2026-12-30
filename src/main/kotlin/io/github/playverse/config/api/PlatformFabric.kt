package io.github.playverse.config.api

import net.fabricmc.loader.api.FabricLoader

internal object Platform {
    fun configDir() = FabricLoader.getInstance().configDir
}
