package io.github.playverse.config.client

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import io.github.playverse.config.ChoiceKind
import io.github.playverse.config.ColorKind
import io.github.playverse.config.ConfigRegistry
import io.github.playverse.config.ItemKind
import io.github.playverse.config.SteppedKind
import io.github.playverse.config.TextKind
import io.github.playverse.config.ToggleKind
import io.github.playverse.config.UniversalConfig.MOD_ID
import io.github.playverse.config.api.Config
import io.github.playverse.config.api.ConfigSide
import io.github.playverse.config.api.Option
import io.github.playverse.config.client.ConfigWindow.ServerAccess
import io.github.playverse.window.api.Dialogs
import io.github.playverse.window.api.Window
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.resources.language.I18n
import net.minecraft.locale.Language
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.ResourceLocation
import kotlin.jvm.optionals.getOrNull

internal fun json(vararg properties: Pair<String, Any?>): JsonObject = JsonObject().also { for ((name, value) in properties) if (value != null) it.add(name, element(value)) }

internal fun widget(type: String, vararg properties: Pair<String, Any?>) = json("type" to type, *properties)

private fun element(value: Any): JsonElement = when (value) {
    is JsonElement -> value
    is String -> JsonPrimitive(value)
    is Number -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    is List<*> -> JsonArray().also { array -> value.forEach { array.add(element(it!!)) } }
    else -> error("Not JSON: $value")
}

internal fun titleOf(modId: String): String = translated("config.$modId.title") ?: FabricLoader.getInstance().getModContainer(modId).getOrNull()?.metadata?.name ?: modId

// I18n would treat a percent sign as a placeholder.
private fun translated(key: String) = Language.getInstance().let { if (it.has(key)) it.getOrDefault(key) else null }

private fun Option<*>.text(suffix: String = "") = translated("config.${config.modId}.$key$suffix")

