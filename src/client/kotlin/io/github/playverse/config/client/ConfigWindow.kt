package io.github.playverse.config.client

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.playverse.config.ConfigEditPayload
import io.github.playverse.config.ConfigRegistry
import io.github.playverse.config.ConfigRequestPayload
import io.github.playverse.config.ConfigValuesPayload
import io.github.playverse.config.UniversalConfig.MOD_ID
import io.github.playverse.config.api.ConfigSide
import io.github.playverse.config.api.Option
import io.github.playverse.window.api.Dialogs
import io.github.playverse.window.api.Window
import io.github.playverse.window.api.Windows
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.language.I18n
import net.minecraft.resources.ResourceLocation

// Only touch this class when Universal Window is installed.
/** Changes apply to client configs at once, while server configs are sent and files written after a short pause. */
internal object ConfigWindow {

    enum class ServerAccess { OPEN, LOADING, LOCKED, MISSING }

    private const val SAVE_DELAY_MILLIS = 500L
    private val WINDOW = ResourceLocation.fromNamespaceAndPath(MOD_ID, "config")

    private var window: Window? = null
    private var modId: String? = null
    private var access = ServerAccess.LOADING
    private val values = hashMapOf<Option<*>, Any>()
    private val unsaved = linkedSetOf<Option<*>>()
    private var changedAt = 0L

    /** What is wrong with the text the player typed. */
    private var problem: String? = null

    private val isRemote get() = Minecraft.getInstance().connection != null

    fun register() {
        Windows.register(WINDOW, ::setUp)
        ClientTickEvents.END_CLIENT_TICK.register { if (unsaved.isNotEmpty() && Util.getMillis() - changedAt >= SAVE_DELAY_MILLIS) save() }
    }

    fun open(modId: String?) {
        val isShown = window != null
        if (modId != null) this.modId = modId
        Windows.open(WINDOW)
        if (isShown && modId != null) showMods()
    }

    fun receive(payload: ConfigValuesPayload) {
        if (window == null) return
        if (payload.reason == ConfigValuesPayload.Reason.SAVED) return showMessage("$MOD_ID.saved")
        access = if (payload.canEdit) ServerAccess.OPEN else ServerAccess.LOCKED
        val received = JsonParser.parseString(payload.values).asJsonObject
        for (config in ConfigRegistry.of(ConfigSide.SERVER)) {
            val json = received.getAsJsonObject(config.modId)
            for (option in config.options) values[option] = readOr(option, json)
        }
        showPage()
    }

    private fun <T : Any> readOr(option: Option<T>, json: JsonObject?): T = try {
        json?.get(option.key)?.let(option.kind::read) ?: option.default
    } catch (_: IllegalArgumentException) {
        option.default
    }

    private fun setUp(window: Window) {
        this.window = window
        values.clear()
        ConfigRegistry.all.flatMap { it.options }.forEach { values[it] = it.value }
        access = when {
            !isRemote -> ServerAccess.OPEN
            ClientPlayNetworking.canSend(ConfigRequestPayload.TYPE) -> ServerAccess.LOADING
            else -> ServerAccess.MISSING
        }
        if (access == ServerAccess.LOADING) ClientPlayNetworking.send(ConfigRequestPayload)
        window.onClick("reset", ::askReset)
        window.onClose {
            save()
            this.window = null
        }
        showMods()
    }

    private fun showMods() {
        val window = window ?: return
        val mods = ConfigRegistry.all.map { it.modId }.distinct().sortedBy(::titleOf)
        if (modId !in mods) modId = mods.firstOrNull()
        window.setVisible("reset", mods.isNotEmpty())
        window.setContent("mods", widget("list", "id" to "mod", "value" to modId.orEmpty(), "items" to mods.map { json("value" to it, "text" to titleOf(it)) }))
        window.onChange("mod") {
            modId = it as String
            showPage()
        }
        showPage()
    }

    private fun showPage() {
        problem = null
        showMessage("$MOD_ID.hint")
        ConfigPage(window ?: return, modId, access, values, ::change) {
            problem = it
            showMessage("$MOD_ID.hint")
        }.show()
    }

    private fun showMessage(key: String) {
        window?.setText("message", problem ?: I18n.get(key))
    }

    private fun change(option: Option<*>, value: Any) {
        values[option] = value
        if (option.config.side == ConfigSide.CLIENT || !isRemote) apply(option)
        unsaved += option
        changedAt = Util.getMillis()
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> apply(option: Option<T>) = option.change(values.getValue(option) as T)

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> toJson(option: Option<T>) = option.kind.write(values.getValue(option) as T)

    private fun save() {
        for ((config, options) in unsaved.groupBy { it.config }) {
            if (config.side == ConfigSide.CLIENT || !isRemote) {
                config.save()
                showMessage("$MOD_ID.saved")
            } else if (ClientPlayNetworking.canSend(ConfigEditPayload.TYPE)) {
                val json = JsonObject()
                options.forEach { json.add(it.key, toJson(it)) }
                ClientPlayNetworking.send(ConfigEditPayload(config.modId, json.toString()))
            }
        }
        unsaved.clear()
    }

    private fun askReset() {
        val modId = modId ?: return
        Dialogs.confirm(I18n.get("$MOD_ID.reset_all"), I18n.get("$MOD_ID.reset_all.confirm", titleOf(modId))) { isSure ->
            if (!isSure) return@confirm
            ConfigRegistry.all.filter { it.modId == modId && (it.side == ConfigSide.CLIENT || access == ServerAccess.OPEN) }
                .flatMap { it.options }.filter { values[it] != it.default }.forEach { change(it, it.default) }
            showPage()
        }
    }
}
