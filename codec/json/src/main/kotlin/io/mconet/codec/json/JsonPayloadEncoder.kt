// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.PayloadEncoder

/**
 * Encodes the JSON value inside an erased payload.
 *
 * [encode] writes only [ErasedRuntimeValue.value]. The type id and schema id
 * stay outside the bytes. Object members are written in their stored order.
 * A value that is not a [JsonValue] is a serialization failure and is not
 * copied into the failure text.
 */
class JsonPayloadEncoder : PayloadEncoder {
    /**
     * Identity of the JSON payload encoder.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = "json-payload-encoder",
            version = "1.0.0",
            capabilities = setOf(OpenIdentifier.of("codec.json.encode")),
            source = ComponentDescriptor.BUILTIN,
            requestTypeId = OpenIdentifier.of("json.value"),
            responseTypeId = OpenIdentifier.of("codec.bytes"),
        )

    /**
     * Returns the UTF-8 JSON text of [value]'s JSON value.
     */
    override suspend fun encode(value: ErasedRuntimeValue): ImmutableBytes {
        // Only a JSON value is written. The type id and schema id are not fields of that value.
        val json = value.value as? JsonValue ?: throw ModelInteractionException(serializationFailure())
        return ImmutableBytes.copyOf(JsonTextWriter().write(json).encodeToByteArray())
    }
}

/**
 * Returns the failure used when a payload value is not JSON.
 */
private fun serializationFailure(): ModelInteractionError {
    // The message is fixed so the rejected value cannot appear in it.
    return ModelInteractionError(
        code = ModelInteractionErrorCodes.SERIALIZATION,
        category = ErrorCategory.serialization,
        phase = InteractionPhase.encoding,
        message = "The payload value cannot be encoded as JSON.",
    )
}

/**
 * Writes one [JsonValue] as compact JSON text.
 *
 * Object members are appended in list order. No extra space is inserted.
 */
private class JsonTextWriter {
    private val text = StringBuilder()

    /**
     * Returns the JSON text for [value].
     */
    fun write(value: JsonValue): String {
        // The buffer receives one value and is then returned as text.
        append(value)
        return text.toString()
    }

    /**
     * Appends [value] in its JSON form.
     */
    private fun append(value: JsonValue) {
        // Each form has one spelling. Numbers use the canonical decimal already stored.
        when (value) {
            JsonValue.Null -> text.append("null")
            is JsonValue.BooleanValue -> text.append(if (value.value) "true" else "false")
            is JsonValue.NumberValue -> text.append(value.canonical)
            is JsonValue.StringValue -> appendString(value.value)
            is JsonValue.ArrayValue -> appendArray(value.values)
            is JsonValue.ObjectValue -> appendObject(value.members)
        }
    }

    /**
     * Appends a JSON string for [value].
     */
    private fun appendString(value: String) {
        // Quotes and controls are escaped. Other characters stay in the text and become UTF-8 later.
        text.append('"')
        value.forEach { character -> appendStringCharacter(character) }
        text.append('"')
    }

    /**
     * Appends one string character, escaped when JSON requires it.
     */
    private fun appendStringCharacter(character: Char) {
        // The short escapes cover the named controls. Other controls use a four-digit unit.
        val escaped =
            when (character) {
                '"' -> "\\\""
                '\\' -> "\\\\"
                '\b' -> "\\b"
                '\u000C' -> "\\f"
                '\n' -> "\\n"
                '\r' -> "\\r"
                '\t' -> "\\t"
                else -> null
            }
        if (escaped != null) {
            text.append(escaped)
        } else if (character.code < CONTROL_CHARACTER_LIMIT) {
            text.append("\\u")
            text.append(character.code.toString(HEX_RADIX).padStart(HEX_DIGIT_COUNT, '0'))
        } else {
            text.append(character)
        }
    }

    /**
     * Appends a JSON array in element order.
     */
    private fun appendArray(values: List<JsonValue>) {
        // Element order is the list order. An empty list is `[]`.
        text.append('[')
        values.forEachIndexed { index, value ->
            if (index > 0) {
                text.append(',')
            }
            append(value)
        }
        text.append(']')
    }

    /**
     * Appends a JSON object in stored member order.
     */
    private fun appendObject(members: List<Pair<String, JsonValue>>) {
        // The stored order is the insertion order. A repeated name is already collapsed.
        text.append('{')
        members.forEachIndexed { index, (name, value) ->
            if (index > 0) {
                text.append(',')
            }
            appendString(name)
            text.append(':')
            append(value)
        }
        text.append('}')
    }
}

/**
 * First code unit that must be written as an escape inside a JSON string.
 */
private const val CONTROL_CHARACTER_LIMIT: Int = 0x20

/**
 * Radix used to render a control character as hexadecimal.
 */
private const val HEX_RADIX: Int = 16

/**
 * Number of digits in one `\u` escape.
 */
private const val HEX_DIGIT_COUNT: Int = 4
