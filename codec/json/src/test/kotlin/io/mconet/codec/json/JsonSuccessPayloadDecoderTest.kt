// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Checks that a success body becomes a JSON value with the JSON type id.
 */
class JsonSuccessPayloadDecoderTest {
    /**
     * Returns `json.value` for one object.
     */
    @Test
    fun returnsTheJsonValueType() {
        val decoder = JsonSuccessPayloadDecoder()
        val decoded = runBlocking { decoder.decode(ImmutableBytes.copyOf("{\"a\":1}".encodeToByteArray())) }
        val obj = assertIs<JsonValue.ObjectValue>(decoded.value)

        // The type id is the JSON port. The member stays a canonical number.
        assertEquals("json.value", decoded.typeId.value)
        assertNull(decoded.schemaId)
        assertEquals("json.value", decoder.descriptor.responseTypeId?.value)
        assertEquals("1", assertIs<JsonValue.NumberValue>(obj["a"]).canonical)
    }

    /**
     * Rejects bytes that are not UTF-8 JSON without quoting them.
     */
    @Test
    fun rejectsBytesThatAreNotJson() {
        val decoder = JsonSuccessPayloadDecoder()
        val malformed =
            assertFailsWith<ModelInteractionException> {
                runBlocking { decoder.decode(ImmutableBytes.copyOf(byteArrayOf(0xFF.toByte()))) }
            }
        val negativeZero =
            assertFailsWith<ModelInteractionException> {
                runBlocking { decoder.decode(ImmutableBytes.copyOf("-0".encodeToByteArray())) }
            }

        // The UTF-8 failure and the number failure keep their own fixed messages.
        assertEquals("The body is not strict UTF-8.", malformed.error.message)
        assertNull(malformed.error.cause)
        assertEquals("The JSON text cannot be decoded.", negativeZero.error.message)
        assertEquals(false, negativeZero.error.message.contains("-0"))
    }
}
