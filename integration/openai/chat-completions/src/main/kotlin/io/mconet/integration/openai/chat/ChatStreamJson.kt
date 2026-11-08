// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.JsonValue

/**
 * Parses one JSON object from [text].
 *
 * A repeated name keeps its first position and takes the later value. The
 * failure does not quote [text]. Text that is not one JSON object is rejected.
 */
internal fun parseChatStreamObject(text: String): JsonValue.ObjectValue {
    val value =
        try {
            ChatStreamJson(text).readDocument()
        } catch (_: ChatStreamFormatException) {
            null
        }
    if (value !is JsonValue.ObjectValue) {
        streamInvalidPayload()
    }
    return value
}

/**
 * Marker raised when JSON text is not one legal value.
 *
 * The marker has no message, so it cannot carry the source text.
 */
internal class ChatStreamFormatException : Exception()

/**
 * Reads one JSON document from its original text.
 */
private class ChatStreamJson(
    private val text: String,
) {
    private var index: Int = 0

    /**
     * Returns the single value in the text.
     *
     * Leading and trailing whitespace are allowed. Another value after the
     * first one is rejected.
     */
    fun readDocument(): JsonValue {
        skipWs()
        val value = readValue()
        skipWs()
        if (index != text.length) {
            fail()
        }
        return value
    }

    /**
     * Returns the value at the current position.
     */
    private fun readValue(): JsonValue {
        skipWs()
        val character = text.getOrNull(index) ?: fail()
        if (character == '{') {
            return readObject()
        }
        if (character == '[') {
            return readArray()
        }
        if (character == '"') {
            return JsonValue.StringValue(readString())
        }
        if (character == 't') {
            return word("true", JsonValue.BooleanValue(true))
        }
        if (character == 'f') {
            return word("false", JsonValue.BooleanValue(false))
        }
        if (character == 'n') {
            return word("null", JsonValue.Null)
        }
        if (character == '-' || character.isDigit()) {
            return readNumber()
        }
        fail()
    }

    /**
     * Returns [value] when the text continues with [expected].
     */
    private fun word(
        expected: String,
        value: JsonValue,
    ): JsonValue {
        if (!text.startsWith(expected, index)) {
            fail()
        }
        index += expected.length
        return value
    }

    /**
     * Returns an object. A repeated name replaces the earlier value.
     */
    private fun readObject(): JsonValue.ObjectValue {
        index += 1
        val members = ArrayList<Pair<String, JsonValue>>()
        var closed = false
        skipWs()
        if (text.getOrNull(index) == '}') {
            index += 1
            closed = true
        }
        while (!closed) {
            if (text.getOrNull(index) != '"') {
                fail()
            }
            val name = readString()
            skipWs()
            if (text.getOrNull(index) != ':') {
                fail()
            }
            index += 1
            members.add(name to readValue())
            skipWs()
            val delimiter = text.getOrNull(index)
            if (delimiter == ',') {
                index += 1
                skipWs()
            } else if (delimiter == '}') {
                index += 1
                closed = true
            } else {
                fail()
            }
        }
        return JsonValue.ObjectValue.of(members)
    }

    /**
     * Returns an array in source order.
     */
    private fun readArray(): JsonValue.ArrayValue {
        index += 1
        val values = ArrayList<JsonValue>()
        var closed = false
        skipWs()
        if (text.getOrNull(index) == ']') {
            index += 1
            closed = true
        }
        while (!closed) {
            values.add(readValue())
            skipWs()
            val delimiter = text.getOrNull(index)
            if (delimiter == ',') {
                index += 1
            } else if (delimiter == ']') {
                index += 1
                closed = true
            } else {
                fail()
            }
        }
        return JsonValue.ArrayValue.of(values)
    }

    /**
     * Returns the string that starts at the current quote.
     *
     * Escapes are decoded. A control character written without an escape is
     * rejected.
     */
    private fun readString(): String {
        index += 1
        val decoded = StringBuilder()
        var closed = false
        while (!closed) {
            val character = text.getOrNull(index) ?: fail()
            index += 1
            if (character == '"') {
                closed = true
            } else if (character == '\\') {
                decoded.append(escape())
            } else if (character < ' ') {
                fail()
            } else {
                decoded.append(character)
            }
        }
        return decoded.toString()
    }

    /**
     * Returns the character selected by the escape at the current position.
     */
    private fun escape(): Char {
        val character = text.getOrNull(index) ?: fail()
        index += 1
        if (character == 'u') {
            var code = 0
            repeat(HEX_DIGITS) {
                val hex = text.getOrNull(index) ?: fail()
                index += 1
                val digit = hex.digitToIntOrNull(HEX_RADIX) ?: fail()
                code = code * HEX_RADIX + digit
            }
            return code.toChar()
        }
        return when (character) {
            '"', '\\', '/' -> character
            'b' -> '\b'
            'f' -> '\u000C'
            'n' -> '\n'
            'r' -> '\r'
            't' -> '\t'
            else -> fail()
        }
    }

    /**
     * Returns the number that starts at the current position.
     *
     * The literal is stored in the domain's canonical form. A leading zero or
     * a negative zero is rejected.
     */
    private fun readNumber(): JsonValue.NumberValue {
        val start = index
        if (text.getOrNull(index) == '-') {
            index += 1
        }
        if (!takeDigits()) {
            fail()
        }
        if (text.getOrNull(index) == '.') {
            index += 1
            if (!takeDigits()) {
                fail()
            }
        }
        val marker = text.getOrNull(index)
        if (marker == 'e' || marker == 'E') {
            index += 1
            val sign = text.getOrNull(index)
            if (sign == '+' || sign == '-') {
                index += 1
            }
            if (!takeDigits()) {
                fail()
            }
        }
        return try {
            JsonValue.NumberValue.of(text.substring(start, index))
        } catch (_: IllegalArgumentException) {
            fail()
        }
    }

    /**
     * Advances across one or more decimal digits.
     */
    private fun takeDigits(): Boolean {
        val start = index
        while (text.getOrNull(index)?.isDigit() == true) {
            index += 1
        }
        return index > start
    }

    /**
     * Advances across spaces, tabs, and line breaks.
     */
    private fun skipWs() {
        while (true) {
            val character = text.getOrNull(index) ?: return
            val horizontal = character == ' ' || character == '\t'
            val vertical = character == '\n' || character == '\r'
            if (!horizontal && !vertical) {
                return
            }
            index += 1
        }
    }

    /**
     * Rejects the text without copying it into the marker.
     */
    private fun fail(): Nothing = throw ChatStreamFormatException()

    private companion object {
        const val HEX_DIGITS: Int = 4
        const val HEX_RADIX: Int = 16
    }
}
