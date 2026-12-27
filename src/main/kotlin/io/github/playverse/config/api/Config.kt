package io.github.playverse.config.api

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import io.github.playverse.config.ChoiceKind
import io.github.playverse.config.ColorKind
import io.github.playverse.config.ConfigRegistry
import io.github.playverse.config.DecimalKind
import io.github.playverse.config.ItemKind
import io.github.playverse.config.Kind
import io.github.playverse.config.NumberKind
import io.github.playverse.config.TextKind
import io.github.playverse.config.ToggleKind
import io.github.playverse.config.UniversalConfig.LOGGER
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.resources.ResourceLocation
import java.io.IOException
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createParentDirectories
import kotlin.io.path.exists
import kotlin.io.path.moveTo
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** Whose settings a [Config] holds. */
enum class ConfigSide {

    /** Settings of one player, kept on their computer. */
    CLIENT,

    /** Settings of the game, kept on the server. Operators can change them from their own client. */
    SERVER
}

/**
 * The settings of a mod, kept in `config/universal/<mod>-<side>.json` and shown in the settings window.
 *
 * Create it once, when the mod is initialized, and add its options right away:
 *
 * ```kotlin
 * object HudConfig : Config("my_mod", ConfigSide.CLIENT) {
 *     var isEnabled by toggle("hud.enabled", true)
 *     val size by number("hud.size", 100, 50, 200, 10)
 * }
 * ```
 *
 * The key of an option is its name, or `<section>.<name>` to group options. The window shows these translations:
 * `config.<mod>.<key>` for the name of an option, `config.<mod>.<key>.description` for the text below it,
 * `config.<mod>.<section>` for a section and `config.<mod>.title` for the mod, which is the name of the mod by default.
 *
 * @property modId the ID of the mod
 * @throws IllegalArgumentException if the mod already has a config for this side
 */
open class Config(val modId: String, val side: ConfigSide) {

    private val file = FabricLoader.getInstance().configDir.resolve("universal/$modId-${side.name.lowercase()}.json")
    private val mutableOptions = CopyOnWriteArrayList<Option<*>>()
    private var json = read()

    /** The options in the order they were added. */
    val options: List<Option<*>> = Collections.unmodifiableList(mutableOptions)

    init {
        ConfigRegistry.add(this)
    }

    /** Adds an option that is on or off. */
    fun toggle(key: String, default: Boolean): Option<Boolean> = add(key, default, ToggleKind)

    /** Adds a whole number from [min] to [max]. The window only offers every [step]th number. */
    @JvmOverloads
    fun number(key: String, default: Int, min: Int, max: Int, step: Int = 1): Option<Int> = add(key, default, NumberKind(min, max, step))

    /** Adds a number from [min] to [max]. The window only offers multiples of [step] above [min]. */
    @JvmOverloads
    fun decimal(key: String, default: Double, min: Double, max: Double, step: Double = 0.1): Option<Double> = add(key, default, DecimalKind(min, max, step))

    /** Adds a line of text. */
    @JvmOverloads
    fun text(key: String, default: String, maxLength: Int = 256): Option<String> = add(key, default, TextKind(maxLength))

    /** Adds a choice between the constants of an enum. Their names are translated with `config.<mod>.<key>.<constant in lower case>`. */
    fun <E : Enum<E>> choice(key: String, default: E): Option<E> = add(key, default, ChoiceKind(default.declaringJavaClass))

    /** Adds a color, written as `0xRRGGBB`. */
    fun color(key: String, default: Int): Option<Int> = add(key, default, ColorKind)

    /**
     * Adds the ID of an item. The item may be missing if its mod was removed.
     *
     * @param type which items the window offers: an item tag such as `#minecraft:logs`, or null for all
     */
    @JvmOverloads
    fun item(key: String, default: ResourceLocation, type: String? = null): Option<ResourceLocation> = add(key, default, ItemKind(type))

    /** Reads the file again, for example after it was edited by hand. */
    @Synchronized
    fun reload() {
        json = read()
        options.forEach { it.load(json) }
        save()
    }

    private fun <T : Any> add(key: String, default: T, kind: Kind<T>): Option<T> {
        require(KEY.matches(key)) { "Invalid option key: $key" }
        require(options.none { it.key == key }) { "Option $key of $modId already exists" }
        kind.check(default)
        val option = Option(this, key, default, kind)
        option.load(json)
        mutableOptions += option
        return option
    }

    @Synchronized
    internal fun save() {
        val old = json.deepCopy()
        options.forEach { it.store(json) }
        if (json == old && file.exists()) return
        try {
            file.createParentDirectories()
            val temporary = file.resolveSibling("${file.fileName}.tmp")
            temporary.writeText(GSON.toJson(json))
            temporary.moveTo(file, true)
        } catch (e: IOException) {
            LOGGER.error("Could not save {}", file, e)
        }
    }

    private fun read(): JsonObject {
        if (!file.exists()) return JsonObject()
        try {
            return JsonParser.parseString(file.readText()) as? JsonObject ?: throw JsonParseException("Not a JSON object")
        } catch (e: IOException) {
            LOGGER.error("Could not read {}", file, e)
        } catch (e: JsonParseException) {
            val backup = file.resolveSibling("${file.fileName}.broken")
            LOGGER.error("{} is broken, so the default settings are used. The file is now {}: {}", file, backup.fileName, e.message)
            try {
                file.moveTo(backup, true)
            } catch (e: IOException) {
                LOGGER.error("Could not move {}", file, e)
            }
        }
        return JsonObject()
    }

    private companion object {
        val KEY = Regex("([a-z0-9_]+\\.)?[a-z0-9_]+")
        val GSON = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    }
}
