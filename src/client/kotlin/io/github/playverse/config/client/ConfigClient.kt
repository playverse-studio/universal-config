package io.github.playverse.config.client

import com.mojang.blaze3d.platform.InputConstants
import io.github.playverse.config.ConfigRegistry
import io.github.playverse.config.ConfigValuesPayload
import io.github.playverse.config.UniversalConfig.MOD_ID
import io.github.playverse.config.api.Config
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.options.OptionsScreen
import net.minecraft.network.chat.Component

internal object ConfigClient : ClientModInitializer {

    private const val BUTTON_WIDTH = 80
    private const val BUTTON_MARGIN = 6

    val hasWindows = FabricLoader.getInstance().isModLoaded("universal_window")
    private val openKey = KeyMapping("key.$MOD_ID.open", InputConstants.UNKNOWN.value, "key.categories.$MOD_ID")

    override fun onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(openKey)
        ClientLifecycleEvents.CLIENT_STARTED.register { ConfigRegistry.all.forEach(Config::save) }
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            while (openKey.consumeClick()) if (client.screen == null) open(null)
        }
        ClientPlayNetworking.registerGlobalReceiver(ConfigValuesPayload.TYPE) { payload, _ ->
            if (payload.reason == ConfigValuesPayload.Reason.COMMAND) open(null)
            if (hasWindows) ConfigWindow.receive(payload)
        }
        if (!hasWindows) return
        ConfigWindow.register()
        ScreenEvents.AFTER_INIT.register { _, screen, width, _ ->
            if (screen is OptionsScreen) Screens.getButtons(screen) += Button.builder(Component.translatable("$MOD_ID.title")) { open(null) }
                .bounds(width - BUTTON_WIDTH - BUTTON_MARGIN, BUTTON_MARGIN, BUTTON_WIDTH, Button.DEFAULT_HEIGHT).build()
        }
    }

    fun open(modId: String?) {
        if (hasWindows) ConfigWindow.open(modId)
        else Minecraft.getInstance().player?.displayClientMessage(Component.translatable("$MOD_ID.needs_window"), false)
    }
}
