package io.github.playverse.config;

import net.fabricmc.api.ModInitializer;

public final class UniversalConfigFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        UniversalConfig.INSTANCE.onInitialize();
    }
}
