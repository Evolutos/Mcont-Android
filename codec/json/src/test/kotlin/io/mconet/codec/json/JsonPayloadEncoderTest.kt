// Copyright © 2026 Mcont.

package io.mconet.codec.json

import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ErasedRuntimeValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/**
 * Checks that encoding writes the JSON value in stored member order.
 */
class JsonPayloadEncoderTest {
    /**
     * Writes members in stored order and leaves the type id out of the bytes.
     */
    @Test
    fun writesTheValueInMemberOrder() {
        val payload =
            ErasedRuntimeValue(
                typeId = OpenIdentifier.of("protocol.openai.chat-request"),
                value =
                    JsonValue.ObjectValue.of(
                        listOf(
                            "b" to JsonValue.NumberValue.of(1),
                            "a" to JsonValue.StringValue("x"),
                        ),
                    ),
                schemaId = "schema.secret",
            )
        val encoded = runBlocking { JsonPayloadEncoder().encode(payload) }
        val text = encoded.toByteArray().decodeToString()

        // The body is the object only. The port names are not JSON members.
        assertEquals("{\"b\":1,\"a\":\"x\"}", text)
        assertFalse(text.contains("protocol.openai.chat-request"))
        assertFalse(text.contains("schema.secret"))
    }

    /**
     * Rejects a payload whose value is not JSON.
     */
    @Test
    fun rejectsAValueThatIsNotJson() {
        val payload = ErasedRuntimeValue(OpenIdentifier.of("json.value"), value = "plain")
        val failure =
            assertFailsWith<ModelInteractionException> {
                runBlocking { JsonPayloadEncoder().encode(payload) }
            }

        // The failure does not quote the rejected text.
        assertEquals(ModelInteractionErrorCodes.SERIALIZATION, failure.error.code)
        assertEquals("The payload value cannot be encoded as JSON.", failure.error.message)
        assertFalse(failure.error.message.contains("plain"))
    }
}
