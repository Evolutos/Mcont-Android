// Copyright © 2026 Mcont.

package io.mconet.integration.openai.chat

import io.mconet.core.domain.ImmutableBytes
import io.mconet.core.domain.OpenIdentifier
import io.mconet.core.spi.ComponentDescriptor
import io.mconet.core.spi.ErasedRuntimeValue
import io.mconet.core.spi.ServerStreamReader
import kotlinx.coroutines.flow.Flow
import java.nio.charset.CharacterCodingException

/**
 * Reads an OpenAI chat event stream into one success payload.
 *
 * Frames are decoded as strict UTF-8, including a character split across
 * frames. A body whose first non-whitespace character is `{` is one JSON
 * document. Any other body is SSE. The returned type is
 * `protocol.openai.chat-response`, so the unary success parser can read it.
 * This reader does not retry a call.
 */
class OpenAiChatServerStreamReader : ServerStreamReader {
    override val descriptor: ComponentDescriptor =
        ComponentDescriptor(
            name = READER_NAME,
            version = READER_VERSION,
            capabilities = emptySet(),
            source = ComponentDescriptor.BUILTIN,
        )

    /**
     * Returns the chat object assembled from [frames].
     *
     * [onText] receives each non-empty text fragment. [maxBodyBytes] limits the
     * raw frames. [maxFrameBytes] limits one `data:` line. Cancellation of the
     * collecting coroutine propagates unchanged.
     */
    override suspend fun read(
        frames: Flow<ImmutableBytes>,
        maxBodyBytes: Long,
        maxFrameBytes: Long,
        onText: (String) -> Unit,
    ): ErasedRuntimeValue {
        val utf8 = IncrementalUtf8()
        val assembly = ChatStreamAssembly()
        var totalBytes = 0L
        val tail =
            try {
                frames.collect { frame ->
                    val bytes = frame.toByteArray()
                    totalBytes += bytes.size.toLong()
                    if (totalBytes > maxBodyBytes) {
                        streamBodyTooLarge()
                    }
                    assembly.append(utf8.decode(bytes, endOfInput = false), maxFrameBytes, onText)
                }
                utf8.decode(byteArrayOf(), endOfInput = true)
            } catch (_: CharacterCodingException) {
                streamInvalidPayload()
            }
        return ErasedRuntimeValue(
            typeId = OpenIdentifier.of(CHAT_RESPONSE_TYPE),
            value = assembly.finish(tail, maxFrameBytes, onText),
        )
    }

    private companion object {
        const val READER_NAME: String = "openai-chat-server-stream-reader"
        const val READER_VERSION: String = "1.0.0"
        const val CHAT_RESPONSE_TYPE: String = "protocol.openai.chat-response"
    }
}