/** Lays out the options of a mod and keeps their widgets up to date. */
internal class ConfigPage(
    private val window: Window, private val modId: String?, private val access: ServerAccess,
    private val values: Map<Option<*>, Any>, private val onChange: (Option<*>, Any) -> Unit, private val onProblem: (String?) -> Unit
) {

    private val listeners = ArrayList<() -> Unit>()

    fun show() {
        val content = ArrayList<JsonObject>()
        if (modId == null) content += note("$MOD_ID.empty") else {
            content += widget("label", "text" to titleOf(modId), "size" to 22)
            val client = ConfigRegistry.find(modId, ConfigSide.CLIENT)
            val server = ConfigRegistry.find(modId, ConfigSide.SERVER)
            if (client != null) content += sections(client)
            if (server != null) when (access) {
                ServerAccess.OPEN -> content += sections(server)
                ServerAccess.LOADING -> {}
                ServerAccess.LOCKED -> content += note("$MOD_ID.server.locked")
                ServerAccess.MISSING -> content += note("$MOD_ID.server.missing")
            }
        }
        window.setContent("page", widget("scroll", "padding" to 8, "gap" to 10, "children" to content))
        listeners.forEach { it() }
    }

    private fun note(key: String) = widget("label", "text" to I18n.get(key), "color" to "on_surface_variant")

    private fun sections(config: Config) = config.options.groupBy { it.section }.flatMap { (section, options) ->
        val side = I18n.get("$MOD_ID.${config.side.name.lowercase()}")
        val name = if (section.isEmpty()) side else "$side · ${translated("config.${config.modId}.$section") ?: section}"
        val rows = options.flatMap { listOf(widget("separator"), row(it)) }.drop(1)
        listOf(widget("label", "text" to name, "color" to "accent", "size" to 13), widget("group", "padding" to 12, "gap" to 10, "children" to rows))
    }

    private fun <T : Any> row(option: Option<T>): JsonObject {
        val texts = listOfNotNull(
            widget("label", "text" to nameOf(option)),
            option.text(".description")?.let { widget("label", "text" to it, "size" to 12, "color" to "on_surface_variant") }
        )
        val id = idOf(option)
        val control = controlOf(option)
        val reset = widget("button", "id" to "$id.reset", "variant" to "text", "size" to 12, "text" to I18n.get("$MOD_ID.reset"), "visible" to (values[option] != option.default))
        listeners += {
            window.onClick("$id.reset") {
                change(option, option.default)
                control.show(option.default)
            }
        }
        return widget("row", "gap" to 8, "children" to listOf(widget("column", "weight" to 1, "gap" to 2, "children" to texts), reset) + control.widgets)
    }

    private fun nameOf(option: Option<*>) = option.text() ?: option.key

    private fun idOf(option: Option<*>) = "${option.config.side.name.lowercase()}.${option.key}"

    private fun change(option: Option<*>, value: Any) {
        onChange(option, value)
        window.setVisible("${idOf(option)}.reset", value != option.default)
    }

    /** @property show shows a value set by code */
    private class Control<T>(val widgets: List<JsonObject>, val show: (T) -> Unit)

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> controlOf(option: Option<T>): Control<T> {
        val value = values.getValue(option)
        val id = idOf(option)
        return when (val kind = option.kind) {
            ToggleKind -> {
                onChange(id) { change(option, it) }
                Control<Boolean>(listOf(widget("switch", "id" to id, "value" to value))) { window[id] = it }
            }
            is SteppedKind<*> -> number(option, kind as SteppedKind<T>, value as T)
            is TextKind -> {
                onChange(id) { change(option, it) }
                Control<String>(listOf(widget("text_field", "id" to id, "width" to 200, "max_length" to kind.maxLength, "value" to value))) { window[id] = it }
            }
            is ChoiceKind<*> -> {
                val items = kind.values.keys.map { json("value" to it, "text" to (option.text(".$it") ?: it)) }
                onChange(id) { change(option, kind.values.getValue(it as String)) }
                Control<Enum<*>>(listOf(widget("combo_box", "id" to id, "width" to 200, "value" to (value as Enum<*>).name.lowercase(), "items" to items))) { window[id] = it.name.lowercase() }
            }
            ColorKind -> pick(option as Option<Int>, value as Int, ::swatch) { current, onPick ->
                val dialog = Dialogs.createColorSelectDialog(nameOf(option))
                dialog.initial = current
                dialog.show { color -> color?.let { onPick(it and 0xFFFFFF) } }
            }
            is ItemKind -> {
                val show = { item: ResourceLocation -> widget("label", "text" to (BuiltInRegistries.ITEM.getOptional(item).getOrNull()?.description?.string ?: item.toString())) }
                pick(option as Option<ResourceLocation>, value as ResourceLocation, show) { current, onPick ->
                    val dialog = Dialogs.createItemSelectDialog(nameOf(option), kind.type)
                    dialog.initial = BuiltInRegistries.ITEM.getOptional(current).getOrNull()
                    dialog.show { item -> item?.let { onPick(BuiltInRegistries.ITEM.getKey(it)) } }
                }
            }
        } as Control<T>
    }

    private fun <T : Any> pick(option: Option<T>, value: T, preview: (T) -> JsonObject, ask: (T, (T) -> Unit) -> Unit): Control<T> {
        val id = idOf(option)
        val show = { new: T -> window.setContent("$id.preview", preview(new)) }
        listeners += {
            show(value)
            window.onClick("$id.pick") {
                @Suppress("UNCHECKED_CAST")
                ask(values.getValue(option) as T) {
                    change(option, it)
                    show(it)
                }
            }
        }
        return Control(listOf(widget("panel", "id" to "$id.preview", "weight" to 0), widget("button", "id" to "$id.pick", "text" to I18n.get("$MOD_ID.pick"))), show)
    }

    private fun swatch(color: Int): JsonObject {
        val brightness = (color shr 16 and 0xFF) * 299 + (color shr 8 and 0xFF) * 587 + (color and 0xFF) * 114
        return widget("label", "text" to ColorKind.format(color), "size" to 12, "background" to ColorKind.format(color), "color" to if (brightness > 128_000) "#000000" else "#FFFFFF")
    }

    private fun <T : Any> number(option: Option<T>, kind: SteppedKind<T>, value: T): Control<T> {
        val id = idOf(option)
        if (kind.steps > MAX_SLIDER_STEPS) {
            onChange(id) { text ->
                try {
                    change(option, kind.parse(text as String).also(kind::check))
                    onProblem(null)
                } catch (_: IllegalArgumentException) {
                    onProblem(I18n.get("$MOD_ID.range", nameOf(option), kind.format(kind.lowest), kind.format(kind.highest)))
                }
            }
            return Control(listOf(widget("text_field", "id" to id, "width" to 120, "value" to kind.format(value)))) { window[id] = kind.format(it) }
        }
        onChange(id) {
            val new = kind.at(it as Int)
            change(option, new)
            window.setText("$id.value", kind.format(new))
        }
        val widgets = listOf(
            widget("slider", "id" to id, "width" to 160, "max" to kind.steps, "value" to kind.stepOf(value)),
            widget("label", "id" to "$id.value", "width" to 36, "text" to kind.format(value))
        )
        return Control(widgets) {
            window[id] = kind.stepOf(it)
            window.setText("$id.value", kind.format(it))
        }
    }

    private fun onChange(id: String, listener: (Any) -> Unit) {
        listeners += { window.onChange(id, listener) }
    }

    private companion object {
        const val MAX_SLIDER_STEPS = 100
    }
}
