package io.github.playverse.config

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import io.github.playverse.config.UniversalConfig.LOGGER
import io.github.playverse.config.api.ConfigSide
import io.netty.buffer.ByteBuf
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer

private fun <T : CustomPacketPayload> type(name: String) = CustomPacketPayload.Type<T>(ResourceLocation.fromNamespaceAndPath(UniversalConfig.MOD_ID, name))

internal data object ConfigRequestPayload : CustomPacketPayload {
    val TYPE = type<ConfigRequestPayload>("request")
    val CODEC: StreamCodec<ByteBuf, ConfigRequestPayload> = StreamCodec.unit(ConfigRequestPayload)

    override fun type() = TYPE
}

/** @property values the new values by key, as a JSON object */
internal data class ConfigEditPayload(val modId: String, val values: String) : CustomPacketPayload {

    override fun type() = TYPE

    companion object {
        val TYPE = type<ConfigEditPayload>("edit")
        val CODEC: StreamCodec<ByteBuf, ConfigEditPayload> = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ConfigEditPayload::modId,
            ByteBufCodecs.STRING_UTF8, ConfigEditPayload::values,
            ::ConfigEditPayload
        )
    }
}

/** @property values the values of the server configs by mod and key, as a JSON object. Empty if the player may not see them. */
internal data class ConfigValuesPayload(val reason: Reason, val canEdit: Boolean, val values: String) : CustomPacketPayload {

    enum class Reason { REQUEST, COMMAND, SAVED }

    override fun type() = TYPE

    companion object {
        private const val MAX_LENGTH = 1 shl 18

        val TYPE = type<ConfigValuesPayload>("values")
        val CODEC: StreamCodec<ByteBuf, ConfigValuesPayload> = StreamCodec.composite(
            ByteBufCodecs.idMapper(Reason.entries::get, Reason::ordinal), ConfigValuesPayload::reason,
            ByteBufCodecs.BOOL, ConfigValuesPayload::canEdit,
            ByteBufCodecs.stringUtf8(MAX_LENGTH), ConfigValuesPayload::values,
            ::ConfigValuesPayload
        )
    }
}

/** Lets operators see and change the server configs from their client. */
internal object ConfigSync {

    fun register() {
        PayloadTypeRegistry.playC2S().register(ConfigRequestPayload.TYPE, ConfigRequestPayload.CODEC)
        PayloadTypeRegistry.playC2S().register(ConfigEditPayload.TYPE, ConfigEditPayload.CODEC)
        PayloadTypeRegistry.playS2C().register(ConfigValuesPayload.TYPE, ConfigValuesPayload.CODEC)
        ServerPlayNetworking.registerGlobalReceiver(ConfigRequestPayload.TYPE) { _, context -> send(context.player(), ConfigValuesPayload.Reason.REQUEST) }
        ServerPlayNetworking.registerGlobalReceiver(ConfigEditPayload.TYPE) { payload, context -> edit(context.player(), payload) }
    }

    /** Returns false if the client of the player does not have this mod. */
    fun send(player: ServerPlayer, reason: ConfigValuesPayload.Reason): Boolean {
        if (!ServerPlayNetworking.canSend(player, ConfigValuesPayload.TYPE)) return false
        val values = JsonObject()
        val canEdit = canEdit(player)
        if (canEdit) for (config in ConfigRegistry.of(ConfigSide.SERVER))
            values.add(config.modId, JsonObject().also { json -> config.options.forEach { json.add(it.key, it.toJson()) } })
        ServerPlayNetworking.send(player, ConfigValuesPayload(reason, canEdit, values.toString()))
        return true
    }

    private fun canEdit(player: ServerPlayer) = player.hasPermissions(2) || player.server.isSingleplayerOwner(player.gameProfile)

    private fun edit(player: ServerPlayer, payload: ConfigEditPayload) {
        if (!canEdit(player)) return
        val config = ConfigRegistry.find(payload.modId, ConfigSide.SERVER) ?: return
        val values = try {
            JsonParser.parseString(payload.values) as? JsonObject ?: return
        } catch (_: JsonParseException) {
            return
        }
        for (option in config.options) try {
            option.changeTo(values.get(option.key) ?: continue)
            LOGGER.info("{} set {} of {} to {}", player.gameProfile.name, option.key, config.modId, option.toJson())
        } catch (e: IllegalArgumentException) {
            LOGGER.warn("{} sent a bad value for {} of {}: {}", player.gameProfile.name, option.key, config.modId, e.message)
        }
        config.save()
        send(player, ConfigValuesPayload.Reason.SAVED)
    }
}
