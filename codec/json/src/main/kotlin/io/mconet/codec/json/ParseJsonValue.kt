// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.ErrorCategory
import io.mconet.core.domain.InteractionPhase
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionError
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ProcessingResult

/**
 * Parses one JSON text into a [JsonValue].
 *
 * Objects keep the position of a name's first occurrence and replace that
 * value when the name is repeated. Numbers use the domain canonical decimal.
 * Negative zero, non-finite numbers, and text that is not one JSON value
 * become a deserialization failure. The failure does not quote [text].
 */
fun parseJsonValue(text: String): ProcessingResult<JsonValue> {
    // The parser rejects the text by throwing a marker that carries no source.
    val value =
        try {
            JsonTextParser(JsonCursor(text)).readValue()
        } catch (_: JsonTextException) {
            null
        }
    return if (value == null) {
        deserializationFailure()
    } else {
        ProcessingResult.Success(value)
    }
}

/**
 * Returns the failure used when JSON text cannot be decoded.
 */
private fun deserializationFailure(): ProcessingResult<JsonValue> {
    // The message is fixed so the source text cannot appear in it.
    return ProcessingResult.Failure(
        ModelInteractionError(
            code = ModelInteractionErrorCodes.DESERIALIZATION,
            category = ErrorCategory.deserialization,
            phase = InteractionPhase.decoding,
            message = "The JSON text cannot be decoded.",
        ),
    )
}

/**
 * Marker raised when JSON text is not one legal value.
 *
 * The marker has no message, so it cannot carry the source text.
 */
private class JsonTextException : Exception()

/**
 * Position in one JSON text.
 *
 * [fail] raises a marker that does not contain the text.
 */
private class JsonCursor(
    private val text: String,
) {
    /** Index of the next character. */
    var index: Int = 0

    /**
     * Returns the current character, or `null` at the end.
     */
    fun current(): Char? {
        // The end of the text is absence, not a substitute character.
        return text.getOrNull(index)
    }

    /**
     * Advances past [character], or rejects the text.
     */
    fun consume(character: Char) {
        // A missing delimiter ends the value. It is not repaired.
        if (current() != character) {
            fail()
        }
        index += 1
    }

    /**
     * Advances past spaces, tabs, and line breaks.
     */
    fun skipWhitespace() {
        // JSON whitespace is only these four characters.
        while (isJsonWhitespace(current())) {
            index += 1
        }
    }

    /**
     * Rejects the text without describing it.
     */
    fun fail(): Nothing {
        // The marker carries no source text.
        throw JsonTextException()
    }

    /**
     * Returns whether [prefix] starts at the current index.
     */
    fun startsWith(prefix: String): Boolean {
        // The comparison does not skip whitespace inside the prefix.
        return text.startsWith(prefix, index)
    }

    /**
     * Returns the slice from [start] to the current index.
     */
    fun slice(start: Int): String {
        // The slice is the literal just consumed. It is not rewritten here.
        return text.substring(start, index)
    }
}

/**
 * Reads one JSON value from a cursor.
 *
 * The reader accepts one value and optional surrounding whitespace. Numbers
 * go through the domain factory, so negative zero and a non-finite literal
 * are rejected with the other illegal text.
 */
