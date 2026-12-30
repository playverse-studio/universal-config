package io.github.playverse.config;

import net.neoforged.fml.common.Mod;

@Mod("universal_config")
public final class UniversalConfigNeoForge {
    public UniversalConfigNeoForge(net.neoforged.bus.api.IEventBus bus) {
        io.github.playverse.config.neoforge.Network.bind(bus);
        UniversalConfig.INSTANCE.onInitialize();
    }
}
