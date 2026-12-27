package io.github.playverse.config.api

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import io.github.playverse.config.Kind
import io.github.playverse.config.UniversalConfig.LOGGER
import java.util.concurrent.CopyOnWriteArrayList
import java.util.function.Consumer
import kotlin.reflect.KProperty

/**
 * One setting of a [Config]. In Kotlin, a property can delegate to it with `by`.
 *
 * It can be read from any thread.
 *
 * @property key the name in the file, with the section in front if there is one
 */
class Option<T : Any> internal constructor(val config: Config, val key: String, val default: T, internal val kind: Kind<T>) {

    /** The section, or an empty string if there is none. */
    val section: String = key.substringBefore('.', "")

    private val name = key.substringAfter('.')
    private val listeners = CopyOnWriteArrayList<Consumer<T>>()

    @Volatile
    private var current = default

    /**
     * The current value. Setting it saves the file.
     *
     * @throws IllegalArgumentException if the new value is not allowed, such as a number out of range
     */
    var value: T
        get() = current
        set(value) {
            change(value)
            config.save()
        }

    /** Goes back to the [default]. */
    fun reset() {
        value = default
    }

    /** Calls [listener] with every new value, on the thread that changes it. This is the server thread for changes made by an operator. */
    fun onChange(listener: Consumer<T>) {
        listeners += listener
    }

    /** Makes `by` work. */
    @JvmName("getDelegate")
    operator fun getValue(owner: Any?, property: KProperty<*>): T = value

    /** Makes `by` work. */
    @JvmName("setDelegate")
    operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {
        this.value = value
    }

    internal fun change(value: T) {
        kind.check(value)
        if (value == current) return
        current = value
        listeners.forEach { it.accept(value) }
    }

    /** @throws IllegalArgumentException if [json] is not a valid value */
    internal fun changeTo(json: JsonElement) = change(kind.read(json))

    internal fun toJson() = kind.write(current)

    internal fun load(root: JsonObject) {
        val json = (if (section.isEmpty()) root else root.get(section) as? JsonObject)?.get(name)
        val value = try {
            if (json == null) default else kind.read(json).also(kind::check)
        } catch (e: IllegalArgumentException) {
            LOGGER.warn("Using the default for {} of {}: {}", key, config.modId, e.message)
            default
        }
        change(value)
    }

    internal fun store(root: JsonObject) {
        val parent = if (section.isEmpty()) root else root.get(section) as? JsonObject ?: JsonObject().also { root.add(section, it) }
        parent.add(name, toJson())
    }
}
