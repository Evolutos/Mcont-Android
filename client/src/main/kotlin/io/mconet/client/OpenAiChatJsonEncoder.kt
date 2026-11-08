// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.codec.json.JsonPayloadEncoder
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.PayloadEncoder

/**
 * Encodes a chat-completions request through the generic JSON encoder.
 *
 * The chat plan names `protocol.openai.chat-request`. The generic encoder
 * publishes `json.value`, so this wrapper is the port the runtime connects to
 * that plan. [encode] does not rewrite the payload type id and does not write
 * the type id or schema id into the bytes. Object member order stays the order
 * stored on the JSON value. A value that is not JSON fails with the generic
 * encoder's serialization error.
 */
class OpenAiChatJsonEncoder : PayloadEncoder {
    /**
     * Generic encoder that owns JSON writing.
     *
     * This wrapper does not keep a second writer or a second set of JSON rules.
     */
    private val encoder: JsonPayloadEncoder = JsonPayloadEncoder()

    /**
     * Chat request port and the shared JSON encode capability.
     *
     * The request port is the chat plan's request type. The response port is
     * bytes, matching the generic encoder. The capability is the same encode
     * capability, so this wrapper does not advertise a second JSON writer.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = ENCODER_NAME,
            version = ENCODER_VERSION,
            capabilities = setOf(OpenIdentifier.of(JSON_ENCODE_CAPABILITY)),
            source = ComponentDescriptor.BUILTIN,
            requestTypeId = OpenIdentifier.of(CHAT_REQUEST_TYPE),
            responseTypeId = OpenIdentifier.of(BYTE_TYPE),
        )

    /**
     * Returns the JSON bytes for [value].
     *
     * The generic encoder writes [ErasedRuntimeValue.value] only. This method
     * does not change that value or its type id before the call.
     */
    override suspend fun encode(value: ErasedRuntimeValue): ImmutableBytes {
        // The port lives on the descriptor. The bytes stay the generic JSON text.
        return encoder.encode(value)
    }
}

/** Request type id declared by the chat-completions plan. */
private const val CHAT_REQUEST_TYPE: String = "protocol.openai.chat-request"

/** Byte type id published by the generic JSON encoder. */
private const val BYTE_TYPE: String = "codec.bytes"

/** Encode capability published by the generic JSON encoder. */
private const val JSON_ENCODE_CAPABILITY: String = "codec.json.encode"

/** Stable name of this chat request encoder. */
private const val ENCODER_NAME: String = "openai-chat-json-encoder"

/** Version of this chat request encoder. */
private const val ENCODER_VERSION: String = "1.0.0"
