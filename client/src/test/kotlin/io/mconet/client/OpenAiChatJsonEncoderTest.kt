// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.codec.json.JsonPayloadEncoder
import io.mconet.core.domain.JsonValue
import io.mconet.core.domain.ModelInteractionErrorCodes
import io.mconet.core.domain.ModelInteractionException
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/**
 * Checks that the chat encoder publishes the chat request port and writes JSON.
 */
class OpenAiChatJsonEncoderTest {
    /**
     * Publishes the chat request port and the generic encoder's byte port.
     */
    @Test
    fun publishesTheChatRequestPort() {
        val descriptor = OpenAiChatJsonEncoder().descriptor

        // The runtime matches this request port to the chat plan. The bytes port stays generic.
        assertEquals("openai-chat-json-encoder", descriptor.name)
        assertEquals("1.0.0", descriptor.version)
        assertEquals(ComponentDescriptor.BUILTIN, descriptor.source)
        assertEquals(setOf(OpenIdentifier.of("codec.json.encode")), descriptor.capabilities)
        assertEquals("protocol.openai.chat-request", descriptor.requestTypeId?.value)
        assertEquals("codec.bytes", descriptor.responseTypeId?.value)
    }

    /**
     * Writes the same JSON bytes as the generic encoder and omits the type id.
     */
    @Test
    fun delegatesJsonWritingWithoutTheTypeId() {
        val payload =
            ErasedRuntimeValue(
                typeId = OpenIdentifier.of("protocol.openai.chat-request"),
                value =
                    JsonValue.ObjectValue.of(
                        listOf(
                            "model" to JsonValue.StringValue("m"),
                            "stream" to JsonValue.BooleanValue(false),
                        ),
                    ),
                schemaId = "schema.secret",
            )
        val encoded = runBlocking { OpenAiChatJsonEncoder().encode(payload) }
        val generic = runBlocking { JsonPayloadEncoder().encode(payload) }
        val text = encoded.toByteArray().decodeToString()

        // Delegation keeps member order. The port and schema are not JSON members.
        assertEquals(generic.toByteArray().decodeToString(), text)
        assertEquals("{\"model\":\"m\",\"stream\":false}", text)
        assertFalse(text.contains("protocol.openai.chat-request"))
        assertFalse(text.contains("schema.secret"))
        assertEquals("protocol.openai.chat-request", payload.typeId.value)
    }

    /**
     * Returns the generic serialization failure when the value is not JSON.
     */
    @Test
    fun rejectsAValueThatIsNotJson() {
        val payload = ErasedRuntimeValue(OpenIdentifier.of("protocol.openai.chat-request"), value = "plain")
        val failure =
            assertFailsWith<ModelInteractionException> {
                runBlocking { OpenAiChatJsonEncoder().encode(payload) }
            }

        // The wrapper does not replace the generic failure or copy the rejected text into it.
        assertEquals(ModelInteractionErrorCodes.SERIALIZATION, failure.error.code)
        assertEquals("The payload value cannot be encoded as JSON.", failure.error.message)
        assertFalse(failure.error.message.contains("plain"))
    }
}
