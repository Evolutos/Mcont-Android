// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ProcessingResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Checks duplicate object names and numbers that JSON cannot retain.
 */
class ParseJsonValueTest {
    /**
     * Keeps the first name position and the last value.
     */
    @Test
    fun keepsTheLastValueForARepeatedName() {
        val parsed = parseJsonValue("{\"a\":1,\"b\":2,\"a\":3}")
        val obj = assertIs<JsonValue.ObjectValue>(assertIs<ProcessingResult.Success<JsonValue>>(parsed).value)

        // The name a stays before b. Its value is the later number.
        assertEquals(listOf("a", "b"), obj.members.map { member -> member.first })
        assertEquals("3", assertIs<JsonValue.NumberValue>(obj["a"]).canonical)
        assertEquals("2", assertIs<JsonValue.NumberValue>(obj["b"]).canonical)
    }

    /**
     * Decodes one object with a string escape and a canonical number.
     */
    @Test
    fun decodesAnObject() {
        val parsed = parseJsonValue("{\"text\":\"a\\\"b\",\"n\":1.0}")
        val obj = assertIs<JsonValue.ObjectValue>(assertIs<ProcessingResult.Success<JsonValue>>(parsed).value)

        // The escape is one quote. The decimal loses a trailing zero that does not change it.
        assertEquals("a\"b", assertIs<JsonValue.StringValue>(obj["text"]).value)
        assertEquals("1", assertIs<JsonValue.NumberValue>(obj["n"]).canonical)
    }

    /**
     * Rejects negative zero and non-finite number text.
     */
    @Test
    fun rejectsNegativeZeroAndNonFiniteNumbers() {
        val rejected = listOf("-0", "-0.0", "Infinity", "-Infinity", "NaN")
        for (text in rejected) {
            // Each failure uses the same record and does not quote the rejected text.
            val failure = assertIs<ProcessingResult.Failure>(parseJsonValue(text))
            assertEquals(ModelInteractionErrorCodes.DESERIALIZATION, failure.error.code)
            assertEquals("The JSON text cannot be decoded.", failure.error.message)
            assertNull(failure.error.cause)
            assertEquals(false, failure.error.message.contains(text))
        }
    }

    /**
     * Rejects an empty body and a truncated value.
     */
    @Test
    fun rejectsTextThatIsNotOneJsonValue() {
        val empty = assertIs<ProcessingResult.Failure>(parseJsonValue(""))
        val truncated = assertIs<ProcessingResult.Failure>(parseJsonValue("{"))

        // Both are deserialization failures. The truncated brace is not copied into the message.
        assertEquals("The JSON text cannot be decoded.", empty.error.message)
        assertEquals("The JSON text cannot be decoded.", truncated.error.message)
        assertEquals(false, truncated.error.message.contains("{"))
    }
}
