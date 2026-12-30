package io.github.playverse.config.client;

import net.fabricmc.api.ClientModInitializer;

public final class ConfigClientFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ConfigClient.INSTANCE.onInitializeClient();
    }
}