private class JsonTextParser(
    private val cursor: JsonCursor,
) {
    /**
     * Returns the single JSON value in the cursor's text.
     */
    fun readValue(): JsonValue {
        // Whitespace may surround the value. Another value or a trailing token is not accepted.
        cursor.skipWhitespace()
        if (cursor.current() == null) {
            cursor.fail()
        }
        val value = parseValue()
        cursor.skipWhitespace()
        if (cursor.current() != null) {
            cursor.fail()
        }
        return value
    }

    /**
     * Returns the value that starts at the current character.
     */
    private fun parseValue(): JsonValue {
        // Each opening character selects one JSON form. There is no second spelling.
        val next = cursor.current()
        return when {
            next == '{' -> parseObject()
            next == '[' -> parseArray()
            next == '"' -> JsonValue.StringValue(JsonStringReader(cursor).read())
            next == 't' -> parseLiteral("true", JsonValue.BooleanValue(true))
            next == 'f' -> parseLiteral("false", JsonValue.BooleanValue(false))
            next == 'n' -> parseLiteral("null", JsonValue.Null)
            next == '-' || next in '0'..'9' -> JsonNumberReader(cursor).read()
            else -> cursor.fail()
        }
    }

    /**
     * Returns an object, collapsing repeated names onto their first position.
     */
    private fun parseObject(): JsonValue.ObjectValue {
        // Members are collected in source order. The domain object keeps the first position.
        cursor.consume('{')
        cursor.skipWhitespace()
        val members = mutableListOf<Pair<String, JsonValue>>()
        if (cursor.current() != '}') {
            readMembers(members)
        }
        cursor.consume('}')
        return JsonValue.ObjectValue.of(members)
    }

    /**
     * Appends object members until the closing brace.
     */
    private fun readMembers(members: MutableList<Pair<String, JsonValue>>) {
        // A trailing comma is not an empty member.
        while (true) {
            val name = JsonStringReader(cursor).read()
            cursor.skipWhitespace()
            cursor.consume(':')
            members += name to parseValue()
            cursor.skipWhitespace()
            val separator = cursor.current() ?: cursor.fail()
            if (separator == '}') {
                return
            }
            if (separator != ',') {
                cursor.fail()
            }
            cursor.consume(',')
            cursor.skipWhitespace()
            if (cursor.current() == '}') {
                cursor.fail()
            }
        }
    }

    /**
     * Returns an array in source order.
     */
    private fun parseArray(): JsonValue.ArrayValue {
        // A trailing comma is not an empty element.
        cursor.consume('[')
        cursor.skipWhitespace()
        val values = mutableListOf<JsonValue>()
        if (cursor.current() != ']') {
            readElements(values)
        }
        cursor.consume(']')
        return JsonValue.ArrayValue.of(values)
    }

    /**
     * Appends array elements until the closing bracket.
     */
    private fun readElements(values: MutableList<JsonValue>) {
        // A comma must be followed by another element.
        while (true) {
            values += parseValue()
            cursor.skipWhitespace()
            val separator = cursor.current() ?: cursor.fail()
            if (separator == ']') {
                return
            }
            if (separator != ',') {
                cursor.fail()
            }
            cursor.consume(',')
            cursor.skipWhitespace()
            if (cursor.current() == ']') {
                cursor.fail()
            }
        }
    }

    /**
     * Returns [value] when the current text starts with [keyword].
     */
    private fun parseLiteral(
        keyword: String,
        value: JsonValue,
    ): JsonValue {
        // The keyword must be complete. A longer token is left for the trailing-text check.
        if (!cursor.startsWith(keyword)) {
            cursor.fail()
        }
        cursor.index += keyword.length
        return value
    }
}

/**
 * Reads one JSON string from [cursor].
 */
private class JsonStringReader(
    private val cursor: JsonCursor,
) {
    /**
     * Returns the decoded characters.
     */
    fun read(): String {
        // Raw control characters are illegal. Escapes are decoded before the value is stored.
        cursor.consume('"')
        val decoded = StringBuilder()
        while (cursor.current() != null && cursor.current() != '"') {
            val character = cursor.current() ?: cursor.fail()
            if (character == '\\') {
                decoded.append(readEscape())
            } else if (character.code < CONTROL_CHARACTER_LIMIT) {
                cursor.fail()
            } else {
                decoded.append(character)
                cursor.index += 1
            }
        }
        cursor.consume('"')
        return decoded.toString()
    }

    /**
     * Returns the text represented by the escape at the current backslash.
     */
    private fun readEscape(): String {
        // The backslash is consumed here. An unknown marker is not copied through.
        cursor.consume('\\')
        val marker = cursor.current() ?: cursor.fail()
        cursor.index += 1
        val escaped =
            when (marker) {
                '"', '\\', '/' -> marker.toString()
                'b' -> "\b"
                'f' -> "\u000C"
                'n' -> "\n"
                'r' -> "\r"
                't' -> "\t"
                'u' -> readUnicodeEscape()
                else -> null
            }
        return escaped ?: cursor.fail()
    }

    /**
     * Returns the character or pair represented by a `\u` escape.
     */
    private fun readUnicodeEscape(): String {
        // A high surrogate followed by a low surrogate is one code point. A lone unit stays as written.
        val unit = readHexUnit()
        val paired = pairedSurrogate(unit)
        return paired ?: unit.toChar().toString()
    }

    /**
     * Returns the paired code point when [unit] starts a surrogate pair.
     */
    private fun pairedSurrogate(unit: Int): String? {
        // An absent or illegal continuation leaves the first unit unchanged.
        var paired: String? = null
        if (unit in HIGH_SURROGATE_START..HIGH_SURROGATE_END && cursor.startsWith("\\u")) {
            val saved = cursor.index
            cursor.index += 2
            val low = readHexUnit()
            if (low in LOW_SURROGATE_START..LOW_SURROGATE_END) {
                paired = Character.toString(Character.toCodePoint(unit.toChar(), low.toChar()))
            } else {
                cursor.index = saved
            }
        }
        return paired
    }

    /**
     * Returns the next four hexadecimal digits as a code unit.
     */
    private fun readHexUnit(): Int {
        // Four digits are required. A short or non-hex escape is not a character.
        var unit = 0
        repeat(HEX_DIGIT_COUNT) {
            val digit = hexValue(cursor.current() ?: cursor.fail()) ?: cursor.fail()
            unit = (unit shl HEX_SHIFT) + digit
            cursor.index += 1
        }
        return unit
    }
}

