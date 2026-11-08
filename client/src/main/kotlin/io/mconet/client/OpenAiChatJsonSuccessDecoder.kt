// Copyright © 2026 Mcont.

package io.mconet.client

import io.mconet.codec.json.JsonSuccessPayloadDecoder
import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.PayloadDecoder

/**
 * Decodes a chat-completions success body through the generic JSON decoder.
 *
 * The generic decoder returns type id `json.value`. Chat success parsing
 * accepts only `protocol.openai.chat-response`, so this wrapper keeps the
 * parsed JSON value and publishes that protocol port. The error decoder is
 * not wrapped and continues to return `json.value`. A decode failure is the
 * generic failure and does not become a rewritten success value.
 */
class OpenAiChatJsonSuccessDecoder : PayloadDecoder {
    /**
     * Generic decoder that owns UTF-8 and JSON reading.
     *
     * This wrapper does not parse the body a second time.
     */
    private val decoder: JsonSuccessPayloadDecoder = JsonSuccessPayloadDecoder()

    /**
     * Chat success port over the generic byte input.
     *
     * The response port is the chat plan's success type. Capabilities stay
     * empty because the runtime selects this decoder by the success outcome,
     * not by a capability. The request port remains bytes.
     */
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = DECODER_NAME,
            version = DECODER_VERSION,
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
            requestTypeId = OpenIdentifier.of(BYTE_TYPE),
            responseTypeId = OpenIdentifier.of(CHAT_RESPONSE_TYPE),
        )

    /**
     * Returns [bytes] as a chat success value.
     *
     * The JSON value and schema id come from the generic decoder. Only the
     * type id is replaced. A failure from that decoder is not caught here.
     */
    override suspend fun decode(bytes: ImmutableBytes): ErasedRuntimeValue {
        // The body is parsed once. The protocol port is applied after a successful parse.
        val decoded = decoder.decode(bytes)
        return decoded.copy(typeId = OpenIdentifier.of(CHAT_RESPONSE_TYPE))
    }
}

/** Success type id declared by the chat-completions plan. */
private const val CHAT_RESPONSE_TYPE: String = "protocol.openai.chat-response"

/** Byte type id accepted by the generic JSON decoder. */
private const val BYTE_TYPE: String = "codec.bytes"

/** Stable name of this chat success decoder. */
private const val DECODER_NAME: String = "openai-chat-json-success-decoder"

/** Version of this chat success decoder. */
private const val DECODER_VERSION: String = "1.0.0"
