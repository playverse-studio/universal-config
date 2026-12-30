package io.github.playverse.config.client;

import net.neoforged.fml.common.Mod;

@Mod(value = "universal_config", dist = net.neoforged.api.distmarker.Dist.CLIENT)
public final class ConfigClientNeoForge {
    public ConfigClientNeoForge(net.neoforged.bus.api.IEventBus bus) {
        io.github.playverse.config.neoforge.ClientHooks.INSTANCE.setBus(bus);
        ConfigClient.INSTANCE.onInitializeClient();
    }
}