/**
 * Reads one JSON number from [cursor].
 */
private class JsonNumberReader(
    private val cursor: JsonCursor,
) {
    /**
     * Returns the canonical number that starts at the current character.
     */
    fun read(): JsonValue.NumberValue {
        // The literal is sliced exactly. The domain factory rejects negative zero and a non-finite value.
        val start = cursor.index
        if (cursor.current() == '-') {
            cursor.index += 1
        }
        consumeInteger()
        if (cursor.current() == '.') {
            cursor.index += 1
            consumeDigits(required = true)
        }
        if (cursor.current() == 'e' || cursor.current() == 'E') {
            cursor.index += 1
            if (cursor.current() == '+' || cursor.current() == '-') {
                cursor.index += 1
            }
            consumeDigits(required = true)
        }
        return JsonValue.NumberValue.parse(cursor.slice(start)) ?: cursor.fail()
    }

    /**
     * Consumes the integer part of a JSON number.
     */
    private fun consumeInteger() {
        // A leading zero stands alone. Another integer digit makes the literal illegal.
        val first = cursor.current() ?: cursor.fail()
        if (first == '0') {
            cursor.index += 1
            return
        }
        if (first !in '1'..'9') {
            cursor.fail()
        }
        cursor.index += 1
        consumeDigits(required = false)
    }

    /**
     * Consumes decimal digits.
     *
     * When [required] is true, at least one digit must be present.
     */
    private fun consumeDigits(required: Boolean) {
        // Digits end at the first other character. A required run cannot be empty.
        val start = cursor.index
        while (cursor.current() in '0'..'9') {
            cursor.index += 1
        }
        if (required && cursor.index == start) {
            cursor.fail()
        }
    }
}

/**
 * Returns whether [character] is JSON whitespace.
 */
private fun isJsonWhitespace(character: Char?): Boolean {
    // The four characters are the JSON whitespace set. Other spacing is not skipped.
    if (character == ' ' || character == '\t') {
        return true
    }
    return character == '\n' || character == '\r'
}

/**
 * Returns the numeric value of a hexadecimal [character], or `null`.
 */
private fun hexValue(character: Char): Int? {
    // Both cases are accepted. Any other character is not a hex digit.
    return when (character) {
        in '0'..'9' -> character - '0'
        in 'a'..'f' -> character - 'a' + HEX_LETTER_OFFSET
        in 'A'..'F' -> character - 'A' + HEX_LETTER_OFFSET
        else -> null
    }
}

/**
 * First code unit that must be written as an escape inside a JSON string.
 */
private const val CONTROL_CHARACTER_LIMIT: Int = 0x20

/**
 * Number of digits in one `\u` escape.
 */
private const val HEX_DIGIT_COUNT: Int = 4

/**
 * Bit width of one hexadecimal digit.
 */
private const val HEX_SHIFT: Int = 4

/**
 * Decimal value of the hex digit `a`.
 */
private const val HEX_LETTER_OFFSET: Int = 10

/**
 * First UTF-16 high-surrogate code unit.
 */
private const val HIGH_SURROGATE_START: Int = 0xD800

/**
 * Last UTF-16 high-surrogate code unit.
 */
private const val HIGH_SURROGATE_END: Int = 0xDBFF

/**
 * First UTF-16 low-surrogate code unit.
 */
private const val LOW_SURROGATE_START: Int = 0xDC00

/**
 * Last UTF-16 low-surrogate code unit.
 */
private const val LOW_SURROGATE_END: Int = 0xDFFF
