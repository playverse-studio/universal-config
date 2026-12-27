package io.github.playverse.config

import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import net.minecraft.ResourceLocationException
import net.minecraft.resources.ResourceLocation
import java.math.MathContext
import kotlin.math.roundToInt

/** What values an option takes and how they are written. Everything throws [IllegalArgumentException] for a bad value. */
internal sealed interface Kind<T : Any> {

    fun read(json: JsonElement): T

    /** Reads what a player typed in a command. */
    fun parse(text: String): T = read(JsonPrimitive(text))

    fun write(value: T): JsonElement

    fun check(value: T) {}

    val suggestions: List<String> get() = emptyList()
}

private fun JsonElement.primitive() = requireNotNull(this as? JsonPrimitive) { "Not a single value: $this" }

internal object ToggleKind : Kind<Boolean> {

    override fun read(json: JsonElement) = requireNotNull(json.primitive().asString.toBooleanStrictOrNull()) { "Not true or false: $json" }

    override fun write(value: Boolean) = JsonPrimitive(value)

    override val suggestions = listOf("true", "false")
}

/** Numbers that a slider can show by counting steps. */
internal sealed interface SteppedKind<T : Any> : Kind<T> {

    val lowest: T

    val highest: T

    val steps: Int

    fun at(step: Int): T

    fun stepOf(value: T): Int

    fun format(value: T): String
}

internal class NumberKind(val min: Int, val max: Int, val step: Int) : SteppedKind<Int> {

    init {
        require(min < max && step > 0) { "Invalid range: $min to $max by $step" }
    }

    override val lowest get() = min
    override val highest get() = max
    override val steps get() = ((max.toLong() - min) / step).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    override fun at(step: Int) = min + step * this.step

    override fun stepOf(value: Int) = ((value.toLong() - min) / step).toInt()

    override fun format(value: Int) = value.toString()

    override fun read(json: JsonElement) = requireNotNull(json.primitive().asString.toIntOrNull()) { "Not a whole number: $json" }

    override fun write(value: Int) = JsonPrimitive(value)

    override fun check(value: Int) = require(value in min..max) { "$value is not between $min and $max" }
}

internal class DecimalKind(val min: Double, val max: Double, val step: Double) : SteppedKind<Double> {

    init {
        require(min < max && step > 0) { "Invalid range: $min to $max by $step" }
    }

    override val lowest get() = min
    override val highest get() = max
    override val steps get() = ((max - min) / step).roundToInt()

    // Without rounding, 0.1 * 3 would be saved as 0.30000000000000004.
    override fun at(step: Int) = (min + step * this.step).coerceAtMost(max).toBigDecimal().round(MathContext(12)).toDouble()

    override fun stepOf(value: Double) = ((value - min) / step).roundToInt()

    override fun format(value: Double): String = value.toBigDecimal().stripTrailingZeros().toPlainString()

    override fun read(json: JsonElement) = requireNotNull(json.primitive().asString.toDoubleOrNull()) { "Not a number: $json" }

    override fun write(value: Double) = JsonPrimitive(value)

    override fun check(value: Double) = require(value in min..max) { "$value is not between $min and $max" }
}

internal class TextKind(val maxLength: Int) : Kind<String> {

    override fun read(json: JsonElement): String = json.primitive().asString

    override fun write(value: String) = JsonPrimitive(value)

    override fun check(value: String) = require(value.length <= maxLength) { "Longer than $maxLength characters" }
}

internal class ChoiceKind<E : Enum<E>>(type: Class<E>) : Kind<E> {

    val values = type.enumConstants.associateBy(::nameOf)

    fun nameOf(value: E) = value.name.lowercase()

    override fun read(json: JsonElement) = requireNotNull(values[json.primitive().asString.lowercase()]) { "$json is not one of ${values.keys.joinToString()}" }

    override fun write(value: E) = JsonPrimitive(nameOf(value))

    override val suggestions get() = values.keys.toList()
}

internal object ColorKind : Kind<Int> {

    private val PATTERN = Regex("#?[0-9a-fA-F]{6}")

    fun format(value: Int) = "#%06X".format(value)

    override fun read(json: JsonElement): Int {
        val text = json.primitive().asString
        require(PATTERN.matches(text)) { "$json is not a color like #7FE3A1" }
        return text.removePrefix("#").toInt(16)
    }

    override fun write(value: Int) = JsonPrimitive(format(value))

    override fun check(value: Int) = require(value in 0..0xFFFFFF) { "Not a color: $value" }
}

internal class ItemKind(val type: String?) : Kind<ResourceLocation> {

    override fun read(json: JsonElement): ResourceLocation = try {
        ResourceLocation.parse(json.primitive().asString)
    } catch (e: ResourceLocationException) {
        throw IllegalArgumentException(e.message, e)
    }

    override fun write(value: ResourceLocation) = JsonPrimitive(value.toString())
}
