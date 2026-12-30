package io.github.playverse.config.client

import net.fabricmc.loader.api.FabricLoader

internal object Platform {
    fun isLoaded(id: String) = FabricLoader.getInstance().isModLoaded(id)
    fun name(id: String) = FabricLoader.getInstance().getModContainer(id).orElse(null)?.metadata?.name ?: id
}
