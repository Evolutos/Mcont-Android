// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.codec.json.JsonErrorPayloadDecoder
import io.mconet.codec.json.JsonSuccessPayloadDecoder
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.spi.ComponentDescriptor
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull

/**
 * Checks that chat success decoding rewrites only the type id.
 */
class OpenAiChatJsonSuccessDecoderTest {
    /**
     * Publishes the chat success port and no decode capability.
     */
    @Test
    fun publishesTheChatSuccessPort() {
        val descriptor = OpenAiChatJsonSuccessDecoder().descriptor

        // Outcome selection uses this response port. The error decoder is a different component.
        assertEquals("openai-chat-json-success-decoder", descriptor.name)
        assertEquals("1.0.0", descriptor.version)
        assertEquals(ComponentDescriptor.BUILTIN, descriptor.source)
        assertEquals(emptySet(), descriptor.capabilities)
        assertEquals("codec.bytes", descriptor.requestTypeId?.value)
        assertEquals("protocol.openai.chat-response", descriptor.responseTypeId?.value)
        assertEquals("json.value", JsonErrorPayloadDecoder().descriptor.responseTypeId?.value)
    }

    /**
     * Keeps the parsed JSON value and replaces `json.value` with the chat port.
     */
    @Test
    fun rewritesTheTypeIdAndKeepsTheJsonValue() {
        val bytes = ImmutableBytes.copyOf("{\"a\":1}".encodeToByteArray())
        val decoded = runBlocking { OpenAiChatJsonSuccessDecoder().decode(bytes) }
        val generic = runBlocking { JsonSuccessPayloadDecoder().decode(bytes) }
        val obj = assertIs<JsonValue.ObjectValue>(decoded.value)

        // The value matches the generic parse. Only the type id is the chat success port.
        assertEquals("protocol.openai.chat-response", decoded.typeId.value)
        assertEquals(generic.value, decoded.value)
        assertNull(decoded.schemaId)
        assertEquals("json.value", generic.typeId.value)
        assertEquals("1", assertIs<JsonValue.NumberValue>(obj["a"]).canonical)
    }

    /**
     * Leaves a generic decode failure unchanged.
     */
    @Test
    fun keepsTheGenericFailureForInvalidJson() {
        val failure =
            assertFailsWith<ModelInteractionException> {
                runBlocking {
                    OpenAiChatJsonSuccessDecoder().decode(ImmutableBytes.copyOf("{\"secret\":".encodeToByteArray()))
                }
            }

        // A failed parse is not rewritten into a chat success value, and the body stays out of the message.
        assertEquals(ModelInteractionErrorCodes.DESERIALIZATION, failure.error.code)
        assertEquals("The JSON text cannot be decoded.", failure.error.message)
        assertFalse(failure.error.message.contains("secret"))
        assertNull(failure.error.cause)
    }
}
