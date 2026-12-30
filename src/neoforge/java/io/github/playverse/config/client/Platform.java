package io.github.playverse.config.client;

import net.neoforged.fml.ModList;

final class Platform {
    static boolean isLoaded(String id) {
        return ModList.get().isLoaded(id);
    }


    static String name(String id) {
        return ModList.get().getModContainerById(id).map(mod -> mod.getModInfo().getDisplayName()).orElse(id);
    }
}
