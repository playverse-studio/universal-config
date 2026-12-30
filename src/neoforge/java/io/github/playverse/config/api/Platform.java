package io.github.playverse.config.api;

import net.neoforged.fml.loading.FMLPaths;

final class Platform {
    static java.nio.file.Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }
}
